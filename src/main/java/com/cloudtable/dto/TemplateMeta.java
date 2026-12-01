package com.cloudtable.dto;

import com.cloudtable.entity.FormulaRule;
import com.cloudtable.entity.Template;
import com.cloudtable.entity.TemplateMasterField;

import java.util.List;

/**
 * 模板完整元数据：模板 + 主字段 + 明细表 + 公式规则。
 */
public record TemplateMeta(
        Template template,
        List<TemplateMasterField> masterFields,
        List<DetailTableMeta> detailTables,
        List<FormulaRule> rules) {
}
