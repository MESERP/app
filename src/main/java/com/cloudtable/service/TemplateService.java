package com.cloudtable.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cloudtable.dto.DetailTableMeta;
import com.cloudtable.dto.TemplateMeta;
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
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 模板元数据读取：模板本身、主字段、明细表与字段、公式规则。
 */
@Service
public class TemplateService {

    private final TemplateMapper templateMapper;
    private final TemplateMasterFieldMapper masterFieldMapper;
    private final TemplateDetailTableMapper detailTableMapper;
    private final TemplateDetailFieldMapper detailFieldMapper;
    private final FormulaRuleMapper ruleMapper;

    public TemplateService(TemplateMapper templateMapper,
                           TemplateMasterFieldMapper masterFieldMapper,
                           TemplateDetailTableMapper detailTableMapper,
                           TemplateDetailFieldMapper detailFieldMapper,
                           FormulaRuleMapper ruleMapper) {
        this.templateMapper = templateMapper;
        this.masterFieldMapper = masterFieldMapper;
        this.detailTableMapper = detailTableMapper;
        this.detailFieldMapper = detailFieldMapper;
        this.ruleMapper = ruleMapper;
    }

    public List<Template> list() {
        return templateMapper.selectList(new LambdaQueryWrapper<Template>()
                .eq(Template::getIsEnable, 1)
                .orderByAsc(Template::getTemplateId));
    }

    public Template getByCode(String code) {
        Template template = templateMapper.selectOne(new LambdaQueryWrapper<Template>()
                .eq(Template::getTemplateCode, code));
        if (template == null) {
            throw new IllegalArgumentException("模板不存在：" + code);
        }
        return template;
    }

    public TemplateMeta getMeta(String code) {
        Template template = getByCode(code);

        List<TemplateMasterField> masterFields = masterFieldMapper.selectList(
                new LambdaQueryWrapper<TemplateMasterField>()
                        .eq(TemplateMasterField::getTemplateId, template.getTemplateId())
                        .orderByAsc(TemplateMasterField::getSort));

        List<TemplateDetailTable> detailTables = detailTableMapper.selectList(
                new LambdaQueryWrapper<TemplateDetailTable>()
                        .eq(TemplateDetailTable::getTemplateId, template.getTemplateId())
                        .orderByAsc(TemplateDetailTable::getSort));

        List<DetailTableMeta> detailMetas = detailTables.stream()
                .map(table -> new DetailTableMeta(table,
                        detailFieldMapper.selectList(new LambdaQueryWrapper<TemplateDetailField>()
                                .eq(TemplateDetailField::getDtId, table.getDtId())
                                .orderByAsc(TemplateDetailField::getSort))))
                .toList();

        List<FormulaRule> rules = ruleMapper.selectList(new LambdaQueryWrapper<FormulaRule>()
                .eq(FormulaRule::getTemplateId, template.getTemplateId())
                .orderByAsc(FormulaRule::getSort));

        return new TemplateMeta(template, masterFields, detailMetas, rules);
    }
}
