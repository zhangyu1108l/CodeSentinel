package cn.codesentinel.controller;

import cn.codesentinel.rule.RuleExecutionService;
import cn.codesentinel.rule.RuleSnapshotService;
import cn.codesentinel.rule.dto.RuleExecutionResponse;
import cn.codesentinel.rule.dto.RuleSnapshotResponse;
import cn.codesentinel.security.InternalTokenMatcher;
import cn.codesentinel.task.ReviewTaskService;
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
 * Internal audit endpoints of the frozen snapshot and execution records
 * (REV 3 §13.6 #15/#16). They use the review history token and are not a
 * frontend rule page API.
 */
@RestController
public class RuleSnapshotQueryController {

    public static final String INTERNAL_TOKEN_HEADER = "X-Internal-Token";

    private static final Logger log =
            LoggerFactory.getLogger(RuleSnapshotQueryController.class);

    private final RuleSnapshotService snapshotService;
    private final RuleExecutionService executionService;
    private final ReviewTaskService reviewTaskService;
    private final String internalToken;

    public RuleSnapshotQueryController(RuleSnapshotService snapshotService,
                                       RuleExecutionService executionService,
                                       ReviewTaskService reviewTaskService,
                                       @Value("${review.history.internal-token:}")
                                       String internalToken) {
        this.snapshotService = snapshotService;
        this.executionService = executionService;
        this.reviewTaskService = reviewTaskService;
        this.internalToken = internalToken;
    }

    @GetMapping("/api/tasks/{taskId}/rules")
    public ResponseEntity<RuleSnapshotResponse> getSnapshot(
            @PathVariable Long taskId,
            @RequestHeader(value = INTERNAL_TOKEN_HEADER, required = false)
            String token) {
        if (!isAuthorized(token)) {
            return unauthorized();
        }
        reviewTaskService.getTaskById(taskId);
        RuleSnapshotResponse snapshot = snapshotService.getSnapshotResponse(
                taskId);
        return snapshot == null
                ? ResponseEntity.notFound().build()
                : ResponseEntity.ok(snapshot);
    }

    @GetMapping("/api/tasks/{taskId}/rule-execution")
    public ResponseEntity<RuleExecutionResponse> getExecution(
            @PathVariable Long taskId,
            @RequestHeader(value = INTERNAL_TOKEN_HEADER, required = false)
            String token) {
        if (!isAuthorized(token)) {
            return unauthorized();
        }
        reviewTaskService.getTaskById(taskId);
        return ResponseEntity.ok(executionService.getResponse(taskId));
    }

    @ExceptionHandler(TaskNotFoundException.class)
    public ResponseEntity<Void> handleNotFound(TaskNotFoundException error) {
        log.warn("Rule audit request for a missing task: {}",
                error.getMessage());
        return ResponseEntity.notFound().build();
    }

    private boolean isAuthorized(String providedToken) {
        boolean matched = InternalTokenMatcher.matches(internalToken,
                providedToken);
        if (!matched) {
            log.warn("Rejected rule audit request: invalid or missing token");
        }
        return matched;
    }

    private static <T> ResponseEntity<T> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
    }
}
