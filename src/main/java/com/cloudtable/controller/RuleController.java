package com.cloudtable.controller;

import com.cloudtable.dto.RuleSaveRequest;
import com.cloudtable.entity.FormulaRule;
import com.cloudtable.service.RuleService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 业务公式规则维护（仅 ruleType=2）。
 */
@RestController
@RequestMapping("/api/templates/{code}/rules")
public class RuleController {

    private final RuleService ruleService;

    public RuleController(RuleService ruleService) {
        this.ruleService = ruleService;
    }

    @GetMapping
    public List<FormulaRule> list(@PathVariable String code) {
        return ruleService.list(code);
    }

    @PostMapping
    public FormulaRule create(@PathVariable String code, @RequestBody RuleSaveRequest request) {
        return ruleService.create(code, request);
    }

    @PutMapping("/{ruleId}")
    public FormulaRule update(@PathVariable String code, @PathVariable Long ruleId,
                              @RequestBody RuleSaveRequest request) {
        return ruleService.update(code, ruleId, request);
    }

    @DeleteMapping("/{ruleId}")
    public void delete(@PathVariable String code, @PathVariable Long ruleId) {
        ruleService.delete(code, ruleId);
    }
}
