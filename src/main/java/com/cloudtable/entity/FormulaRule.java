package com.cloudtable.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 规则表：ruleType=1 填表公式（前端执行）；ruleType=2 业务公式（服务端事务执行）。
 */
@TableName("formula_rule")
public class FormulaRule {

    @TableId(value = "rule_id", type = IdType.AUTO)
    private Long ruleId;
    private Long templateId;
    private String ruleCode;
    private String ruleName;
    private Integer ruleType;
    private String triggerEvent;
    private String triggerCondition;
    private String actionList;
    private Integer isEnable;
    private Integer sort;
    private LocalDateTime createdAt;

    public Long getRuleId() { return ruleId; }
    public void setRuleId(Long ruleId) { this.ruleId = ruleId; }
    public Long getTemplateId() { return templateId; }
    public void setTemplateId(Long templateId) { this.templateId = templateId; }
    public String getRuleCode() { return ruleCode; }
    public void setRuleCode(String ruleCode) { this.ruleCode = ruleCode; }
    public String getRuleName() { return ruleName; }
    public void setRuleName(String ruleName) { this.ruleName = ruleName; }
    public Integer getRuleType() { return ruleType; }
    public void setRuleType(Integer ruleType) { this.ruleType = ruleType; }
    public String getTriggerEvent() { return triggerEvent; }
    public void setTriggerEvent(String triggerEvent) { this.triggerEvent = triggerEvent; }
    public String getTriggerCondition() { return triggerCondition; }
    public void setTriggerCondition(String triggerCondition) { this.triggerCondition = triggerCondition; }
    public String getActionList() { return actionList; }
    public void setActionList(String actionList) { this.actionList = actionList; }
    public Integer getIsEnable() { return isEnable; }
    public void setIsEnable(Integer isEnable) { this.isEnable = isEnable; }
    public Integer getSort() { return sort; }
    public void setSort(Integer sort) { this.sort = sort; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
