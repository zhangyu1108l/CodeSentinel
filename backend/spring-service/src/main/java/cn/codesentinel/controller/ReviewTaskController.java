package cn.codesentinel.controller;

import cn.codesentinel.security.InternalTokenMatcher;
import cn.codesentinel.task.ReviewTaskService;
import cn.codesentinel.task.TaskFailureResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Internal task lifecycle callbacks used by the Python worker.
 *
 * <p>Authentication is fail-closed: {@code X-Internal-Token} must match
 * {@code review.result.internal-token}, the same service credential the
 * worker uses for result submission. A missing/blank/incorrect token
 * answers 401 before any task state is read or changed.
 */
@RestController
public class ReviewTaskController {

    public static final String INTERNAL_TOKEN_HEADER = "X-Internal-Token";

    private static final Logger log = LoggerFactory.getLogger(ReviewTaskController.class);

    private final ReviewTaskService reviewTaskService;
    private final String internalToken;

    public ReviewTaskController(
            ReviewTaskService reviewTaskService,
            @Value("${review.result.internal-token:}") String internalToken) {
        this.reviewTaskService = reviewTaskService;
        this.internalToken = internalToken;
    }

    @PostMapping("/api/tasks/{taskId}/running")
    public ResponseEntity<Void> markRunning(
            @PathVariable Long taskId,
            @RequestHeader(value = INTERNAL_TOKEN_HEADER, required = false)
            String token) {
        if (!isInternalRequest(taskId, "running", token)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        reviewTaskService.updateStatus(taskId, cn.codesentinel.task.TaskStatus.RUNNING);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/api/tasks/{taskId}/complete")
    public ResponseEntity<Void> markCompleted(
            @PathVariable Long taskId,
            @RequestHeader(value = INTERNAL_TOKEN_HEADER, required = false)
            String token) {
        if (!isInternalRequest(taskId, "complete", token)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        reviewTaskService.updateStatus(taskId, cn.codesentinel.task.TaskStatus.COMPLETED);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/api/tasks/{taskId}/failure")
    public ResponseEntity<TaskFailureResponse> reportFailure(
            @PathVariable Long taskId,
            @RequestHeader(value = INTERNAL_TOKEN_HEADER, required = false)
            String token,
            @RequestBody Map<String, String> body) {
        if (!isInternalRequest(taskId, "failure", token)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        String errorMessage = body.getOrDefault("errorMessage", "Unknown error");
        TaskFailureResponse response = reviewTaskService.reportFailure(taskId, errorMessage);
        return ResponseEntity.ok(response);
    }

    private boolean isInternalRequest(Long taskId, String action, String token) {
        if (!InternalTokenMatcher.matches(internalToken, token)) {
            log.warn("Rejected task {} callback '{}': invalid or missing internal token",
                    taskId, action);
            return false;
        }
        return true;
    }
}