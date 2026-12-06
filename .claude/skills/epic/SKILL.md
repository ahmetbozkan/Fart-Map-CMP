---
name: epic
description: Take one epic from docs/breakdown/ from its current state to final - frame the journey (flow map, screens, backend needs, chunks), then per chunk brainstorm with the owner, mock up in HTML, build, verify and open a draft PR, then close the journey with an end-to-end pass and a device test plan. Use when the owner says "/epic <id>", "start epic X", "next screen", "continue the epic" or "close the epic". Level 2 of the workflow; project-breakdown is level 1.
disable-model-invocation: true
argument-hint: "<epic-id> [frame | next | <chunk #> | close]"
---

# Epic

One epic at a time, from today's code to its final, launch-quality version. The owner makes every product and design decision; you find the facts, propose options with a recommendation, and build.

Argument: an epic id from `docs/breakdown/graph.json`, then optionally a mode. With no mode: `frame` if the epic isn't framed yet, otherwise `next` (the first chunk in its table that isn't done).

## Orient (cheap, every session)

Read only these:
1. `docs/breakdown/epics/NN-<id>/progress.md` if it exists: resume exactly where it says.
2. That folder's `epic.md`.
3. For a chunk: its `screens/<screen>.md` and `mockups/<screen>.html` if they exist.
4. The `RULES.md` entries listed in `epic.md` under "Rules that apply".

Don't load `OVERVIEW.md`, `planning/` or other epics unless a question needs them. For anything in `planning/`, use `spec-scout` and keep only its excerpt. For "what does the code do today", use an `Explore` agent and keep only its summary.

Check that every epic in "Depends on" has status Done (or, for a foundation, that what this chunk needs from it exists). If not, say what's missing and stop.

## Progress note

`progress.md` in the epic folder is git-ignored. It lets a session survive context compaction and lets the next session resume. Rewrite it (don't append) after every step:

```markdown
Chunk: <#> <name> (<kind>) · Step: <brainstorm | mockup | build | verify | PR | owner test>
Done this session: …
Next: …
Decisions not yet written to the screen file: …
Branch / PR: …
```

## Mode `frame` (once per epic)

Goal: agree the journey before any screen gets designed, so cross-screen questions surface early.

1. Pull the facts: `spec-scout` for what `planning/` says about this journey's features; `Explore` for the existing code (screens, ViewModels, repositories, collections, functions this journey touches).
2. Brainstorm at the **journey** level only (`references/brainstorm.md`): entry points (tab, push, deep link, share link), the screens and sheets in order, what state passes between them, navigation and back behavior, the data each step reads and writes, the backend changes needed, analytics events, which existing ViewModel or domain logic stays and which gets rebuilt (the UI is always rebuilt fresh). No visual design yet.
3. Make a flow map: `mockups/flow.html`, one small diagram of screens as boxes and transitions as arrows, labeled with the state passed. Show it to the owner (`SendUserFile` with `display: "render"`).
4. Refine the chunk table in `epic.md`: one backend chunk (if the journey needs server changes) right after framing, one chunk per screen, then close. Mark each chunk S, M or L.
5. Write the journey decisions into `epic.md` (a "Journey decisions" section) and set Status to Framing → Building.
6. Ship the framing docs as their own small draft PR (branch `NN-<id>-frame`), so later sessions and worktrees see them once merged.

## Mode `next` / `<chunk #>`: one chunk

Per chunk kind:

### Screen chunk
1. **Brainstorm** that one screen with the owner (`references/brainstorm.md`): behavior, every state, edge cases, copy direction, monetization and safety touchpoints. Write the result to `screens/<screen>.md` (`references/screen-template.md`) only after the owner confirms the summary.
2. **Mockup** (`references/mockups.md`): one HTML file with the screen in all its states, built from the design system's HTML kit. Show it and iterate until the owner approves. Record "Mockup approved <date>" in the screen file.
3. **Size gate.** S/M: build now, in this session. L: stop here, update `progress.md`, and offer to run the build in a fresh session; when the owner agrees and nothing in the build needs their input, it can run in the background in its own worktree (at most one background build at a time).
4. **Build** (see "Building" below).

### Backend chunk
Brainstorm only the server questions (who can read and write what, what the server enforces, counters, triggers, limits), write them into `epic.md` "Journey decisions", then build with the `firestore-change` / `cloud-function` skills. It needs no input once decided, so it suits a background build (the `backend-engineer` agent, or a background session). `security-reviewer` is mandatory.

### Foundation or assets chunk
Same loop, different output:
- **Design system:** brainstorm the feel → 2–3 HTML directions side by side → owner picks and comments → tokens, type and components in Compose, plus the HTML mockup kit (`docs/breakdown/design/kit.css` and a component sheet) that every later mockup uses.
- **Art bible:** style references, one prompt template per asset type, sizes, formats, naming, and where files go in the repo. The owner generates with AI tools; check each tool's commercial license with them.
- **Assets batch:** a prompt sheet per item from the art bible → the owner generates → you review against the bible, convert, name, place and wire them in, replacing placeholders.

### Building
1. **Branch** `NN-<id>-<chunk-name>` from an up-to-date `main`.
2. **Task list** in plan mode: files, tests, both platforms. The plan-size rule: if the plan is longer than the code it describes, it has written the code instead. Name signatures and tests, not bodies.
3. **Implement** with the matching skills (`new-feature`, `platform-capability`, `firestore-change`, `cloud-function`, `monetization`, `analytics-event`). Match the approved mockup; where Compose can't match it exactly, say what differs.
4. **Verify:** `/verify` until green. Then the `code-reviewer` agent, plus `security-reviewer` when rules, auth, location, monetization or logging changed. Fix what matters.
5. **Ship:** commit specific paths, push, `gh pr create --draft`. The body has the summary, the epic and chunk, the mockup path, what's verified, and on Windows "iOS verified by CI". Never push to `main` or merge; the owner merges.
6. **Record:** chunk status in `epic.md`, then `progress.md`.

Implementation details that change nothing the owner sees (naming, internal structure, library calls inside the stack) are yours to decide. Anything the user would notice, any privacy, safety or monetization behavior, and anything that bends a `RULES.md` entry or an accepted ADR goes to the owner.

## Mode `close` (once per epic)

1. Wire the journey end to end: navigation, deep links and push entry points, transitions, consistent loading, empty and error states, back behavior.
2. Check the epic's launch-bar items from `epic.md` one by one, and say which are met.
3. Write `test-plan.md` in the epic folder: the journey steps the owner runs on an Android and an iOS device, with what to expect at each step, plus the edge cases from the screen files worth checking by hand.
4. Draft PR as above. Set Status to Owner test.
5. When the owner reports problems, fix them as follow-up chunks in the same epic. When the owner says it passes, set Status to Done in `epic.md` and in the `OVERVIEW.md` epic index.

## Reporting

End every session with one status line, then the details:
- **DONE:** chunk finished; PR link; what's verified and what isn't.
- **DONE_WITH_CONCERNS:** finished, but something deserves the owner's eye (name it).
- **NEEDS_CONTEXT:** stopped on a question only the owner can answer (ask it).
- **BLOCKED:** stopped on something outside the epic (a dependency, an owner task, a failing check after two different attempts).

Then name the next step: the next chunk, or `close`.

## Always

The non-negotiables and the "stop and ask" list in `CLAUDE.md` apply in full. Parity: a chunk with UI is done only when it works on Android and iOS.
