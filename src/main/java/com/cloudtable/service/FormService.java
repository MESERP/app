package com.cloudtable.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cloudtable.dto.DetailTableMeta;
import com.cloudtable.dto.FormListItem;
import com.cloudtable.dto.FormSaveRequest;
import com.cloudtable.dto.FormView;
import com.cloudtable.dto.TemplateMeta;
import com.cloudtable.entity.FormDetailRow;
import com.cloudtable.entity.FormInstance;
import com.cloudtable.entity.TemplateDetailField;
import com.cloudtable.entity.TemplateMasterField;
import com.cloudtable.mapper.FormDetailRowMapper;
import com.cloudtable.mapper.FormInstanceMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 表单实例读写：主数据 + 明细行在同一个数据库事务内提交，保证主从原子性。
 */
@Service
public class FormService {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final TemplateService templateService;
    private final FormInstanceMapper formMapper;
    private final FormDetailRowMapper rowMapper;
    private final ObjectMapper objectMapper;
    private final BusinessFormulaEngine businessFormulaEngine;

    public FormService(TemplateService templateService,
                       FormInstanceMapper formMapper,
                       FormDetailRowMapper rowMapper,
                       ObjectMapper objectMapper,
                       BusinessFormulaEngine businessFormulaEngine) {
        this.templateService = templateService;
        this.formMapper = formMapper;
        this.rowMapper = rowMapper;
        this.objectMapper = objectMapper;
        this.businessFormulaEngine = businessFormulaEngine;
    }

    public List<FormListItem> list(String code) {
        TemplateMeta meta = templateService.getMeta(code);
        List<FormInstance> forms = formMapper.selectList(new LambdaQueryWrapper<FormInstance>()
                .eq(FormInstance::getTemplateId, meta.template().getTemplateId())
                .orderByDesc(FormInstance::getCreatedAt));
        return forms.stream()
                .map(f -> new FormListItem(f.getFormId(), f.getFormNo(), f.getFlowStatus(),
                        f.getCreatedAt(), readMap(f.getMasterData())))
                .toList();
    }

    public FormView get(String code, Long formId) {
        TemplateMeta meta = templateService.getMeta(code);
        FormInstance instance = formMapper.selectById(formId);
        if (instance == null || !instance.getTemplateId().equals(meta.template().getTemplateId())) {
            throw new IllegalArgumentException("单据不存在：" + formId);
        }

        Map<Long, String> dtCodes = meta.detailTables().stream()
                .collect(Collectors.toMap(dt -> dt.table().getDtId(), dt -> dt.table().getDetailCode()));

        Map<String, List<Map<String, Object>>> details = new LinkedHashMap<>();
        meta.detailTables().forEach(dt -> details.put(dt.table().getDetailCode(), new ArrayList<>()));

        rowMapper.selectList(new LambdaQueryWrapper<FormDetailRow>()
                        .eq(FormDetailRow::getFormId, formId)
                        .orderByAsc(FormDetailRow::getRowSort))
                .forEach(row -> {
                    String detailCode = dtCodes.get(row.getDtId());
                    if (detailCode != null) {
                        details.get(detailCode).add(readMap(row.getRowData()));
                    }
                });

        return new FormView(instance.getFormId(), instance.getFormNo(), instance.getFlowStatus(),
                instance.getCreatedAt(), readMap(instance.getMasterData()), details);
    }

    @Transactional
    public FormView save(String code, FormSaveRequest request) {
        TemplateMeta meta = templateService.getMeta(code);
        Long templateId = meta.template().getTemplateId();

        Map<String, Object> master = request.masterData() == null
                ? new LinkedHashMap<>() : new LinkedHashMap<>(request.masterData());
        Map<String, List<Map<String, Object>>> details = request.details() == null
                ? Map.of() : request.details();

        validate(meta, master, details);

        LocalDateTime now = LocalDateTime.now();
        FormInstance instance;
        boolean create = request.formId() == null;

        if (create) {
            instance = new FormInstance();
            instance.setTemplateId(templateId);
            instance.setFormNo(generateFormNo(meta));
            instance.setFlowStatus("DRAFT");
            instance.setCreatorId(1L);
            instance.setIsLocked(0);
            instance.setCreatedAt(now);
        } else {
            instance = formMapper.selectById(request.formId());
            if (instance == null || !instance.getTemplateId().equals(templateId)) {
                throw new IllegalArgumentException("单据不存在：" + request.formId());
            }
        }
        instance.setUpdatedAt(now);

        // 单据编号字段与 form_no 保持一致
        meta.masterFields().stream()
                .filter(f -> Integer.valueOf(1).equals(f.getIsPk()))
                .findFirst()
                .ifPresent(f -> master.put(f.getFieldCode(), instance.getFormNo()));
        instance.setMasterData(writeJson(master));

        if (create) {
            formMapper.insert(instance);
        } else {
            formMapper.updateById(instance);
        }

        // 明细整体替换（先删后插），与主表更新处于同一事务
        rowMapper.delete(new LambdaQueryWrapper<FormDetailRow>()
                .eq(FormDetailRow::getFormId, instance.getFormId()));

        for (DetailTableMeta dt : meta.detailTables()) {
            List<Map<String, Object>> rows = details.getOrDefault(dt.table().getDetailCode(), List.of());
            int index = 0;
            for (Map<String, Object> raw : rows) {
                Map<String, Object> data = new LinkedHashMap<>(raw);
                data.remove("rowUuid");
                FormDetailRow row = new FormDetailRow();
                row.setFormId(instance.getFormId());
                row.setDtId(dt.table().getDtId());
                row.setRowUuid(UUID.randomUUID().toString());
                row.setRowData(writeJson(data));
                row.setRowSort(index++);
                row.setCreatedAt(now);
                rowMapper.insert(row);
            }
        }

        FormView view = get(code, instance.getFormId());
        // 与保存处于同一事务：业务公式失败则主表、明细、库存更新一起回滚
        businessFormulaEngine.onSave(code, view);
        return get(code, instance.getFormId());
    }

    @Transactional
    public void delete(String code, Long formId) {
        templateService.getMeta(code);
        FormView snapshot = get(code, formId);

        rowMapper.delete(new LambdaQueryWrapper<FormDetailRow>()
                .eq(FormDetailRow::getFormId, formId));
        formMapper.deleteById(formId);

        // 删除成功后触发 AFTER_DEL 业务公式（如库存回补），失败则整个删除回滚
        businessFormulaEngine.onDelete(code, snapshot);
    }

    private String generateFormNo(TemplateMeta meta) {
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

    private void validate(TemplateMeta meta,
                          Map<String, Object> master,
                          Map<String, List<Map<String, Object>>> details) {
        for (TemplateMasterField field : meta.masterFields()) {
            boolean required = Integer.valueOf(1).equals(field.getIsRequired())
                    && !Integer.valueOf(1).equals(field.getIsVirtual())
                    && !Integer.valueOf(1).equals(field.getIsPk());
            if (required && isBlank(master.get(field.getFieldCode()))) {
                throw new IllegalArgumentException("请填写：" + field.getFieldName());
            }
        }

        for (DetailTableMeta dt : meta.detailTables()) {
            List<Map<String, Object>> rows = details.getOrDefault(dt.table().getDetailCode(), List.of());
            if (rows.isEmpty()) {
                throw new IllegalArgumentException(dt.table().getDetailName() + "至少需要一行明细");
            }
            for (int i = 0; i < rows.size(); i++) {
                Map<String, Object> row = rows.get(i);
                for (TemplateDetailField field : dt.fields()) {
                    boolean required = Integer.valueOf(1).equals(field.getIsRequired())
                            && !Integer.valueOf(1).equals(field.getIsVirtual());
                    if (required && isBlank(row.get(field.getFieldCode()))) {
                        throw new IllegalArgumentException("第 " + (i + 1) + " 行请填写：" + field.getFieldName());
                    }
                }
            }
        }
    }

    private boolean isBlank(Object value) {
        return value == null || String.valueOf(value).isBlank();
    }

    private Map<String, Object> readMap(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            return objectMapper.readValue(json, MAP_TYPE);
        } catch (Exception e) {
            throw new IllegalStateException("元数据 JSON 解析失败", e);
        }
    }

    private String writeJson(Map<String, Object> map) {
        try {
            return objectMapper.writeValueAsString(map);
        } catch (Exception e) {
            throw new IllegalStateException("业务数据序列化失败", e);
        }
    }
}
