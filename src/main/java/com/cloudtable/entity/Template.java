package com.cloudtable.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 模板主表：一个模板 = 一套主从单据模型，界面、字段、规则全部挂靠模板。
 */
@TableName("template")
public class Template {

    @TableId(value = "template_id", type = IdType.AUTO)
    private Long templateId;
    private String templateCode;
    private String templateName;
    /** 1 基础档案 2 业务单据 3 汇总视图 */
    private Integer type;
    private Integer isEnable;
    private Integer isArchived;
    private String remark;
    private String layoutMeta;
    private String printMeta;
    private String configMeta;
    private Long creatorId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Long getTemplateId() { return templateId; }
    public void setTemplateId(Long templateId) { this.templateId = templateId; }
    public String getTemplateCode() { return templateCode; }
    public void setTemplateCode(String templateCode) { this.templateCode = templateCode; }
    public String getTemplateName() { return templateName; }
    public void setTemplateName(String templateName) { this.templateName = templateName; }
    public Integer getType() { return type; }
    public void setType(Integer type) { this.type = type; }
    public Integer getIsEnable() { return isEnable; }
    public void setIsEnable(Integer isEnable) { this.isEnable = isEnable; }
    public Integer getIsArchived() { return isArchived; }
    public void setIsArchived(Integer isArchived) { this.isArchived = isArchived; }
    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }
    public String getLayoutMeta() { return layoutMeta; }
    public void setLayoutMeta(String layoutMeta) { this.layoutMeta = layoutMeta; }
    public String getPrintMeta() { return printMeta; }
    public void setPrintMeta(String printMeta) { this.printMeta = printMeta; }
    public String getConfigMeta() { return configMeta; }
    public void setConfigMeta(String configMeta) { this.configMeta = configMeta; }
    public Long getCreatorId() { return creatorId; }
    public void setCreatorId(Long creatorId) { this.creatorId = creatorId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
