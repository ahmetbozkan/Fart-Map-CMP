---
paths:
  - "planning/**"
  - "docs/breakdown/**"
---

# Planning docs rules

- `planning/README.md` is the map and `planning/WorkingAgreement.md` §1 is the authority order. Never edit or cite `planning/archive/`.
- The work state lives in `docs/breakdown/`: `OVERVIEW.md` (launch bar, scope, epic index with statuses), `graph.json` (epics and edges; regenerate `graph.html` with the build script, never edit it by hand), and one folder per epic.
- Editorial fixes are always allowed: stale wording, broken references, contradictions resolved toward the higher authority. Changing a **decision** is not. Write a Proposed ADR (`adr` skill) and list it under "Global open questions" in `docs/breakdown/OVERVIEW.md`.
- Each fact lives once. Link to the owning doc instead of restating rules. Product rules live in `planning/product/`, technical contracts in `planning/architecture/`, launch-wide rules in `docs/breakdown/RULES.md`.
- A feature spec lives in `planning/product/features/<system>.md`. Launch scope is owned by `docs/breakdown/OVERVIEW.md`; the phase sections of `planning/product/Scope.md` are superseded by it.
- After moving or renaming a doc, run `scripts/check-doc-links.sh`.
