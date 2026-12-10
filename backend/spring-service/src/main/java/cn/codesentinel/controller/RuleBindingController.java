package cn.codesentinel.controller;

import cn.codesentinel.rule.RuleApiGuard;
import cn.codesentinel.rule.RuleBindingService;
import cn.codesentinel.rule.dto.EffectiveRulesResponse;
import cn.codesentinel.rule.dto.RuleBindingRequest;
import cn.codesentinel.rule.dto.RuleBindingResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Repository binding and effective-rule preview API (REV 3 §13.4 /
 * §13.5). Preview never creates a repository row.
 */
@RestController
@RequestMapping("/api/repositories")
public class RuleBindingController {

    public static final String INTERNAL_TOKEN_HEADER = "X-Internal-Token";

    private final RuleBindingService bindingService;
    private final RuleApiGuard guard;

    public RuleBindingController(RuleBindingService bindingService,
                                 RuleApiGuard guard) {
        this.bindingService = bindingService;
        this.guard = guard;
    }

    @PutMapping("/{owner}/{repo}/rule-sets/{ruleSetId}")
    public ResponseEntity<RuleBindingResponse> bind(
            @PathVariable String owner,
            @PathVariable String repo,
            @PathVariable Long ruleSetId,
            @RequestHeader(value = INTERNAL_TOKEN_HEADER, required = false)
            String token,
            @RequestBody(required = false) RuleBindingRequest request) {
        guard.check(token);
        return ResponseEntity.ok(bindingService.upsert(owner, repo, ruleSetId,
                request));
    }

    @DeleteMapping("/{owner}/{repo}/rule-sets/{ruleSetId}")
    public ResponseEntity<Void> unbind(
            @PathVariable String owner,
            @PathVariable String repo,
            @PathVariable Long ruleSetId,
            @RequestHeader(value = INTERNAL_TOKEN_HEADER, required = false)
            String token) {
        guard.check(token);
        bindingService.unbind(owner, repo, ruleSetId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{owner}/{repo}/rule-sets")
    public ResponseEntity<List<RuleBindingResponse>> list(
            @PathVariable String owner,
            @PathVariable String repo,
            @RequestHeader(value = INTERNAL_TOKEN_HEADER, required = false)
            String token) {
        guard.check(token);
        return ResponseEntity.ok(bindingService.list(owner, repo));
    }

    @GetMapping("/{owner}/{repo}/effective-rules")
    public ResponseEntity<EffectiveRulesResponse> effectiveRules(
            @PathVariable String owner,
            @PathVariable String repo,
            @RequestHeader(value = INTERNAL_TOKEN_HEADER, required = false)
            String token) {
        guard.check(token);
        return ResponseEntity.ok(bindingService.effectiveRules(owner, repo));
    }
}
