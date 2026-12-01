package com.cloudtable.dto;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 总表（单据列表）行视图。
 */
public record FormListItem(
        Long formId,
        String formNo,
        String flowStatus,
        LocalDateTime createdAt,
        Map<String, Object> masterData) {
}
