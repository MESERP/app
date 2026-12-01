package com.cloudtable.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 表单详情视图。
 */
public record FormView(
        Long formId,
        String formNo,
        String flowStatus,
        LocalDateTime createdAt,
        Map<String, Object> masterData,
        Map<String, List<Map<String, Object>>> details) {
}
