---
name: project-breakdown
description: Break Fart Map down from today's 0.0.1 build to "launch ready" - vision, written launch bar, MVP scope, the global rules worth keeping from planning/, foundations (design system, art bible, shared backend) and user-journey epics in a dependency graph with waves. Use for the one-time breakdown session, or to revise its graph later. Interviews at the scope and architecture level only; feature details are settled per epic by the `epic` skill. Not for designing a single screen or feature.
disable-model-invocation: true
---

# Project Breakdown (Fart Map)

Turn the product vision into an **ordered dependency graph of epics**, from the codebase as it is today to a launch-ready app. This is level 1 of a two-level workflow:

| Level | Skill | Settles |
|---|---|---|
| 1, once | `project-breakdown` (this) | Vision, launch bar, MVP scope, global rules, foundations, epics, order |
| 2, per epic | `epic` | Journey flow, each screen's behavior and design, backend, build, test |

Stay at level 1. Which journeys and screens exist is a level-1 question; what a screen shows, how it behaves and what it looks like is not. Write those as open questions into the epic's file for its `epic` session.

## What an epic is

A node in the graph is an **epic**, of one of these kinds:

- **Journey:** one thing a user does end to end, with every screen it needs ("log a fart", "explore the map", "view and react to a fart", "my profile and progress", "buy and equip a cosmetic"). A screen used by two journeys is built in whichever comes first; the later one only extends it.
- **Foundation:** a building block several journeys depend on and that no single journey owns: the design system, the art bible, a shared backend system (e.g. progression counters), navigation shell, audio playback.
- **Assets:** a batch of art or sound the owner generates with AI tools from the art bible (avatars, cosmetics, sounds, illustrations). UI uses placeholders until the batch lands.
- **Owner:** console, store or account work only the owner can do, when other epics wait on it (store products, AdMob, App Store Connect). Taken from `planning/OwnerTodo.md`; only items that block an epic become nodes.

Every epic must pass these checks:

1. **One outcome** a user or the team can see, in one sentence.
2. **Testable:** a journey is done when the owner has run it on an Android and an iOS device; a foundation when the epics that need it can start; assets when the files are in the repo.
3. **Mergeable as it goes:** its chunks land as separate draft PRs, each leaving `main` working.

**Chunks** are the session-sized pieces inside an epic. The breakdown names them roughly in `epic.md` (journey: framing → backend → one chunk per screen → close), and the `epic` skill refines them. Each chunk passes the original four checks: one outcome, verifiable, mergeable, one codebase (`backend/`, `shared`, a platform shell).

Epic sizes, by number of chunks: **S** 1–2, **M** 3–5, **L** 6–8. An L epic states in its file why it can't be split; a journey bigger than L becomes two journeys.

## The interview rule

Ask a question only if its answer could **add or remove an epic, add or remove a screen from a journey, change a dependency edge, or move a feature in or out of the MVP.** Everything else goes into the right epic's "Open questions".

**How to ask:** `AskUserQuestion`, **one decision per call**. The owner wants to challenge each one. Recommended option first with "(Recommended)" in the label, a one-line consequence per option, `multiSelect` only for scope picks. If the owner answers with a challenge instead of an option, take it seriously, propose a middle ground if there is one, and ask again. Plain text only for truly open questions (the vision).

Never fill a gap with an assumption. Never ask what the repo, the conversation, `INTERVIEW.md` or the owner's saved decisions already answer. Look facts up yourself (an `Explore` or `spec-scout` agent for anything beyond a quick read), and never ask the owner a fact.

## Files

All output goes to `docs/breakdown/`, kept separate from `planning/` until the owner decides what to merge back:

```
docs/breakdown/
  INTERVIEW.md            decisions log, appended the moment a decision is made (lets a run resume)
  OVERVIEW.md             the map: vision, launch bar, scope, foundations, waves, epic index
  RULES.md                the global rules kept from planning/, each with its source
  graph.json              single source of truth for epics and edges
  graph.html              generated viewer (never edit by hand)
  epics/NN-<id>/epic.md   one folder per epic; the `epic` skill adds screens/, mockups/ and progress.md
```

Templates: `references/overview-template.md`, `references/epic-template.md`. Checklists: `references/interview-checklists.md`. Graph schema and script: `references/graph-format.md`.

## Workflow

Make a task list with the phases below.

### Phase 0: read the current state

1. If `docs/breakdown/` exists, read `INTERVIEW.md` and `graph.json`, and ask whether to **resume**, **revise** or **start over**. Never overwrite silently.
2. Have an `Explore` agent summarize the codebase in under a page: modules, existing features by screen, backend collections, rules and functions, auth, push, monetization plumbing, CI. Don't read `planning/` yet.
3. Record it in `INTERVIEW.md` under "Existing foundations". Settled for this project: **existing UI gets rebuilt fresh** on the new design system; backend, rules, functions, auth and architecture are kept and extended. Existing parts aren't nodes; epics list them under "Builds on".

### Phase 1: vision, launch bar, scope

1. **Vision.** Ask for it in plain text if it isn't in the conversation. The owner's old mockups are inspiration for a "full" app, not a spec.
2. **Launch bar.** Before any feature list, agree a short written checklist of what "launch ready" means (start from the candidates in `references/interview-checklists.md`). Every feature in scope must serve a bar item.
3. **MVP scope.** Propose the candidate features (from the vision, the mockups and the existing app) and ask, area by area, which are in. Excluded features go to "Post-launch" with one line on why. Progression (XP/levels, rank, streaks, challenges, achievements) is a deliberate decision here, not a default.
4. **Journey inventory.** Turn the in-scope features into journeys, each with its list of screens (names only) and sheets/dialogs that are big enough to matter. Every in-scope feature belongs to a journey or a foundation; every screen to exactly one building journey.
5. **Approval gate 1:** show launch bar, scope (in and post-launch) and the journey inventory in one short message; get an explicit yes.

### Phase 2: mine `planning/` for global rules

`planning/` is reference, not authority. Go through it with `spec-scout` (never load the big docs into the main session), looking only for **rules that hold across many epics**: privacy and location precision, age bands and under-18 limits, visibility defaults, moderation and safety tools, store-policy risks (4.3 "fart app" framing), monetization hard rules, what the server must enforce, voice and tone, analytics and PII limits.

For each rule: state it in one line with its source, then ask **keep / change / drop** (one call per rule, or a `multiSelect` "keep all of these as they are" for the uncontroversial ones). Write the kept rules to `RULES.md`. Feature-level details from `planning/` are not mined here; each `epic` session pulls what it needs for its own journey.

If a rule conflicts with the new scope (e.g. "progression ships only after retention"), raise the conflict explicitly; the scope decision from phase 1 wins unless the owner says otherwise.

### Phase 3: foundations and capabilities

Walk the foundation checklist in `references/interview-checklists.md`. Always present:

- **Design system** (wave 1): 2–3 visual directions as HTML mockups → owner picks → tokens, type, components and phone-frame mockup kit in Compose and HTML. Every UI chunk depends on it.
- **Art bible** (wave 1, after the design direction): style references, a prompt template per asset type, sizes and formats, naming. Every assets epic depends on it.
- **Shared backend systems** that more than one journey uses.

Then ask about new capabilities the scope implies and the stack doesn't have yet (audio recording/playback, leaderboards, comments, follow graph, sharing cards). The stack is fixed (KMP + Compose, Firebase, RevenueCat, AdMob); ask only where a capability adds or splits an epic.

Stop once every epic and edge can be drawn. Payloads, layouts, copy or library choices mean you went too deep: park them.

### Phase 4: draft the graph

Rules:
- **Edges are hard dependencies only:** B needs A's output to start. No transitive edges.
- **Design system before every journey.** Art bible before every assets epic.
- **A journey depends on** the design system, the foundations it uses, and any journey whose screens it extends. It does **not** depend on its assets epic: screens ship with placeholders and the assets swap in later.
- **Owner epics** appear only where something truly waits on them.
- **Coverage:** every launch-bar item is served by at least one epic; every screen in the inventory is built by exactly one journey.

Write `graph.json` and run `python3 <skill-dir>/scripts/build_graph.py docs/breakdown/graph.json --check`. Fix every error, review the warnings. Show a wave table (wave → epics with kind and size), the critical path and your judgment calls.

**Approval gate 2:** iterate until the owner approves. Log each change in `INTERVIEW.md`.

### Phase 5: write the files

1. Run the script without `--check`; it prints each epic's `NN-<id>` folder and writes `graph.html`.
2. Write `epics/NN-<id>/epic.md` per epic from `references/epic-template.md`. Short: it seeds the epic's `frame` session. Every parked detail goes into its "Open questions".
3. Write `OVERVIEW.md` and `RULES.md`.

### Phase 6: finish

Report: number of epics per kind, number of waves, what can start in wave 1, the critical path, owner and assets epics that gate others, and the paths to `OVERVIEW.md` and `graph.html`. Offer to open the graph. Then propose what in today's `planning/` and autopilot setup can be retired, as a list for the owner to decide; change nothing yourself.
