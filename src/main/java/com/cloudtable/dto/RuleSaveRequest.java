package com.cloudtable.dto;

/**
 * 业务公式规则的保存请求（ruleType=2）。
 */
public record RuleSaveRequest(
        String ruleCode,
        String ruleName,
        String triggerEvent,
        String triggerCondition,
        String actionList,
        Integer isEnable,
        Integer sort) {
}
