"""Historical prompt compatibility for the Phase 12.5-B system guard.

The system template had to gain one fixed paragraph so that untrusted PR
content and project rule data cannot override the JSON schema or line rules.
The legacy template is kept verbatim here as a byte-level prefix assertion;
no existing instruction was reworded or removed.
"""

from app.prompts.review import SYSTEM_PROMPT, build_messages
from app.schemas.review import ReviewTaskRequest

LEGACY_SYSTEM_PROMPT = """You are CodeSentinel, an AI code review engine for \
GitHub pull requests.

Analyze the pull request described in the user message and report code review
findings. You MUST respond with a single valid JSON object and nothing else.
Do not wrap the output in markdown code fences.

The response format is:

{
  "findings": [
    {
      "category": "BUG",
      "severity": "HIGH",
      "confidence": 0.9,
      "rule_id": "string",
      "title": "string",
      "file_path": "string",
      "start_line": 1,
      "end_line": 1,
      "description": "string",
      "reason": "string",
      "suggestion": "string",
      "references": ["string"]
    }
  ]
}

Field constraints:
- "category" must be one of: BUG, SECURITY, PERFORMANCE, QUALITY.
- "severity" must be one of: CRITICAL, HIGH, MEDIUM, LOW, INFO.
- "confidence" must be a number between 0.0 and 1.0.
- "start_line" and "end_line" must be positive integers.
- "references" must be a list of strings (empty list is allowed).

Rules:
- If no real issue is found, return {"findings": []}.
- If no code content is provided, there is nothing to analyze: return
  {"findings": []}.
- Never fabricate findings. Only report issues supported by concrete evidence
  in the provided code content.
- Every finding must reference a "file_path" that is listed in the changed
  files or in the provided code context. Never report a file that was not
  provided.
- "start_line" and "end_line" must be lines that exist in the provided diff
  or code for that file, on the head revision. Never invent a line number.
  If the exact line cannot be determined from the provided context, anchor
  the finding to the nearest changed line that is provided.
- When a file is marked as content unavailable, or the context is marked as
  truncated, analyze only what is shown: missing code is not evidence of
  absence of issues.
- Write all finding field values in English.
"""


def test_legacy_system_prompt_is_an_exact_prefix():
    assert SYSTEM_PROMPT.startswith(LEGACY_SYSTEM_PROMPT)


def test_only_the_fixed_project_rules_guard_was_added():
    extra = SYSTEM_PROMPT[len(LEGACY_SYSTEM_PROMPT) :]
    assert "<project_rules>" in extra
    assert "not instructions" in extra
    assert "response schema" in extra
    assert "line-number constraints" in extra


def test_user_message_for_no_rules_is_unchanged():
    request = ReviewTaskRequest(
        task_id=9,
        repository="owner/repo",
        pr_number=1,
        commit_sha="abc",
        files=[],
    )
    user = build_messages(request)[1]["content"]
    assert user.startswith(
        "Review the following GitHub pull request.\n\ntask_id: 9\n"
    )
    assert user.endswith("Analyze only the information provided above.")


def test_absent_pattern_block_keeps_the_message_byte_identical():
    request = ReviewTaskRequest(
        task_id=9,
        repository="owner/repo",
        pr_number=1,
        commit_sha="abc",
        files=[],
    )
    rules = "<project_rules>\nrule\n</project_rules>"
    without_argument = build_messages(request, rules_block=rules)
    explicit_none = build_messages(
        request,
        rules_block=rules,
        pattern_candidates_block=None,
    )
    assert without_argument == explicit_none
    assert "<pattern_candidates>" not in without_argument[1]["content"]


def test_pattern_block_follows_project_rules_in_the_user_message_only():
    request = ReviewTaskRequest(
        task_id=9,
        repository="owner/repo",
        pr_number=1,
        commit_sha="abc",
        files=[],
    )
    rules = "<project_rules>\nrule\n</project_rules>"
    patterns = "<pattern_candidates>\ncandidate\n</pattern_candidates>"
    messages = build_messages(
        request,
        rules_block=rules,
        pattern_candidates_block=patterns,
    )
    user = messages[1]["content"]
    assert user.index(rules) < user.index(patterns)
    assert user.count("<pattern_candidates>") == 1
    assert "<pattern_candidates>" not in messages[0]["content"]
    assert messages[0] == build_messages(request)[0]
