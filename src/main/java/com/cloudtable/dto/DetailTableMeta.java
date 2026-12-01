package com.cloudtable.dto;

import com.cloudtable.entity.TemplateDetailField;
import com.cloudtable.entity.TemplateDetailTable;

import java.util.List;

/**
 * 明细表格元数据（明细定义 + 列定义）。
 */
public record DetailTableMeta(TemplateDetailTable table, List<TemplateDetailField> fields) {
}
