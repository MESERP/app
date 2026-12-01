package com.cloudtable.controller;

import com.cloudtable.dto.FormListItem;
import com.cloudtable.dto.FormSaveRequest;
import com.cloudtable.dto.FormView;
import com.cloudtable.service.FormService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/templates/{code}/forms")
public class FormController {

    private final FormService formService;

    public FormController(FormService formService) {
        this.formService = formService;
    }

    @GetMapping
    public List<FormListItem> list(@PathVariable String code) {
        return formService.list(code);
    }

    @GetMapping("/{formId}")
    public FormView get(@PathVariable String code, @PathVariable Long formId) {
        return formService.get(code, formId);
    }

    @PostMapping
    public FormView save(@PathVariable String code, @RequestBody FormSaveRequest request) {
        return formService.save(code, request);
    }

    @DeleteMapping("/{formId}")
    public void delete(@PathVariable String code, @PathVariable Long formId) {
        formService.delete(code, formId);
    }
}
