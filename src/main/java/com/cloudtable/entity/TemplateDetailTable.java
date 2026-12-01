package com.cloudtable.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * 明细表格定义：属于模板内部结构（不是独立模板），一个模板可定义多个明细表。
 */
@TableName("template_detail_table")
public class TemplateDetailTable {

    @TableId(value = "dt_id", type = IdType.AUTO)
    private Long dtId;
    private Long templateId;
    private String detailCode;
    private String detailName;
    private Integer allowAddRow;
    private Integer allowDelRow;
    private Integer sort;
    private String remark;

    public Long getDtId() { return dtId; }
    public void setDtId(Long dtId) { this.dtId = dtId; }
    public Long getTemplateId() { return templateId; }
    public void setTemplateId(Long templateId) { this.templateId = templateId; }
    public String getDetailCode() { return detailCode; }
    public void setDetailCode(String detailCode) { this.detailCode = detailCode; }
    public String getDetailName() { return detailName; }
    public void setDetailName(String detailName) { this.detailName = detailName; }
    public Integer getAllowAddRow() { return allowAddRow; }
    public void setAllowAddRow(Integer allowAddRow) { this.allowAddRow = allowAddRow; }
    public Integer getAllowDelRow() { return allowDelRow; }
    public void setAllowDelRow(Integer allowDelRow) { this.allowDelRow = allowDelRow; }
    public Integer getSort() { return sort; }
    public void setSort(Integer sort) { this.sort = sort; }
    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }
}
