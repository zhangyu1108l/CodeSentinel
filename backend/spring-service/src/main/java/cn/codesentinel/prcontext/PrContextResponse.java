package cn.codesentinel.prcontext;

import cn.codesentinel.rule.RulePayload;

import java.util.List;

/**
 * PR context transport payload (Phase 6.7.2, extended in Phase 12.2).
 * {@code rulesEnabled} distinguishes "feature disabled" from "snapshot
 * missing"; {@code rules} is the frozen snapshot payload or null.
 */
public record PrContextResponse(
        long taskId,
        String owner,
        String repo,
        int prNumber,
        String commitSha,
        String title,
        String state,
        String baseRef,
        String headRef,
        List<PrContextFile> files,
        boolean rulesEnabled,
        RulePayload rules) {

    /**
     * Backwards-compatible constructor for callers that predate rules.
     */
    public PrContextResponse(long taskId, String owner, String repo,
                             int prNumber, String commitSha, String title,
                             String state, String baseRef, String headRef,
                             List<PrContextFile> files) {
        this(taskId, owner, repo, prNumber, commitSha, title, state, baseRef,
                headRef, files, false, null);
    }
}
