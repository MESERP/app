package com.cloudtable.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cloudtable.dto.RuleSaveRequest;
import com.cloudtable.dto.TemplateMeta;
import com.cloudtable.entity.FormulaRule;
import com.cloudtable.entity.Template;
import com.cloudtable.mapper.FormulaRuleMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/**
 * 业务公式规则（ruleType=2）的增删改查与配置校验。
 * ruleType=1 的填表公式不在此维护。
 */
@Service
public class RuleService {

    private static final Set<String> ACTION_TYPES =
            Set.of("query", "assert", "update", "create", "delete", "assign");
    private static final Set<String> EVENTS = Set.of("AFTER_SAVE", "AFTER_DEL");

    private final TemplateService templateService;
    private final FormulaRuleMapper ruleMapper;
    private final ObjectMapper objectMapper;

    public RuleService(TemplateService templateService,
                       FormulaRuleMapper ruleMapper,
                       ObjectMapper objectMapper) {
        this.templateService = templateService;
        this.ruleMapper = ruleMapper;
        this.objectMapper = objectMapper;
    }

    public List<FormulaRule> list(String templateCode) {
        Template template = templateService.getByCode(templateCode);
        return ruleMapper.selectList(new LambdaQueryWrapper<FormulaRule>()
                .eq(FormulaRule::getTemplateId, template.getTemplateId())
                .eq(FormulaRule::getRuleType, 2)
                .orderByAsc(FormulaRule::getSort));
    }

    @Transactional
    public FormulaRule create(String templateCode, RuleSaveRequest request) {
        Template template = templateService.getByCode(templateCode);
        validate(templateCode, request);

        FormulaRule rule = new FormulaRule();
        rule.setTemplateId(template.getTemplateId());
        rule.setRuleType(2);
        rule.setRuleCode(resolveRuleCode(template, request.ruleCode(), null));
        rule.setRuleName(request.ruleName().trim());
        rule.setTriggerEvent(request.triggerEvent().toUpperCase());
        rule.setTriggerCondition(blankToNull(request.triggerCondition()));
        rule.setActionList(request.actionList());
        rule.setIsEnable(request.isEnable() == null ? 1 : (request.isEnable() == 0 ? 0 : 1));
        rule.setSort(request.sort() == null ? nextSort(template.getTemplateId()) : request.sort());
        rule.setCreatedAt(LocalDateTime.now());
        ruleMapper.insert(rule);
        return rule;
    }

    @Transactional
    public FormulaRule update(String templateCode, Long ruleId, RuleSaveRequest request) {
        Template template = templateService.getByCode(templateCode);
        FormulaRule rule = getOwned(template, ruleId);
        validate(templateCode, request);

        rule.setRuleCode(resolveRuleCode(template, request.ruleCode(), ruleId));
        rule.setRuleName(request.ruleName().trim());
        rule.setTriggerEvent(request.triggerEvent().toUpperCase());
        rule.setTriggerCondition(blankToNull(request.triggerCondition()));
        rule.setActionList(request.actionList());
        if (request.isEnable() != null) {
            rule.setIsEnable(request.isEnable() == 0 ? 0 : 1);
        }
        if (request.sort() != null) {
            rule.setSort(request.sort());
        }
        ruleMapper.updateById(rule);
        return rule;
    }

    @Transactional
    public void delete(String templateCode, Long ruleId) {
        Template template = templateService.getByCode(templateCode);
        ruleMapper.deleteById(getOwned(template, ruleId).getRuleId());
    }

    /* ---------------- 校验 ---------------- */

    private void validate(String templateCode, RuleSaveRequest request) {
        if (request.ruleName() == null || request.ruleName().isBlank()) {
            throw new IllegalArgumentException("规则名称不能为空");
        }
        String event = request.triggerEvent() == null ? "" : request.triggerEvent().toUpperCase();
        if (!EVENTS.contains(event)) {
            throw new IllegalArgumentException("触发时机必须是 AFTER_SAVE 或 AFTER_DEL");
        }
        if (request.actionList() == null || request.actionList().isBlank()) {
            throw new IllegalArgumentException("动作列表不能为空");
        }

        JsonNode config;
        try {
            config = objectMapper.readTree(request.actionList());
        } catch (Exception e) {
            throw new IllegalArgumentException("动作列表不是合法 JSON：" + e.getMessage());
        }
        if (config == null || !config.isObject()) {
            throw new IllegalArgumentException("动作列表必须是 JSON 对象，包含 actions 数组");
        }

        TemplateMeta meta = templateService.getMeta(templateCode);
        validateLoop(config.path("loop"), meta);

        JsonNode actions = config.path("actions");
        if (!actions.isArray() || actions.isEmpty()) {
            throw new IllegalArgumentException("至少需要一个业务公式动作");
        }
        for (int i = 0; i < actions.size(); i++) {
            validateAction(actions.get(i), i + 1);
        }

        String condition = request.triggerCondition();
        if (condition != null && !condition.isBlank() && condition.trim().startsWith("{")) {
            try {
                JsonNode node = objectMapper.readTree(condition);
                if (!node.isObject()) {
                    throw new IllegalArgumentException("执行条件格式错误");
                }
            } catch (IllegalArgumentException e) {
                throw e;
            } catch (Exception e) {
                throw new IllegalArgumentException("执行条件不是合法 JSON：" + e.getMessage());
            }
        }
    }

    private void validateLoop(JsonNode loop, TemplateMeta meta) {
        if (loop == null || loop.isMissingNode() || loop.isNull()) {
            return;
        }
        if (!loop.isObject()) {
            throw new IllegalArgumentException("loop 配置必须是 JSON 对象");
        }
        String over = loop.path("over").asText("");
        if (over.isBlank()) {
            return;
        }
        String detailCode = over.startsWith("details.") ? over.substring("details.".length()) : over;
        boolean exists = meta.detailTables().stream()
                .anyMatch(dt -> dt.table().getDetailCode().equals(detailCode));
        if (!exists) {
            throw new IllegalArgumentException("循环数据源明细不存在：" + over);
        }
        if (loop.path("as").asText("").isBlank()) {
            throw new IllegalArgumentException("loop 必须配置行变量名 as");
        }
    }

    private void validateAction(JsonNode action, int index) {
        if (!action.isObject()) {
            throw new IllegalArgumentException("第 " + index + " 个动作必须是 JSON 对象");
        }
        String type = action.path("type").asText("");
        if (!ACTION_TYPES.contains(type)) {
            throw new IllegalArgumentException("第 " + index + " 个动作类型不支持：" + type);
        }
        switch (type) {
            case "query" -> {
                requireText(action, "templateCode", index, "查询模板");
                requireText(action, "as", index, "结果别名");
                templateService.getByCode(action.path("templateCode").asText());
                JsonNode match = action.path("match");
                if (!match.isMissingNode() && !match.isNull() && !match.isObject()) {
                    throw new IllegalArgumentException("第 " + index + " 个查询动作的 match 必须是对象");
                }
            }
            case "assert" -> requireText(action, "expr", index, "校验表达式");
            case "update" -> {
                requireText(action, "target", index, "更新目标别名");
                JsonNode sets = action.path("sets");
                if (!sets.isObject() || sets.isEmpty()) {
                    throw new IllegalArgumentException("第 " + index + " 个更新动作必须配置 sets");
                }
            }
            case "create" -> {
                requireText(action, "templateCode", index, "新建模板");
                templateService.getByCode(action.path("templateCode").asText());
                JsonNode data = action.path("data");
                if (!data.isObject()) {
                    throw new IllegalArgumentException("第 " + index + " 个新增动作的 data 必须是对象");
                }
            }
            case "delete" -> requireText(action, "target", index, "删除目标别名");
            case "assign" -> {
                requireText(action, "field", index, "赋值字段");
                requireText(action, "expr", index, "赋值表达式");
            }
            default -> {
            }
        }
    }

    private void requireText(JsonNode action, String field, int index, String label) {
        if (action.path(field).asText("").isBlank()) {
            throw new IllegalArgumentException("第 " + index + " 个动作缺少" + label);
        }
    }

    /* ---------------- 辅助 ---------------- */

    private FormulaRule getOwned(Template template, Long ruleId) {
        FormulaRule rule = ruleMapper.selectById(ruleId);
        if (rule == null || !template.getTemplateId().equals(rule.getTemplateId())) {
            throw new IllegalArgumentException("业务公式规则不存在：" + ruleId);
        }
        if (!Integer.valueOf(2).equals(rule.getRuleType())) {
            throw new IllegalArgumentException("该规则不是业务公式，无法在此维护");
        }
        return rule;
    }

    private String resolveRuleCode(Template template, String code, Long selfId) {
        String ruleCode = code == null ? "" : code.trim();
        if (ruleCode.isEmpty()) {
            ruleCode = template.getTemplateCode().toLowerCase() + "_rule_" + System.currentTimeMillis();
        }
        if (ruleCode.length() > 64) {
            throw new IllegalArgumentException("规则编码不能超过 64 个字符");
        }
        FormulaRule existing = ruleMapper.selectOne(new LambdaQueryWrapper<FormulaRule>()
                .eq(FormulaRule::getTemplateId, template.getTemplateId())
                .eq(FormulaRule::getRuleCode, ruleCode)
                .last("limit 1"));
        if (existing != null && !existing.getRuleId().equals(selfId)) {
            throw new IllegalArgumentException("规则编码已存在：" + ruleCode);
        }
        return ruleCode;
    }

    private int nextSort(Long templateId) {
        List<FormulaRule> rules = ruleMapper.selectList(new LambdaQueryWrapper<FormulaRule>()
                .eq(FormulaRule::getTemplateId, templateId));
        return rules.stream().map(FormulaRule::getSort).filter(s -> s != null)
                .max(Integer::compareTo).orElse(-1) + 1;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
