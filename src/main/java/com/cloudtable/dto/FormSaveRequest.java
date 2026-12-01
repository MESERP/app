package com.cloudtable.dto;

import java.util.List;
import java.util.Map;

/**
 * 表单保存请求：主数据 + 各明细表行数据，一次提交。
 */
public record FormSaveRequest(
        Long formId,
        Map<String, Object> masterData,
        Map<String, List<Map<String, Object>>> details) {
}
