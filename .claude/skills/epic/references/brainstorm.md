# Brainstorm

Used in `frame` (journey level) and in every chunk (one screen or one system). Goal: a shared understanding with nothing silently assumed. You find the facts; the owner decides.

## Before the first question

- Read what already exists: the epic and screen files, the `RULES.md` entries that apply, the approved mockups of earlier screens in this journey, and an excerpt from `planning/` (`spec-scout`) if the feature had a spec.
- **Play back** your understanding in a few lines: what this screen or system is for, where the user comes from, where they go next, what you think is already settled. Let the owner correct it before you ask anything.
- Anything already settled in the conversation, the epic file or `RULES.md` is settled. Don't ask it again.

## Think in a decision tree

Every decision opens follow-ups that only make sense once it's settled ("Can a reaction be undone?" → "Until when?" → "Does the author's count drop?"). Keep the tree current. A decision is **ready** when everything it depends on is settled; the ready ones are the **frontier**.

## Asking

- Ask from the frontier, **one decision per `AskUserQuestion` call**, most fundamental first. The owner wants to challenge each one.
- Each question carries the context needed to decide: what happens today, what each option causes.
- 2–4 genuinely different options, labels of 1–5 words, a one-line consequence each. Recommended option first with "(Recommended)". Leave the marker off only for pure taste.
- For a big choice (layout approach, interaction model), offer 2–3 approaches with trade-offs before details. Use `preview` when comparing concrete shapes helps.
- `multiSelect` only when the options aren't mutually exclusive.
- "Decide later" or "Post-launch" only where that's a realistic answer.
- If the owner answers with a challenge instead of an option, weigh it on the merits, propose a middle ground if one exists, and ask again.
- Never decide on the owner's behalf, and never ask in plain text what fits `AskUserQuestion`.

## Facts are your job

Never ask the owner what you can look up: how the code behaves, what a rule says, what data exists. Use `Explore` or `spec-scout` for anything beyond a quick read. A pending lookup only blocks the questions that depend on it.

## Coverage before you stop

An empty frontier only proves the branches you opened are closed. Before finishing, make sure each item is decided, not applicable, or explicitly post-launch:

- Purpose, entry points and where the user goes next.
- Main interaction and every action on the screen.
- States: loading, empty, error, offline, slow network, first-time vs returning user.
- Content: what data shows, its limits (length, counts), sorting, paging.
- Permissions and rules: signed out, age band (13–17 vs 18+), visibility, blocked users, the author vs others.
- Data lifecycle: create, edit, delete, undo.
- Side effects: notifications, counters, analytics events.
- Monetization touchpoints: locked cosmetics, rewarded unlocks, what stays free.
- Safety: report, block, abuse cases.
- Delight and voice: copy direction, animation, haptics, sound.
- Android vs iOS differences (system back, share sheet, permissions).
- Accessibility: text size, contrast, screen readers, touch targets.
- What is explicitly out of scope.

## Finish

1. Show a summary, one line per decision.
2. Ask: "Yes, record it (Recommended)" / "No, revise something". On "No", ask which, and go on.
3. Only after "Yes", write the screen file (or the "Journey decisions" in `epic.md`).
