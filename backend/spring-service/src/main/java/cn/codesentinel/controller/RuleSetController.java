package cn.codesentinel.controller;

import cn.codesentinel.rule.RuleApiGuard;
import cn.codesentinel.rule.RuleSetService;
import cn.codesentinel.rule.dto.RuleSetDetailResponse;
import cn.codesentinel.rule.dto.RuleSetItemsRequest;
import cn.codesentinel.rule.dto.RuleSetRequest;
import cn.codesentinel.rule.dto.RuleSetResponse;
import cn.codesentinel.review.ReviewPageResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Rule set management API (REV 3 §13.3). Saving membership is immediate
 * activation; there is deliberately no publish endpoint.
 */
@RestController
@RequestMapping("/api/rule-sets")
public class RuleSetController {

    public static final String INTERNAL_TOKEN_HEADER = "X-Internal-Token";

    private final RuleSetService ruleSetService;
    private final RuleApiGuard guard;

    public RuleSetController(RuleSetService ruleSetService,
                             RuleApiGuard guard) {
        this.ruleSetService = ruleSetService;
        this.guard = guard;
    }

    @PostMapping
    public ResponseEntity<RuleSetResponse> create(
            @RequestHeader(value = INTERNAL_TOKEN_HEADER, required = false)
            String token,
            @RequestBody RuleSetRequest request) {
        guard.check(token);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ruleSetService.create(request));
    }

    @GetMapping
    public ResponseEntity<ReviewPageResponse<RuleSetResponse>> list(
            @RequestHeader(value = INTERNAL_TOKEN_HEADER, required = false)
            String token,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        guard.check(token);
        return ResponseEntity.ok(ruleSetService.list(scope, status, page,
                size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<RuleSetDetailResponse> detail(
            @PathVariable Long id,
            @RequestHeader(value = INTERNAL_TOKEN_HEADER, required = false)
            String token) {
        guard.check(token);
        return ResponseEntity.ok(ruleSetService.getDetail(id));
    }

    @PutMapping("/{id}/items")
    public ResponseEntity<RuleSetDetailResponse> replaceItems(
            @PathVariable Long id,
            @RequestHeader(value = INTERNAL_TOKEN_HEADER, required = false)
            String token,
            @RequestBody RuleSetItemsRequest request) {
        guard.check(token);
        return ResponseEntity.ok(ruleSetService.replaceItems(id, request));
    }
}
