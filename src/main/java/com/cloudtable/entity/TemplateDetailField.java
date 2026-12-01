package com.cloudtable.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * 明细字段：归属某个明细表格（dt_id），不是直接归属模板。
 */
@TableName("template_detail_field")
public class TemplateDetailField {

    @TableId(value = "df_id", type = IdType.AUTO)
    private Long dfId;
    private Long dtId;
    private String fieldCode;
    private String fieldName;
    private String dataType;
    private Integer isRequired;
    private Integer isVirtual;
    private Integer isReadonly;
    private String validatorMeta;
    private String defaultExpr;
    private Integer sort;
    private String remark;

    public Long getDfId() { return dfId; }
    public void setDfId(Long dfId) { this.dfId = dfId; }
    public Long getDtId() { return dtId; }
    public void setDtId(Long dtId) { this.dtId = dtId; }
    public String getFieldCode() { return fieldCode; }
    public void setFieldCode(String fieldCode) { this.fieldCode = fieldCode; }
    public String getFieldName() { return fieldName; }
    public void setFieldName(String fieldName) { this.fieldName = fieldName; }
    public String getDataType() { return dataType; }
    public void setDataType(String dataType) { this.dataType = dataType; }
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
