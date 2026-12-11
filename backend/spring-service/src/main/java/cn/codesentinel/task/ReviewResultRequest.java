package cn.codesentinel.task;

import cn.codesentinel.rule.dto.RuleExecutionPayload;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Transport payload of {@code POST /api/tasks/{taskId}/result}
 * (Phase 9.5.3B1, extended in Phase 12.2).
 *
 * <p>{@code rule_execution} is optional and additive: a payload without
 * it follows the frozen Phase 9/10 reception path exactly. Unknown extra
 * fields are ignored so additive contract changes do not break delivery.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ReviewResultRequest(
        @JsonProperty("commit_sha") String commitSha,
        @JsonProperty("status") String status,
        @JsonProperty("findings") List<ReviewResultFinding> findings,
        @JsonProperty("rule_execution") RuleExecutionPayload ruleExecution) {

    public ReviewResultRequest(String commitSha, String status,
                               List<ReviewResultFinding> findings) {
        this(commitSha, status, findings, null);
    }
}
