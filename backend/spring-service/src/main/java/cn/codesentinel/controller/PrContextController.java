package cn.codesentinel.controller;

import cn.codesentinel.config.ReviewContextProperties;
import cn.codesentinel.config.ReviewRulesProperties;
import cn.codesentinel.prcontext.PrContextResponse;
import cn.codesentinel.prcontext.PrContextService;
import cn.codesentinel.security.InternalTokenMatcher;
import cn.codesentinel.task.TaskNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * PR context endpoint (Phase 6.7.2), hardened in Phase 12.2.
 *
 * <p>Authentication is fail-closed: {@code X-Internal-Token} must match
 * {@code review.context.internal-token}. A missing/blank/incorrect token
 * answers 401 without any task, source or rule content. The rule snapshot
 * is read from persistence, never re-resolved.
 */
@RestController
public class PrContextController {

    public static final String INTERNAL_TOKEN_HEADER = "X-Internal-Token";

    private static final Logger log =
            LoggerFactory.getLogger(PrContextController.class);

    private final PrContextService prContextService;
    private final String internalToken;

    public PrContextController(PrContextService prContextService,
                               @Value("${review.context.internal-token:}")
                               String internalToken) {
        this.prContextService = prContextService;
        this.internalToken = internalToken;
    }

    @GetMapping("/api/tasks/{taskId}/pr-context")
    public ResponseEntity<PrContextResponse> getPrContext(
            @PathVariable Long taskId,
            @RequestHeader(value = INTERNAL_TOKEN_HEADER, required = false)
            String token) {
        if (!InternalTokenMatcher.matches(internalToken, token)) {
            log.warn("Rejected PR context request for task {}: invalid or "
                    + "missing internal token", taskId);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(prContextService.buildContext(taskId));
    }

    @ExceptionHandler(TaskNotFoundException.class)
    public ResponseEntity<Void> handleTaskNotFound(TaskNotFoundException e) {
        log.warn("PR context requested for a missing task: {}", e.getMessage());
        return ResponseEntity.notFound().build();
    }
}
