package cn.codesentinel.controller;

import cn.codesentinel.rule.RuleApiGuard;
import cn.codesentinel.rule.RuleDefinitionService;
import cn.codesentinel.rule.RuleExecutionService;
import cn.codesentinel.rule.dto.RuleDefinitionDetailResponse;
import cn.codesentinel.rule.dto.RuleDefinitionRequest;
import cn.codesentinel.rule.dto.RuleDefinitionResponse;
import cn.codesentinel.rule.dto.RuleStatisticsResponse;
import cn.codesentinel.rule.dto.RuleStatusRequest;
import cn.codesentinel.review.ReviewPageResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Rule definition management API (REV 3 §13.2 / §13.6 #17).
 * All endpoints require the rule management internal token; the feature
 * gate answers 503 after successful authentication.
 */
@RestController
@RequestMapping("/api/rules")
public class RuleController {

    public static final String INTERNAL_TOKEN_HEADER = "X-Internal-Token";

    private final RuleDefinitionService definitionService;
    private final RuleExecutionService executionService;
    private final RuleApiGuard guard;

    public RuleController(RuleDefinitionService definitionService,
                          RuleExecutionService executionService,
                          RuleApiGuard guard) {
        this.definitionService = definitionService;
        this.executionService = executionService;
        this.guard = guard;
    }

    @PostMapping
    public ResponseEntity<RuleDefinitionResponse> create(
            @RequestHeader(value = INTERNAL_TOKEN_HEADER, required = false)
            String token,
            @RequestBody RuleDefinitionRequest request) {
        guard.check(token);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(definitionService.create(request));
    }

    @GetMapping
    public ResponseEntity<ReviewPageResponse<RuleDefinitionResponse>> list(
            @RequestHeader(value = INTERNAL_TOKEN_HEADER, required = false)
            String token,
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String language,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        guard.check(token);
        return ResponseEntity.ok(definitionService.list(query, category,
                language, status, page, size));
    }

    @GetMapping("/statistics")
    public ResponseEntity<List<RuleStatisticsResponse>> statistics(
            @RequestHeader(value = INTERNAL_TOKEN_HEADER, required = false)
            String token) {
        guard.check(token);
        return ResponseEntity.ok(executionService.statistics());
    }

    @GetMapping("/{ruleKey}")
    public ResponseEntity<RuleDefinitionDetailResponse> detail(
            @PathVariable String ruleKey,
            @RequestHeader(value = INTERNAL_TOKEN_HEADER, required = false)
            String token) {
        guard.check(token);
        return ResponseEntity.ok(definitionService.getDetail(ruleKey));
    }

    @GetMapping("/{ruleKey}/versions/{version}")
    public ResponseEntity<RuleDefinitionResponse> version(
            @PathVariable String ruleKey,
            @PathVariable int version,
            @RequestHeader(value = INTERNAL_TOKEN_HEADER, required = false)
            String token) {
        guard.check(token);
        return ResponseEntity.ok(definitionService.getVersion(ruleKey,
                version));
    }

    @PostMapping("/{ruleKey}/versions")
    public ResponseEntity<RuleDefinitionResponse> appendVersion(
            @PathVariable String ruleKey,
            @RequestHeader(value = INTERNAL_TOKEN_HEADER, required = false)
            String token,
            @RequestBody RuleDefinitionRequest request) {
        guard.check(token);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(definitionService.appendVersion(ruleKey, request));
    }

    @PostMapping("/{ruleKey}/status")
    public ResponseEntity<RuleDefinitionResponse> changeStatus(
            @PathVariable String ruleKey,
            @RequestHeader(value = INTERNAL_TOKEN_HEADER, required = false)
            String token,
            @RequestBody RuleStatusRequest request) {
        guard.check(token);
        return ResponseEntity.ok(definitionService.changeStatus(ruleKey,
                request == null ? null : request.status()));
    }
}
