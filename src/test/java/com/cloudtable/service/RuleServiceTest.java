package com.cloudtable.service;

import com.cloudtable.dto.DetailTableMeta;
import com.cloudtable.dto.RuleSaveRequest;
import com.cloudtable.dto.TemplateMeta;
import com.cloudtable.entity.FormulaRule;
import com.cloudtable.entity.Template;
import com.cloudtable.entity.TemplateDetailTable;
import com.cloudtable.mapper.FormulaRuleMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 业务公式可视化编辑器后端（RuleService）的单元测试：
 * 覆盖创建/更新/删除及其配置合法性校验。
 */
class RuleServiceTest {

    private static final String TEMPLATE_CODE = "OUT";
    private static final long TEMPLATE_ID = 4L;

    private static final String VALID_ACTIONS = """
            {"loop":{"over":"details.items","as":"row"},"actions":[
              {"type":"query","templateCode":"OUT","as":"stock","match":{"goods":"=row.goods"}},
              {"type":"assert","expr":"stock != nil","message":"未找到库存"},
              {"type":"update","target":"stock","sets":{"qty":"stock.qty - row.qty"}}
            ]}
            """;

    private TemplateService templateService;
    private FormulaRuleMapper ruleMapper;
    private RuleService ruleService;

    @BeforeEach
    void setUp() {
        templateService = mock(TemplateService.class);
        ruleMapper = mock(FormulaRuleMapper.class);
        ruleService = new RuleService(templateService, ruleMapper, new ObjectMapper());

        Template template = new Template();
        template.setTemplateId(TEMPLATE_ID);
        template.setTemplateCode(TEMPLATE_CODE);
        template.setTemplateName("出库单");
        template.setType(2);

        TemplateDetailTable items = new TemplateDetailTable();
        items.setDtId(9L);
        items.setDetailCode("items");
        items.setDetailName("出库明细");

        TemplateMeta meta = new TemplateMeta(template, List.of(),
                List.of(new DetailTableMeta(items, List.of())), List.of());

        when(templateService.getByCode(TEMPLATE_CODE)).thenReturn(template);
        when(templateService.getMeta(TEMPLATE_CODE)).thenReturn(meta);
        when(ruleMapper.selectOne(any())).thenReturn(null);
        when(ruleMapper.selectList(any())).thenReturn(List.of());
    }

    /* ---------------- 创建 ---------------- */

    @Test
    void createShouldFillBusinessRuleDefaults() {
        RuleSaveRequest request = new RuleSaveRequest(
                null, " 出库校验数量 ", "after_save",
                "{\"condition\":\"master.warehouse != nil\"}",
                VALID_ACTIONS, null, null);

        FormulaRule rule = ruleService.create(TEMPLATE_CODE, request);

        assertThat(rule.getRuleType()).isEqualTo(2);
        assertThat(rule.getTemplateId()).isEqualTo(TEMPLATE_ID);
        assertThat(rule.getRuleName()).isEqualTo("出库校验数量");
        assertThat(rule.getTriggerEvent()).isEqualTo("AFTER_SAVE");
        assertThat(rule.getTriggerCondition()).contains("master.warehouse");
        assertThat(rule.getIsEnable()).isEqualTo(1);
        assertThat(rule.getSort()).isZero();
        assertThat(rule.getRuleCode()).startsWith("out_rule_");
        assertThat(rule.getCreatedAt()).isNotNull();

        ArgumentCaptor<FormulaRule> captor = ArgumentCaptor.forClass(FormulaRule.class);
        verify(ruleMapper).insert(captor.capture());
        assertThat(captor.getValue()).isSameAs(rule);
    }

    @Test
    void createShouldKeepExplicitCodeAndDisabledState() {
        RuleSaveRequest request = new RuleSaveRequest(
                "out_custom", "自定义规则", "AFTER_DEL", "", VALID_ACTIONS, 0, 7);

        FormulaRule rule = ruleService.create(TEMPLATE_CODE, request);

        assertThat(rule.getRuleCode()).isEqualTo("out_custom");
        assertThat(rule.getIsEnable()).isZero();
        assertThat(rule.getSort()).isEqualTo(7);
        assertThat(rule.getTriggerCondition()).isNull();
    }

    @Test
    void createShouldRejectBlankName() {
        assertThatThrownBy(() -> ruleService.create(TEMPLATE_CODE,
                new RuleSaveRequest(null, "  ", "AFTER_SAVE", null, VALID_ACTIONS, 1, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("规则名称");
        verify(ruleMapper, never()).insert(any(FormulaRule.class));
    }

    @Test
    void createShouldRejectUnsupportedTriggerEvent() {
        assertThatThrownBy(() -> ruleService.create(TEMPLATE_CODE,
                new RuleSaveRequest(null, "规则", "onChange", null, VALID_ACTIONS, 1, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("触发时机");
    }

    @Test
    void createShouldRejectMalformedActionList() {
        assertThatThrownBy(() -> ruleService.create(TEMPLATE_CODE,
                new RuleSaveRequest(null, "规则", "AFTER_SAVE", null, "{oops", 1, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("不是合法 JSON");
    }

    @Test
    void createShouldRejectNonObjectActionList() {
        assertThatThrownBy(() -> ruleService.create(TEMPLATE_CODE,
                new RuleSaveRequest(null, "规则", "AFTER_SAVE", null, "[]", 1, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("JSON 对象");
    }

    @Test
    void createShouldRejectEmptyActions() {
        assertThatThrownBy(() -> ruleService.create(TEMPLATE_CODE,
                new RuleSaveRequest(null, "规则", "AFTER_SAVE", null, "{\"actions\":[]}", 1, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("至少需要一个");
    }

    @Test
    void createShouldRejectUnsupportedActionType() {
        assertThatThrownBy(() -> ruleService.create(TEMPLATE_CODE,
                new RuleSaveRequest(null, "规则", "AFTER_SAVE", null,
                        "{\"actions\":[{\"type\":\"fly\"}]}", 1, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("不支持");
    }

    @Test
    void createShouldRejectQueryWithoutAlias() {
        assertThatThrownBy(() -> ruleService.create(TEMPLATE_CODE,
                new RuleSaveRequest(null, "规则", "AFTER_SAVE", null,
                        "{\"actions\":[{\"type\":\"query\",\"templateCode\":\"OUT\"}]}", 1, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("结果别名");
    }

    @Test
    void createShouldRejectUpdateWithoutSets() {
        assertThatThrownBy(() -> ruleService.create(TEMPLATE_CODE,
                new RuleSaveRequest(null, "规则", "AFTER_SAVE", null,
                        "{\"actions\":[{\"type\":\"update\",\"target\":\"stock\",\"sets\":{}}]}", 1, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("sets");
    }

    @Test
    void createShouldRejectAssignWithoutExpression() {
        assertThatThrownBy(() -> ruleService.create(TEMPLATE_CODE,
                new RuleSaveRequest(null, "规则", "AFTER_SAVE", null,
                        "{\"actions\":[{\"type\":\"assign\",\"field\":\"totalAmount\"}]}", 1, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("赋值表达式");
    }

    @Test
    void createShouldRejectUnknownLoopDetail() {
        assertThatThrownBy(() -> ruleService.create(TEMPLATE_CODE,
                new RuleSaveRequest(null, "规则", "AFTER_SAVE", null,
                        "{\"loop\":{\"over\":\"details.missing\",\"as\":\"row\"},\"actions\":[{\"type\":\"assert\",\"expr\":\"true\"}]}",
                        1, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("明细不存在");
    }

    @Test
    void createShouldRejectLoopWithoutRowAlias() {
        assertThatThrownBy(() -> ruleService.create(TEMPLATE_CODE,
                new RuleSaveRequest(null, "规则", "AFTER_SAVE", null,
                        "{\"loop\":{\"over\":\"details.items\"},\"actions\":[{\"type\":\"assert\",\"expr\":\"true\"}]}",
                        1, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("行变量名");
    }

    @Test
    void createShouldRejectDuplicateRuleCode() {
        FormulaRule existing = new FormulaRule();
        existing.setRuleId(99L);
        existing.setTemplateId(TEMPLATE_ID);
        when(ruleMapper.selectOne(any())).thenReturn(existing);

        assertThatThrownBy(() -> ruleService.create(TEMPLATE_CODE,
                new RuleSaveRequest("dup_code", "重复规则", "AFTER_SAVE", null, VALID_ACTIONS, 1, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("规则编码已存在");
    }

    @Test
    void createShouldRejectInvalidConditionJson() {
        assertThatThrownBy(() -> ruleService.create(TEMPLATE_CODE,
                new RuleSaveRequest(null, "规则", "AFTER_SAVE", "{bad", VALID_ACTIONS, 1, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("执行条件");
    }

    /* ---------------- 更新 ---------------- */

    @Test
    void updateShouldApplyChangesAndAllowDisabling() {
        FormulaRule existing = businessRule(5L);
        when(ruleMapper.selectById(5L)).thenReturn(existing);
        when(ruleMapper.selectOne(any())).thenReturn(existing);

        FormulaRule updated = ruleService.update(TEMPLATE_CODE, 5L,
                new RuleSaveRequest("out_deduct_stock", "出库扣减库存-改", "AFTER_DEL",
                        "master.warehouse == '上海仓'", VALID_ACTIONS, 0, 3));

        assertThat(updated.getRuleName()).isEqualTo("出库扣减库存-改");
        assertThat(updated.getTriggerEvent()).isEqualTo("AFTER_DEL");
        assertThat(updated.getIsEnable()).isZero();
        assertThat(updated.getSort()).isEqualTo(3);
        assertThat(updated.getTriggerCondition()).isEqualTo("master.warehouse == '上海仓'");
        verify(ruleMapper).updateById(existing);
    }

    @Test
    void updateShouldRejectFillingFormulaRule() {
        FormulaRule fillingRule = businessRule(6L);
        fillingRule.setRuleType(1);
        when(ruleMapper.selectById(6L)).thenReturn(fillingRule);

        assertThatThrownBy(() -> ruleService.update(TEMPLATE_CODE, 6L,
                new RuleSaveRequest("items_amount_qty", "填表公式", "AFTER_SAVE", null, VALID_ACTIONS, 1, 0)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("不是业务公式");
    }

    @Test
    void updateShouldRejectRuleOfAnotherTemplate() {
        FormulaRule other = businessRule(7L);
        other.setTemplateId(999L);
        when(ruleMapper.selectById(7L)).thenReturn(other);

        assertThatThrownBy(() -> ruleService.update(TEMPLATE_CODE, 7L,
                new RuleSaveRequest("code", "规则", "AFTER_SAVE", null, VALID_ACTIONS, 1, 0)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("不存在");
    }

    /* ---------------- 删除 ---------------- */

    @Test
    void deleteShouldRemoveBusinessRule() {
        when(ruleMapper.selectById(5L)).thenReturn(businessRule(5L));

        ruleService.delete(TEMPLATE_CODE, 5L);

        verify(ruleMapper).deleteById(5L);
    }

    @Test
    void deleteShouldRejectFillingFormulaRule() {
        FormulaRule fillingRule = businessRule(6L);
        fillingRule.setRuleType(1);
        when(ruleMapper.selectById(6L)).thenReturn(fillingRule);

        assertThatThrownBy(() -> ruleService.delete(TEMPLATE_CODE, 6L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("不是业务公式");
        verify(ruleMapper, never()).deleteById(6L);
    }

    private FormulaRule businessRule(Long ruleId) {
        FormulaRule rule = new FormulaRule();
        rule.setRuleId(ruleId);
        rule.setTemplateId(TEMPLATE_ID);
        rule.setRuleCode("out_deduct_stock");
        rule.setRuleName("出库扣减库存");
        rule.setRuleType(2);
        rule.setTriggerEvent("AFTER_SAVE");
        rule.setActionList(VALID_ACTIONS);
        rule.setIsEnable(1);
        rule.setSort(0);
        return rule;
    }
}
