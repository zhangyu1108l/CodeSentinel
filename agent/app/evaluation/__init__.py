"""Evaluation foundation for review quality (Phase 8.8 + Phase 12.6-D).

Not part of the production pipeline. The Phase 8.8 modules define the
minimal base-case format, loader and metric computation. The Phase 12.6-D
``custom_rules`` module adds a separate, deterministic custom-rule corpus
with its own schema, threshold gate and terminal runner. No real LLM is
called here and no network access is performed.
"""
