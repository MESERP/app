package com.cloudtable.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cloudtable.dto.FormView;
import com.cloudtable.dto.TemplateMeta;
import com.cloudtable.entity.FormDetailRow;
import com.cloudtable.entity.FormInstance;
import com.cloudtable.entity.FormulaRule;
import com.cloudtable.mapper.FormDetailRowMapper;
import com.cloudtable.mapper.FormInstanceMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.googlecode.aviator.AviatorEvaluator;
import com.googlecode.aviator.AviatorEvaluatorInstance;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 服务端业务公式引擎（对标云表「业务公式」）。
 *
 * <p>在表单保存/删除的同一个数据库事务内执行，支持：
 * <ul>
 *   <li>循环遍历明细行（loop）</li>
 *   <li>跨模板查询（query），按条件匹配单条记录</li>
 *   <li>断言校验（assert），失败抛异常触发整体回滚</li>
 *   <li>更新 / 新增 / 删除其他模板单据，并递归触发其业务公式</li>
 *   <li>给当前单据字段赋值（assign）</li>
 * </ul>
 *
 * <p>表达式使用 Aviator 沙箱，可引用 master、details、row 以及 query 产生的别名。
 * 通过调用栈 + 最大深度防止业务公式循环触发。
 */
@Service
public class BusinessFormulaEngine {

    private static final int MAX_DEPTH = 8;

    private final TemplateService templateService;
    private final FormInstanceMapper formMapper;
    private final FormDetailRowMapper rowMapper;
    private final ObjectMapper objectMapper;
    private final AviatorEvaluatorInstance evaluator = AviatorEvaluator.newInstance();

    public BusinessFormulaEngine(TemplateService templateService,
                                 FormInstanceMapper formMapper,
                                 FormDetailRowMapper rowMapper,
                                 ObjectMapper objectMapper) {
        this.templateService = templateService;
        this.formMapper = formMapper;
        this.rowMapper = rowMapper;
        this.objectMapper = objectMapper;
    }

    /** 表单保存成功后触发 */
    public void onSave(String templateCode, FormView form) {
        execute(templateCode, form, "AFTER_SAVE", new ArrayDeque<>(), 0);
    }

    /** 表单删除后触发（传入删除前的数据快照） */
    public void onDelete(String templateCode, FormView snapshot) {
        execute(templateCode, snapshot, "AFTER_DEL", new ArrayDeque<>(), 0);
    }

    private void execute(String templateCode, FormView form, String event,
                         Deque<String> callStack, int depth) {
        if (depth > MAX_DEPTH) {
            throw new IllegalArgumentException("业务公式调用层级超过 " + MAX_DEPTH + " 层，已中断");
        }

        TemplateMeta meta = templateService.getMeta(templateCode);
        List<FormulaRule> rules = meta.rules().stream()
                .filter(rule -> Integer.valueOf(2).equals(rule.getRuleType()))
                .filter(rule -> event.equalsIgnoreCase(rule.getTriggerEvent()))
                .filter(rule -> !Integer.valueOf(0).equals(rule.getIsEnable()))
                .toList();
        if (rules.isEmpty()) {
            return;
        }
        if (callStack.contains(templateCode)) {
            throw new IllegalArgumentException("检测到业务公式循环调用：" + templateCode);
        }

        callStack.push(templateCode);
        try {
            for (FormulaRule rule : rules) {
                try {
                    executeRule(meta, form, rule, callStack, depth);
                } catch (IllegalArgumentException e) {
                    throw e;
                } catch (Exception e) {
                    throw new IllegalArgumentException(
                            "业务公式[" + rule.getRuleName() + "]执行失败：" + e.getMessage(), e);
                }
            }
        } finally {
            callStack.pop();
        }
    }

    private void executeRule(TemplateMeta meta, FormView form, FormulaRule rule,
                             Deque<String> callStack, int depth) throws Exception {
        JsonNode config = objectMapper.readTree(rule.getActionList());
        JsonNode actions = config.path("actions");
        if (!actions.isArray() || actions.isEmpty()) {
            return;
        }

        Map<String, Object> conditionEnv = new HashMap<>();
        conditionEnv.put("master", form.masterData());
        conditionEnv.put("details", form.details());
        conditionEnv.put("row", Collections.emptyMap());
        if (!matchesCondition(rule.getTriggerCondition(), conditionEnv)) {
            return;
        }

        List<Map<String, Object>> rows = resolveLoopRows(config.path("loop"), form);
        for (Map<String, Object> row : rows) {
            Map<String, QueryResult> queryResults = new HashMap<>();
            for (JsonNode action : actions) {
                String type = action.path("type").asText();
                Map<String, Object> env = buildEnv(form, row, queryResults);
                switch (type) {
                    case "query" -> handleQuery(action, env, queryResults);
                    case "assert" -> handleAssert(action, env);
                    case "update" -> handleUpdate(action, env, queryResults, callStack, depth);
                    case "create" -> handleCreate(action, env, callStack, depth);
                    case "delete" -> handleDelete(action, queryResults, callStack, depth);
                    case "assign" -> handleAssign(action, env, form);
                    default -> throw new IllegalArgumentException("不支持的业务公式动作：" + type);
                }
            }
        }
    }

    private void handleQuery(JsonNode action, Map<String, Object> env,
                             Map<String, QueryResult> queryResults) {
        String templateCode = action.path("templateCode").asText();
        String alias = action.path("as").asText();
        if (templateCode.isBlank() || alias.isBlank()) {
            throw new IllegalArgumentException("query 动作必须配置 templateCode 与 as");
        }

        TemplateMeta targetMeta = templateService.getMeta(templateCode);
        JsonNode match = action.path("match");
        List<QueryResult> matched = new ArrayList<>();

        List<FormInstance> instances = formMapper.selectList(new LambdaQueryWrapper<FormInstance>()
                .eq(FormInstance::getTemplateId, targetMeta.template().getTemplateId()));
        for (FormInstance instance : instances) {
            Map<String, Object> data = readMap(instance.getMasterData());
            if (matchAll(match, data, env)) {
                matched.add(new QueryResult(templateCode, targetMeta, instance.getFormId(),
                        instance.getFormNo(), data));
            }
        }

        if (matched.size() > 1) {
            throw new IllegalArgumentException("业务公式查询[" + alias + "]匹配到多条记录（" + templateCode + "）");
        }
        queryResults.put(alias, matched.isEmpty() ? null : matched.get(0));
    }

    private void handleAssert(JsonNode action, Map<String, Object> env) {
        String expr = action.path("expr").asText();
        Object value = evaluator.execute(expr, env);
        if (!isTruthy(value)) {
            String message = action.path("message").asText("业务校验未通过");
            if (message.startsWith("=")) {
                message = String.valueOf(evaluator.execute(message.substring(1), env));
            }
            throw new IllegalArgumentException(message);
        }
    }

    private void handleUpdate(JsonNode action, Map<String, Object> env,
                              Map<String, QueryResult> queryResults,
                              Deque<String> callStack, int depth) {
        String target = action.path("target").asText();
        QueryResult result = queryResults.get(target);
        if (result == null) {
            throw new IllegalArgumentException("更新动作未找到查询结果：" + target);
        }

        Map<String, Object> newData = new LinkedHashMap<>(result.data());
        Iterator<Map.Entry<String, JsonNode>> fields = action.path("sets").fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> entry = fields.next();
            newData.put(entry.getKey(), evaluator.execute(entry.getValue().asText(), env));
        }

        FormInstance instance = formMapper.selectById(result.formId());
        if (instance == null) {
            throw new IllegalArgumentException("待更新单据已不存在：" + result.formNo());
        }
        instance.setMasterData(writeJson(newData));
        instance.setUpdatedAt(LocalDateTime.now());
        formMapper.updateById(instance);

        queryResults.put(target, new QueryResult(result.templateCode(), result.meta(),
                result.formId(), result.formNo(), newData));

        execute(result.templateCode(), loadFormView(result.meta(), result.formId()),
                "AFTER_SAVE", callStack, depth + 1);
    }

    private void handleCreate(JsonNode action, Map<String, Object> env,
                              Deque<String> callStack, int depth) {
        String templateCode = action.path("templateCode").asText();
        if (templateCode.isBlank()) {
            throw new IllegalArgumentException("create 动作必须配置 templateCode");
        }
        TemplateMeta meta = templateService.getMeta(templateCode);

        Map<String, Object> data = new LinkedHashMap<>();
        Iterator<Map.Entry<String, JsonNode>> fields = action.path("data").fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> entry = fields.next();
            data.put(entry.getKey(), evaluateValue(entry.getValue(), env));
        }

        FormView created = createForm(meta, data);
        execute(templateCode, created, "AFTER_SAVE", callStack, depth + 1);
    }

    private void handleDelete(JsonNode action, Map<String, QueryResult> queryResults,
                              Deque<String> callStack, int depth) {
        String target = action.path("target").asText();
        QueryResult result = queryResults.get(target);
        if (result == null) {
            throw new IllegalArgumentException("删除动作未找到查询结果：" + target);
        }

        FormView snapshot = loadFormView(result.meta(), result.formId());
        rowMapper.delete(new LambdaQueryWrapper<FormDetailRow>()
                .eq(FormDetailRow::getFormId, result.formId()));
        formMapper.deleteById(result.formId());

        execute(result.templateCode(), snapshot, "AFTER_DEL", callStack, depth + 1);
    }

    private void handleAssign(JsonNode action, Map<String, Object> env, FormView form) {
        String field = action.path("field").asText();
        Object value = evaluator.execute(action.path("expr").asText(), env);
        form.masterData().put(field, value);

        FormInstance instance = formMapper.selectById(form.formId());
        if (instance != null) {
            instance.setMasterData(writeJson(form.masterData()));
            instance.setUpdatedAt(LocalDateTime.now());
            formMapper.updateById(instance);
        }
    }

    /* ---------------- 辅助方法 ---------------- */

    private List<Map<String, Object>> resolveLoopRows(JsonNode loop, FormView form) {
        if (loop == null || loop.isMissingNode() || !loop.hasNonNull("over")) {
            return List.of(new LinkedHashMap<>());
        }
        String over = loop.path("over").asText();
        String detailCode = over.startsWith("details.") ? over.substring("details.".length()) : over;
        List<Map<String, Object>> rows = form.details().get(detailCode);
        return rows == null ? List.of() : rows;
    }

    private boolean matchesCondition(String conditionJson, Map<String, Object> env) {
        if (conditionJson == null || conditionJson.isBlank()) {
            return true;
        }
        String expr = conditionJson.trim();
        if (expr.startsWith("{")) {
            try {
                JsonNode node = objectMapper.readTree(expr);
                expr = node.path("condition").asText("true");
            } catch (Exception e) {
                throw new IllegalArgumentException("业务公式触发条件解析失败", e);
            }
        }
        return isTruthy(evaluator.execute(expr, env));
    }

    private boolean matchAll(JsonNode match, Map<String, Object> data, Map<String, Object> env) {
        if (match == null || match.isMissingNode() || match.isEmpty()) {
            return true;
        }
        Iterator<Map.Entry<String, JsonNode>> fields = match.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> entry = fields.next();
            Object expected = evaluateValue(entry.getValue(), env);
            Object actual = data.get(entry.getKey());
            if (!valuesEqual(expected, actual)) {
                return false;
            }
        }
        return true;
    }

    private Object evaluateValue(JsonNode node, Map<String, Object> env) {
        if (node.isTextual()) {
            String text = node.asText();
            if (text.startsWith("=")) {
                return evaluator.execute(text.substring(1), env);
            }
            return text;
        }
        if (node.isNumber()) {
            return node.numberValue();
        }
        if (node.isBoolean()) {
            return node.booleanValue();
        }
        return node.isNull() ? null : node.asText();
    }

    private boolean valuesEqual(Object left, Object right) {
        if (left == null || right == null) {
            return left == right;
        }
        BigDecimal l = toDecimal(left);
        BigDecimal r = toDecimal(right);
        if (l != null && r != null) {
            return l.compareTo(r) == 0;
        }
        return String.valueOf(left).equals(String.valueOf(right));
    }

    private BigDecimal toDecimal(Object value) {
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private boolean isTruthy(Object value) {
        if (value instanceof Boolean b) {
            return b;
        }
        if (value instanceof Number n) {
            return n.doubleValue() != 0;
        }
        return value != null;
    }

    private Map<String, Object> buildEnv(FormView form, Map<String, Object> row,
                                         Map<String, QueryResult> queryResults) {
        Map<String, Object> env = new HashMap<>();
        env.put("master", form.masterData());
        env.put("details", form.details());
        env.put("row", row);
        queryResults.forEach((alias, result) -> env.put(alias, result == null ? null : result.data()));
        return env;
    }

    private FormView loadFormView(TemplateMeta meta, Long formId) {
        FormInstance instance = formMapper.selectById(formId);
        if (instance == null) {
            throw new IllegalArgumentException("单据不存在：" + formId);
        }
        Map<String, List<Map<String, Object>>> details = new LinkedHashMap<>();
        Map<Long, String> dtCodes = new HashMap<>();
        meta.detailTables().forEach(dt -> {
            dtCodes.put(dt.table().getDtId(), dt.table().getDetailCode());
            details.put(dt.table().getDetailCode(), new ArrayList<>());
        });
        rowMapper.selectList(new LambdaQueryWrapper<FormDetailRow>()
                        .eq(FormDetailRow::getFormId, formId)
                        .orderByAsc(FormDetailRow::getRowSort))
                .forEach(row -> {
                    String code = dtCodes.get(row.getDtId());
                    if (code != null) {
                        details.get(code).add(readMap(row.getRowData()));
                    }
                });
        return new FormView(instance.getFormId(), instance.getFormNo(), instance.getFlowStatus(),
                instance.getCreatedAt(), readMap(instance.getMasterData()), details);
    }

    private FormView createForm(TemplateMeta meta, Map<String, Object> masterData) {
        Map<String, Object> master = new LinkedHashMap<>(masterData);
        FormInstance instance = new FormInstance();
        instance.setTemplateId(meta.template().getTemplateId());
        instance.setFormNo(nextFormNo(meta));
        instance.setFlowStatus("DRAFT");
        instance.setCreatorId(1L);
        instance.setIsLocked(0);
        instance.setCreatedAt(LocalDateTime.now());
        instance.setUpdatedAt(LocalDateTime.now());

        meta.masterFields().stream()
                .filter(f -> Integer.valueOf(1).equals(f.getIsPk()))
                .findFirst()
                .ifPresent(f -> master.put(f.getFieldCode(), instance.getFormNo()));
        instance.setMasterData(writeJson(master));
        formMapper.insert(instance);

        Map<String, List<Map<String, Object>>> details = new LinkedHashMap<>();
        meta.detailTables().forEach(dt -> details.put(dt.table().getDetailCode(), new ArrayList<>()));
        return new FormView(instance.getFormId(), instance.getFormNo(), instance.getFlowStatus(),
                instance.getCreatedAt(), master, details);
    }

    private String nextFormNo(TemplateMeta meta) {
        String prefix = "NO";
        String dateFormat = "yyyyMMdd";
        String config = meta.template().getConfigMeta();
        if (config != null && !config.isBlank()) {
            Map<String, Object> conf = readMap(config);
            prefix = String.valueOf(conf.getOrDefault("noPrefix", prefix));
            dateFormat = String.valueOf(conf.getOrDefault("dateFormat", dateFormat));
        }
        long seq = formMapper.selectCount(new LambdaQueryWrapper<FormInstance>()
                .eq(FormInstance::getTemplateId, meta.template().getTemplateId())) + 1;
        return prefix + LocalDate.now().format(DateTimeFormatter.ofPattern(dateFormat))
                + "-" + String.format("%04d", seq);
    }

    private Map<String, Object> readMap(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            return objectMapper.readValue(json, new com.fasterxml.jackson.core.type.TypeReference<>() {
            });
        } catch (Exception e) {
            throw new IllegalStateException("业务数据解析失败", e);
        }
    }

    private String writeJson(Map<String, Object> data) {
        try {
            return objectMapper.writeValueAsString(data);
        } catch (Exception e) {
            throw new IllegalStateException("业务数据序列化失败", e);
        }
    }

    /** 查询绑定结果：目标单据主键 + 主数据 */
    private record QueryResult(String templateCode, TemplateMeta meta, Long formId,
                               String formNo, Map<String, Object> data) {
    }
}
