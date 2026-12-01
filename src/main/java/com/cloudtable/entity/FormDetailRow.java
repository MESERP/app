package com.cloudtable.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 单据明细行：归属某个表单实例与某个明细表格定义。
 */
@TableName("form_detail_row")
public class FormDetailRow {

    @TableId(value = "row_id", type = IdType.AUTO)
    private Long rowId;
    private Long formId;
    private Long dtId;
    private String rowUuid;
    private String rowData;
    private Integer rowSort;
    private LocalDateTime createdAt;

    public Long getRowId() { return rowId; }
    public void setRowId(Long rowId) { this.rowId = rowId; }
    public Long getFormId() { return formId; }
    public void setFormId(Long formId) { this.formId = formId; }
    public Long getDtId() { return dtId; }
    public void setDtId(Long dtId) { this.dtId = dtId; }
    public String getRowUuid() { return rowUuid; }
    public void setRowUuid(String rowUuid) { this.rowUuid = rowUuid; }
    public String getRowData() { return rowData; }
    public void setRowData(String rowData) { this.rowData = rowData; }
    public Integer getRowSort() { return rowSort; }
    public void setRowSort(Integer rowSort) { this.rowSort = rowSort; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
