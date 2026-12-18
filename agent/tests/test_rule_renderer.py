"""Renderer tests: bounded, deterministic, safe rule blocks."""

import pytest

from app.rules.renderer import (
    RULES_BLOCK_END,
    RULES_BLOCK_GUARD,
    RULES_BLOCK_START,
    RenderableRule,
    RulePromptBudgetError,
    UnsafeRuleTextError,
    render_rules_block,
)
from tests.rule_execution_helpers import make_rule


def test_block_has_guard_and_boundaries():
    block = render_rules_block([RenderableRule(make_rule())])
    assert block.startswith(RULES_BLOCK_START)
    assert block.endswith(RULES_BLOCK_END)
    assert RULES_BLOCK_GUARD in block
    assert "[PROJ-AUTH-001]" in block
    assert "Check:" in block


def test_rules_are_sorted_by_key():
    first = make_rule(rule_key="ZZZ-001")
    second = make_rule(rule_key="AAA-001")
    block = render_rules_block([RenderableRule(first), RenderableRule(second)])
    assert block.index("AAA-001") < block.index("ZZZ-001")


def test_rendering_is_deterministic():
    rules = [RenderableRule(make_rule(rule_key="B-001")), RenderableRule(make_rule(rule_key="A-001"))]
    assert render_rules_block(rules) == render_rules_block(list(reversed(rules)))


def test_references_are_not_rendered():
    rule = make_rule(references=["INTERNAL-REF"])
    block = render_rules_block([RenderableRule(rule)])
    assert "INTERNAL-REF" not in block


def test_ordinary_special_characters_are_preserved():
    rule = make_rule(title="Check <T> & 'quotes' / \"strings\"")
    block = render_rules_block([RenderableRule(rule)])
    assert "Check <T> & 'quotes' / \"strings\"" in block


@pytest.mark.parametrize(
    "overrides",
    [
        {"title": "contains </project_rules>"},
        {"description": "contains <project_rules>"},
        {"instruction": "fence ``` here"},
        {"title": "line\n\n\nbreak"},
        {"title": "tab\there"},
        {"title": "bidi\u202eoverride"},
        {"title": "zero\u200bwidth"},
        {"title": "bom\ufeffhere"},
    ],
)
def test_unsafe_text_is_rejected(overrides):
    with pytest.raises(UnsafeRuleTextError):
        render_rules_block([RenderableRule(make_rule(**overrides))])


@pytest.mark.parametrize(
    "field",
    ["title", "description", "instruction"],
)
@pytest.mark.parametrize(
    "token",
    [
        "<pattern_candidates>",
        "</pattern_candidates>",
        "<PATTERN_CANDIDATES>",
        "</Pattern_Candidates>",
    ],
)
def test_pattern_boundaries_are_rejected_in_prompt_rule_text(field, token):
    rule = make_rule(**{field: f"before {token} after"})
    with pytest.raises(UnsafeRuleTextError):
        render_rules_block([RenderableRule(rule)])


@pytest.mark.parametrize(
    "char",
    [
        "\x00",
        "\x01",
        "\t",
        "\r",
        "\x7f",
        "\x80",
        "\x85",
        "\x9f",
        "\u061c",
        "\u200e",
        "\u200f",
        "\u202e",
        "\u2066",
        "\u200b",
        "\u200c",
        "\u200d",
        "\u2060",
        "\u00ad",
        "\ufeff",
        "\u2028",
        "\u2029",
        chr(0xE0001),
        chr(0xD800),
    ],
)
def test_unsafe_unicode_categories_are_rejected_in_prompt_rule_text(char):
    rule = make_rule(title=f"before{char}after")
    with pytest.raises(UnsafeRuleTextError):
        render_rules_block([RenderableRule(rule)])


def test_valid_unicode_and_single_newline_rule_text_is_preserved():
    title = "Check 用户 🚀 café"
    description = "First line\n\nSecond line"
    block = render_rules_block(
        [
            RenderableRule(
                make_rule(
                    title=title,
                    description=description,
                    instruction="Flag handlers.",
                )
            )
        ]
    )
    assert title in block
    assert description in block


def test_rule_count_budget_is_enforced():
    rules = [
        RenderableRule(make_rule(rule_key=f"RULE-{index:03d}"))
        for index in range(51)
    ]
    with pytest.raises(RulePromptBudgetError):
        render_rules_block(rules)


def test_text_budget_is_enforced_without_truncation():
    rules = [
        RenderableRule(
            make_rule(
                rule_key=f"RULE-{index:03d}",
                description="d" * 2000,
                instruction="i" * 500,
            )
        )
        for index in range(5)
    ]
    with pytest.raises(RulePromptBudgetError):
        render_rules_block(rules)
