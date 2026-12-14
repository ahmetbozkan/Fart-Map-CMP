# ADR-0033: No daily log cap; a server-enforced spam throttle of one log per ~60 s
- Status: Accepted (2026-12-14, owner)
- Date: 2026-12-14
- Supersedes / affects: settles the conflict between `Product.md` §3 (no daily log limits) and `Monetization.md` (implied "daily soft cap"); `ProgressionSystems.md` rate-limit proposal

## Context
- `Product.md` rejects daily log limits; `Scope.md` reads "no log cap"; `Monetization.md` says premium never includes "additional fart logs per day (the daily soft cap applies equally)"; `ProgressionSystems.md` proposes a 20/day XP soft cap pending sign-off. No ADR decides it.
- The code has no cap and no throttle: one script can carpet a city in markers. Reports and auto-hide act only afterwards.
- Logging stays free (RULES.md); no extra logs are ever sold.

## Decision
1. **No daily log cap**, for anyone.
2. **Spam throttle:** the server rejects a fart created within ~60 s of the same author's previous one. Enforced by Firestore rules (the mechanism is chosen in the `log-fart` backend chunk). The client also blocks a second log inside the window, with product-voice copy.
3. Never sold, never part of the subscription.

## Alternatives
- **No limit at all:** matches `Product.md` literally; spam is handled only after the fact.
- **Soft daily cap (e.g. 20/day, extra logs hidden):** contradicts "logging stays free" messaging and `Product.md`.

## Consequences
- `log-fart` chunk 2 builds the rule, emulator tests and the client message; a log queued offline that lands inside the window is rejected through the existing pending-write snackbar.
- Docs to update on acceptance: `Monetization.md` (drop "daily soft cap"), `Scope.md` open-conflict row, `ProgressionSystems.md` rate-limit row (XP cap stays its own question for `my-profile`), `DataContracts.md` rules section.
- Revisit if real users hit the throttle (`log_throttled` analytics).
