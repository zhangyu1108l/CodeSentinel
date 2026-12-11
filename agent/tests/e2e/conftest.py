"""Shared E2E fixtures for the Phase 12.6-A review pipeline.

The E2E layer keeps every external boundary fake (Java PrContext HTTP,
DeepSeek HTTP) while the whole production review path stays real:
``ReviewService`` -> rule gate -> executor -> renderer -> prompt ->
attribution -> result builder.

The global ``tests/conftest.py`` autouse blocker still applies here, so
an accidental real HTTP call fails loudly instead of leaving loopback.
"""

from __future__ import annotations

import copy

import pytest

from app.schemas.pr_context import PrContext

JAVA_SOURCE = (
    "package demo;\n"
    "\n"
    "class A {\n"
    "    void read() {\n"
    "        request.getParameter(\"name\");\n"
    "    }\n"
    "}\n"
)

JAVA_PATCH = (
    "@@ -1,6 +1,7 @@\n"
    " package demo;\n"
    " \n"
    " class A {\n"
    "     void read() {\n"
    "+        request.getParameter(\"name\");\n"
    "     }\n"
    " }\n"
)


class FakePrContextClient:
    """Fake Java service: returns one frozen PrContext, never HTTP."""

    def __init__(self, pr_context: PrContext):
        self.pr_context = pr_context
        self.calls: list[int] = []

    async def fetch(self, task_id: int) -> PrContext:
        self.calls.append(task_id)
        return self.pr_context


class FakeLlmService:
    """Deterministic LLM stub with a fixed finding list."""

    def __init__(self, findings=None):
        self._findings = copy.deepcopy(list(findings or []))
        self.calls: list[list[dict]] = []

    async def generate_findings(self, messages):
        self.calls.append(messages)
        return copy.deepcopy(self._findings)


def make_pr_context(
    *,
    task_id: int = 1,
    repository: str = "owner/repo",
    rules=None,
    rules_enabled: bool = False,
    files=None,
) -> PrContext:
    """Build the Java PrContext transport shape (camelCase + snake content)."""
    owner, repo = repository.split("/", 1)
    if files is None:
        files = [make_pr_file()]
    return PrContext.model_validate(
        {
            "taskId": task_id,
            "owner": owner,
            "repo": repo,
            "prNumber": 42,
            "commitSha": "abc123",
            "title": "Add authorization check",
            "state": "open",
            "baseRef": "main",
            "headRef": "feature/auth",
            "files": files,
            "rulesEnabled": rules_enabled,
            "rules": rules,
        }
    )


def make_pr_file(
    *,
    path: str = "src/main/java/demo/A.java",
    status: str = "modified",
    content: str | None = JAVA_SOURCE,
    patch: str | None = JAVA_PATCH,
) -> dict:
    return {
        "path": path,
        "previousPath": None,
        "status": status,
        "additions": 1,
        "deletions": 0,
        "changes": 1,
        "patch": patch,
        "blobUrl": None,
        "content_available": content is not None,
        "content_truncated": False,
        "content_reason": None if content is not None else "fetch_failed:404",
        "content": content,
    }


@pytest.fixture
def fake_java():
    """Factory fixture: one fake Java PrContext client per test."""

    def _make(pr_context: PrContext) -> FakePrContextClient:
        return FakePrContextClient(pr_context)

    return _make


@pytest.fixture
def fake_llm():
    """Factory fixture: deterministic LLM returning the supplied findings."""

    def _make(findings=None) -> FakeLlmService:
        return FakeLlmService(findings)

    return _make
