"""Terminal entry point for the Phase 12.6-D custom-rule evaluation."""

from __future__ import annotations

import sys

from app.evaluation.custom_rules import main

if __name__ == "__main__":  # pragma: no cover - CLI entry point
    sys.exit(main())
