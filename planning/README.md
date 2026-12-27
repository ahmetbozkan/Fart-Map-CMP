# Planning map

> Read only what the task needs. Start at the root `CLAUDE.md` and `docs/breakdown/OVERVIEW.md`; this page says where everything else lives. The authority order is in `WorkingAgreement.md` §1.

| Need | File |
|---|---|
| What to do now / next: launch bar, scope, epic graph | `docs/breakdown/OVERVIEW.md`, `docs/breakdown/epics/` |
| Global rules kept for launch | `docs/breakdown/RULES.md` |
| Owner's console/account checklist with instructions | `OwnerTodo.md` |
| Owner's manual test plan per finished epic | `testing/` |
| How work flows, Definition of Done, escalation | `WorkingAgreement.md` |
| Settled and proposed decisions | `decisions/README.md` |
| **Product** | |
| What the product is, principles, non-goals, personas, loops | `product/Product.md` |
| Phases, gates, permanent non-goals (phase sections superseded by the launch scope) | `product/Scope.md` |
| Feature specs (one file per system) | `product/features/` |
| Monetization rules | `product/Monetization.md` |
| Growth, ASO, store risk, launch | `product/Growth.md` |
| Social rules (Phase 2+) / progression rules (Phase 3+) | `product/SocialSystems.md` / `product/ProgressionSystems.md` |
| Safety, privacy, moderation | `product/ContentSafety.md` |
| Metrics, North Star, analytics taxonomy input | `product/Metrics.md` |
| Terms | `product/Glossary.md` |
| **Architecture** | |
| Layers, modules, patterns, navigation, multiplatform, testing | `architecture/Architecture.md` |
| Firestore schema and rules matrix | `architecture/DataContracts.md` |
| Local data: offline cache, write pattern, DataStore keys (ADR-0022) | `architecture/LocalData.md` |
| Firebase, functions, environments | `architecture/Backend.md` |
| Secrets, config injection, privacy enforcement | `architecture/Security.md` |
| Errors, logging, analytics events | `architecture/Observability.md` |
| Stack, versions, upgrade policy, toolchain gotchas | `architecture/TechStack.md` |
| String catalogs, plurals, translator notes, adding a language | `architecture/Localization.md` |
| **Design** | |
| Tokens, components, navigation, motion, accessibility | `design/DesignSpecification.md` |
| Voice: humor limits (PG-13), clear-first strings, patterns, glossary | `design/VoiceGuide.md` |
| Art: mascot, prompt templates, asset sizes, formats, naming, licences | `design/ArtBible.md` |
| How the images are made: decision, tool comparison, risks, trial | `design/AssetApproach.md` |
| Screen specs (canonical per screen) | `design/screens/*.md` |
| Flows and Phase 1 handoff | `design/UXFlowCatalog.md`, `design/HANDOFF-UXF-01-04-MVP.md`, `design/ScreenSpecificationTemplate.md` |
| **History (not authority, don't read for tasks)** | `archive/` |
