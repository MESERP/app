package com.cloudtable.config;

import com.cloudtable.dto.FormSaveRequest;
import com.cloudtable.entity.FormulaRule;
import com.cloudtable.entity.Template;
import com.cloudtable.entity.TemplateDetailField;
import com.cloudtable.entity.TemplateDetailTable;
import com.cloudtable.entity.TemplateMasterField;
import com.cloudtable.mapper.FormulaRuleMapper;
import com.cloudtable.mapper.TemplateDetailFieldMapper;
import com.cloudtable.mapper.TemplateDetailTableMapper;
import com.cloudtable.mapper.TemplateMapper;
import com.cloudtable.mapper.TemplateMasterFieldMapper;
import com.cloudtable.service.FormService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 内置演示模板：客户档案（基础档案）与采购订单（主从业务单据 + 填表公式）。
 */
@Component
public class DataSeeder implements CommandLineRunner {

    private final TemplateMapper templateMapper;
    private final TemplateMasterFieldMapper masterFieldMapper;
    private final TemplateDetailTableMapper detailTableMapper;
    private final TemplateDetailFieldMapper detailFieldMapper;
    private final FormulaRuleMapper ruleMapper;
    private final FormService formService;

    public DataSeeder(TemplateMapper templateMapper,
                      TemplateMasterFieldMapper masterFieldMapper,
                      TemplateDetailTableMapper detailTableMapper,
                      TemplateDetailFieldMapper detailFieldMapper,
                      FormulaRuleMapper ruleMapper,
                      FormService formService) {
        this.templateMapper = templateMapper;
        this.masterFieldMapper = masterFieldMapper;
        this.detailTableMapper = detailTableMapper;
        this.detailFieldMapper = detailFieldMapper;
        this.ruleMapper = ruleMapper;
        this.formService = formService;
    }

    @Override
    public void run(String... args) {
        if (templateMapper.selectCount(null) > 0) {
            return;
        }
        seedCustomer();
        seedPurchaseOrder();
        seedStock();
        seedOutbound();
    }

    private void seedCustomer() {
        Template template = newTemplate("CUSTOMER", "客户档案", 1, null, "客户基础档案");
        templateMapper.insert(template);
        Long templateId = template.getTemplateId();

        createMasterField(templateId, "custNo", "客户编号", "Text", 1, 1, 1, 0, null, "", 0);
        createMasterField(templateId, "custName", "客户名称", "Text", 0, 1, 0, 0, null, "", 1);
        createMasterField(templateId, "contact", "联系人", "Text", 0, 0, 0, 0, null, "", 2);
        createMasterField(templateId, "phone", "联系电话", "Text", 0, 0, 0, 0, null, "", 3);
        createMasterField(templateId, "level", "客户等级", "Select", 0, 0, 0, 0,
                "{\"options\":[\"A\",\"B\",\"C\"]}", "A", 4);
    }

    private void seedPurchaseOrder() {
        Template template = newTemplate("PO", "采购订单", 2,
                "{\"noPrefix\":\"PO\",\"dateFormat\":\"yyyyMMdd\"}", "采购业务单据，演示主从表与填表公式");
        templateMapper.insert(template);
        Long templateId = template.getTemplateId();

        createMasterField(templateId, "orderNo", "订单编号", "Text", 1, 1, 1, 0, null, "", 0);
        createMasterField(templateId, "supplier", "供应商", "Text", 0, 1, 0, 0, null, "", 1);
        createMasterField(templateId, "orderDate", "订单日期", "Date", 0, 1, 0, 0, null, "", 2);
        createMasterField(templateId, "totalAmount", "订单金额", "Number", 0, 0, 1, 0, null, "0", 3);
        createMasterField(templateId, "remark", "备注", "Text", 0, 0, 0, 0, null, "", 4);

        TemplateDetailTable items = new TemplateDetailTable();
        items.setTemplateId(templateId);
        items.setDetailCode("items");
        items.setDetailName("商品明细");
        items.setAllowAddRow(1);
        items.setAllowDelRow(1);
        items.setSort(0);
        items.setRemark("订单商品行");
        detailTableMapper.insert(items);

        createDetailField(items.getDtId(), "goods", "商品名称", "Text", 1, 0, "", 0);
        createDetailField(items.getDtId(), "qty", "数量", "Number", 1, 0, "1", 1);
        createDetailField(items.getDtId(), "price", "单价", "Number", 1, 0, "0", 2);
        createDetailField(items.getDtId(), "amount", "金额", "Number", 0, 1, "0", 3);

        // 填表公式：行内金额 = 数量 × 单价
        createRule(templateId, "items_amount_qty", "数量变化重算金额", 1, "onChange",
                "{\"scope\":\"detail\",\"detailCode\":\"items\",\"field\":\"qty\"}",
                "[{\"type\":\"assign\",\"target\":{\"scope\":\"detail\",\"detailCode\":\"items\",\"field\":\"amount\"},\"expr\":\"qty * price\"}]", 0);
        createRule(templateId, "items_amount_price", "单价变化重算金额", 1, "onChange",
                "{\"scope\":\"detail\",\"detailCode\":\"items\",\"field\":\"price\"}",
                "[{\"type\":\"assign\",\"target\":{\"scope\":\"detail\",\"detailCode\":\"items\",\"field\":\"amount\"},\"expr\":\"qty * price\"}]", 1);
        // 填表公式：主表订单金额 = 明细金额汇总
        createRule(templateId, "total_amount", "明细变化汇总订单金额", 1, "onChange",
                "{\"scope\":\"detail\",\"detailCode\":\"items\",\"field\":\"amount\"}",
                "[{\"type\":\"assign\",\"target\":{\"scope\":\"master\",\"field\":\"totalAmount\"},\"expr\":\"SUM(items.amount)\"}]", 2);

        seedSampleOrder();
    }

    private void seedSampleOrder() {
        Map<String, Object> master = new LinkedHashMap<>();
        master.put("supplier", "华东供应链有限公司");
        master.put("orderDate", LocalDate.now().toString());
        master.put("totalAmount", 2400);
        master.put("remark", "系统内置示例单据");

        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("goods", "A4 复印纸", "qty", 20, "price", 100, "amount", 2000));
        rows.add(row("goods", "中性笔", "qty", 40, "price", 10, "amount", 400));

        formService.save("PO", new FormSaveRequest(null, master, Map.of("items", rows)));
    }

    private void seedStock() {
        Template template = newTemplate("STOCK", "库存台账", 1,
                "{\"noPrefix\":\"ST\",\"dateFormat\":\"yyyyMMdd\"}",
                "按商品 + 仓库维护可用库存，供出库业务公式扣减与回补");
        templateMapper.insert(template);
        Long templateId = template.getTemplateId();

        createMasterField(templateId, "stockNo", "台账编号", "Text", 1, 1, 1, 0, null, "", 0);
        createMasterField(templateId, "goods", "商品名称", "Text", 0, 1, 0, 0, null, "", 1);
        createMasterField(templateId, "warehouse", "仓库", "Text", 0, 1, 0, 0, null, "", 2);
        createMasterField(templateId, "qty", "库存数量", "Number", 0, 1, 0, 0, null, "0", 3);

        formService.save("STOCK", new FormSaveRequest(null,
                row("goods", "A4 复印纸", "warehouse", "上海仓", "qty", 100), Map.of()));
        formService.save("STOCK", new FormSaveRequest(null,
                row("goods", "中性笔", "warehouse", "上海仓", "qty", 200), Map.of()));
    }

    private void seedOutbound() {
        Template template = newTemplate("OUT", "出库单", 2,
                "{\"noPrefix\":\"OUT\",\"dateFormat\":\"yyyyMMdd\"}",
                "出库单据：保存自动扣减库存，删除自动回补，库存不足整体回滚");
        templateMapper.insert(template);
        Long templateId = template.getTemplateId();

        createMasterField(templateId, "outNo", "出库单号", "Text", 1, 1, 1, 0, null, "", 0);
        createMasterField(templateId, "warehouse", "出库仓库", "Text", 0, 1, 0, 0, null, "", 1);
        createMasterField(templateId, "outDate", "出库日期", "Date", 0, 1, 0, 0, null, "", 2);
        createMasterField(templateId, "remark", "备注", "Text", 0, 0, 0, 0, null, "", 3);

        TemplateDetailTable items = new TemplateDetailTable();
        items.setTemplateId(templateId);
        items.setDetailCode("items");
        items.setDetailName("出库明细");
        items.setAllowAddRow(1);
        items.setAllowDelRow(1);
        items.setSort(0);
        items.setRemark("出库商品行");
        detailTableMapper.insert(items);

        createDetailField(items.getDtId(), "goods", "商品名称", "Text", 1, 0, "", 0);
        createDetailField(items.getDtId(), "qty", "出库数量", "Number", 1, 0, "1", 1);
        createDetailField(items.getDtId(), "remark", "备注", "Text", 0, 0, "", 2);

        // 业务公式：保存后遍历明细，按 商品+仓库 扣减库存；库存不足整体回滚
        createRule(templateId, "out_deduct_stock", "出库扣减库存", 2, "AFTER_SAVE", null, """
                {
                  "loop": {"over": "details.items", "as": "row"},
                  "actions": [
                    {"type": "query", "templateCode": "STOCK", "as": "stock",
                     "match": {"goods": "=row.goods", "warehouse": "=master.warehouse"}},
                    {"type": "assert", "expr": "stock != nil", "message": "未找到对应库存记录，无法出库"},
                    {"type": "assert", "expr": "stock.qty >= row.qty",
                     "message": "=('库存不足：' + row.goods + '，当前库存 ' + stock.qty + '，本次出库 ' + row.qty)"},
                    {"type": "update", "target": "stock", "sets": {"qty": "stock.qty - row.qty"}}
                  ]
                }
                """.strip(), 0);

        // 业务公式：删除出库单后回补库存
        createRule(templateId, "out_restore_stock", "删除出库单回补库存", 2, "AFTER_DEL", null, """
                {
                  "loop": {"over": "details.items", "as": "row"},
                  "actions": [
                    {"type": "query", "templateCode": "STOCK", "as": "stock",
                     "match": {"goods": "=row.goods", "warehouse": "=master.warehouse"}},
                    {"type": "assert", "expr": "stock != nil", "message": "未找到对应库存记录，无法回补"},
                    {"type": "update", "target": "stock", "sets": {"qty": "stock.qty + row.qty"}}
                  ]
                }
                """.strip(), 1);
    }

    private Template newTemplate(String code, String name, int type, String configMeta, String remark) {
        Template template = new Template();
        template.setTemplateCode(code);
        template.setTemplateName(name);
        template.setType(type);
        template.setIsEnable(1);
        template.setIsArchived(0);
        template.setRemark(remark);
        template.setConfigMeta(configMeta);
        template.setCreatorId(1L);
        template.setCreatedAt(LocalDateTime.now());
        template.setUpdatedAt(LocalDateTime.now());
        return template;
    }

    private void createMasterField(Long templateId, String code, String name, String dataType,
                                   int isPk, int required, int readonly, int virtual,
                                   String validatorMeta, String defaultExpr, int sort) {
        TemplateMasterField field = new TemplateMasterField();
        field.setTemplateId(templateId);
        field.setFieldCode(code);
        field.setFieldName(name);
        field.setDataType(dataType);
        field.setIsPk(isPk);
        field.setIsRequired(required);
        field.setIsReadonly(readonly);
        field.setIsVirtual(virtual);
        field.setValidatorMeta(validatorMeta);
        field.setDefaultExpr(defaultExpr);
        field.setSort(sort);
        masterFieldMapper.insert(field);
    }

    private void createDetailField(Long dtId, String code, String name, String dataType,
                                   int required, int readonly, String defaultExpr, int sort) {
        TemplateDetailField field = new TemplateDetailField();
        field.setDtId(dtId);
        field.setFieldCode(code);
        field.setFieldName(name);
        field.setDataType(dataType);
        field.setIsRequired(required);
        field.setIsReadonly(readonly);
        field.setIsVirtual(0);
        field.setDefaultExpr(defaultExpr);
        field.setSort(sort);
        detailFieldMapper.insert(field);
    }

    private void createRule(Long templateId, String code, String name, int type, String event,
                            String condition, String actions, int sort) {
        FormulaRule rule = new FormulaRule();
        rule.setTemplateId(templateId);
        rule.setRuleCode(code);
        rule.setRuleName(name);
        rule.setRuleType(type);
        rule.setTriggerEvent(event);
        rule.setTriggerCondition(condition);
        rule.setActionList(actions);
        rule.setIsEnable(1);
        rule.setSort(sort);
        rule.setCreatedAt(LocalDateTime.now());
        ruleMapper.insert(rule);
    }

    private Map<String, Object> row(Object... pairs) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            row.put(String.valueOf(pairs[i]), pairs[i + 1]);
        }
        return row;
    }
}
