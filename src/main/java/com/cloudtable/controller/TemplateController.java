package com.cloudtable.controller;

import com.cloudtable.dto.TemplateMeta;
import com.cloudtable.entity.Template;
import com.cloudtable.service.TemplateService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/templates")
public class TemplateController {

    private final TemplateService templateService;

    public TemplateController(TemplateService templateService) {
        this.templateService = templateService;
    }

    @GetMapping
    public List<Template> list() {
        return templateService.list();
    }

    @GetMapping("/{code}")
    public TemplateMeta meta(@PathVariable String code) {
        return templateService.getMeta(code);
    }
}
