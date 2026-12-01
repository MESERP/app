package com.cloudtable.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * 模板主字段（单据头字段），一条单据只有一份值。
 */
@TableName("template_master_field")
public class TemplateMasterField {

    @TableId(value = "mf_id", type = IdType.AUTO)
    private Long mfId;
    private Long templateId;
    private String fieldCode;
    private String fieldName;
    /** Text / Number / Date / Select / Ref / Attachment / Checkbox */
    private String dataType;
    private Integer isPk;
    private Integer isRequired;
    private Integer isVirtual;
    private Integer isReadonly;
    private String validatorMeta;
    private String defaultExpr;
    private Integer sort;
    private String remark;

    public Long getMfId() { return mfId; }
    public void setMfId(Long mfId) { this.mfId = mfId; }
    public Long getTemplateId() { return templateId; }
    public void setTemplateId(Long templateId) { this.templateId = templateId; }
    public String getFieldCode() { return fieldCode; }
    public void setFieldCode(String fieldCode) { this.fieldCode = fieldCode; }
    public String getFieldName() { return fieldName; }
    public void setFieldName(String fieldName) { this.fieldName = fieldName; }
    public String getDataType() { return dataType; }
    public void setDataType(String dataType) { this.dataType = dataType; }
    public Integer getIsPk() { return isPk; }
    public void setIsPk(Integer isPk) { this.isPk = isPk; }
    public Integer getIsRequired() { return isRequired; }
    public void setIsRequired(Integer isRequired) { this.isRequired = isRequired; }
    public Integer getIsVirtual() { return isVirtual; }
    public void setIsVirtual(Integer isVirtual) { this.isVirtual = isVirtual; }
    public Integer getIsReadonly() { return isReadonly; }
    public void setIsReadonly(Integer isReadonly) { this.isReadonly = isReadonly; }
    public String getValidatorMeta() { return validatorMeta; }
    public void setValidatorMeta(String validatorMeta) { this.validatorMeta = validatorMeta; }
    public String getDefaultExpr() { return defaultExpr; }
    public void setDefaultExpr(String defaultExpr) { this.defaultExpr = defaultExpr; }
    public Integer getSort() { return sort; }
    public void setSort(Integer sort) { this.sort = sort; }
    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }
}
