# Evaluation cases (Phase 8.8 + Phase 12.6-D)

Curated, minimal review-quality cases shared by the Java and Python
review pipelines. They exist to measure review quality (Precision /
Recall / false positive share / rule match) before any production switch.

The Phase 8.8 base cases define no threshold. `custom-rules/` is a
separate Phase 12.6-D corpus with its own schema, deterministic fake
model output and explicit acceptance thresholds; it is never parsed by
the base (Phase 8.8) loader.

## Layout

```
test-cases/
  <language>/<category>/<case>.json     # Phase 8.8 base cases
  custom-rules/<language>/<case>.json   # Phase 12.6-D custom-rule corpus
```

- `language`: `java` or `python`
- `category` (base cases): `bug` / `security` / `performance` / `quality`
  directories (case field values are `BUG` / `SECURITY` / `PERFORMANCE` /
  `QUALITY`)

## Base case format (Phase 8.8)

```json
{
  "case_id": "python-bug-001",
  "language": "python",
  "category": "BUG",
  "source": {
    "file_path": "sample.py",
    "code": "<the full code sample>"
  },
  "expected_findings": [
    {
      "rule_id": "CS-PY-BUG-001",
      "category": "BUG",
      "severity": "HIGH",
      "file_path": "sample.py",
      "start_line": 2,
      "end_line": 2,
      "description": "why this is a real issue"
    }
  ],
  "notes": "optional"
}
```

Schema rules (enforced by `app/evaluation/models.py`):

- `case_id` unique across the tree, matching the file name.
- `source.file_path` and every expected `file_path` are repository
  relative and must be the same file.
- every expected finding must use the case category;
  `end_line >= start_line >= 1`;
  `expected_findings` is not empty.

## Matching and metrics

Metric computation lives in `app/evaluation/metrics.py`; no LLM is called
and no tool runs.

- A predicted finding matches one expected finding when **category is
  equal, file path is equal and the inclusive line ranges intersect**.
  Rule ids do not take part in the match.
- Matching is one-to-one and deterministic.
- `TP` matched predictions, `FP` unmatched predictions, `FN` unmatched
  expectations.
- `precision = TP / (TP + FP)` (None when nothing was predicted)
- `recall = TP / (TP + FN)` (None when nothing was expected)
- `false_positive_share = FP / (TP + FP)` (share of reported findings
  that are false positives; None when nothing was predicted)
- `rule_match_rate = rule matches / TP` (rule matches are counted
  separately; None when TP is 0)

## Base usage (development only, no online calls)

```python
from app.evaluation.loader import load_cases
from app.evaluation.metrics import evaluate_cases, PredictedFinding

cases = load_cases()
metrics = evaluate_cases(cases, predictions)  # predictions produced offline
```

## Custom-rule corpus (Phase 12.6-D)

Each `custom-rules` case freezes its own PROMPT rule fixtures, one source
file, the fixed finding list a fake model returns and the human
annotation (`expected_findings`). `negative: true` marks a safe lookalike
with an empty expected list. Running a case goes through the real
Phase 12.5 pipeline and the fixed fake LLM; nothing calls the network.

```bash
cd agent
python -m app.evaluation.run_custom_rules
```

Acceptance thresholds (`app/evaluation/custom_rules.py`):

- Precision >= 0.80
- Recall >= 0.70
- False Positive Rate <= 0.20 (negative cases with at least one FP /
  negative cases)
- Line Localization >= 0.80 (identity matches with intersecting lines /
  identity matches, where identity ignores lines)
- Rule Match >= 0.80 (TP with the expected rule id / TP)
- Duplicate Rate = 0 (duplicate reported findings / reported findings)

The terminal report is the only output; no Markdown report is written.
