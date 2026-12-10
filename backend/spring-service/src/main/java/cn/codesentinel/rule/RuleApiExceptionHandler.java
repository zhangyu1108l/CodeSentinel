package cn.codesentinel.rule;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Safe error mapping of rule management failures (REV 3 §9.5 / §13.8).
 * The response never contains rule text, SQL or a stack trace.
 */
@RestControllerAdvice
public class RuleApiExceptionHandler {

    private static final Logger log =
            LoggerFactory.getLogger(RuleApiExceptionHandler.class);

    @ExceptionHandler(RuleApiException.class)
    public ResponseEntity<RuleError> handle(RuleApiException error) {
        if (error.status() == 401) {
            log.warn("Rejected rule API request: invalid or missing token");
        } else if (error.status() >= 500) {
            log.warn("Rule API unavailable: {}", error.code());
        } else {
            log.info("Rule API rejected request: {}", error.code());
        }
        return ResponseEntity.status(error.status())
                .body(new RuleError(error.code(), error.field(),
                        error.reason()));
    }
}
