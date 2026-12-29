# ADR-0036: A friend code at launch instead of search

- Status: Accepted (2026-12-29, owner)
- Date: 2026-12-29
- Supersedes / affects: amends `other-profiles` journey decision 5 (no search, no direct way to find a person) and `log-fart` journey decision 9 (post-log order). ADR-0034 and ADR-0035 stay as they are.

## Context
At launch, two friends who both install the app can't find each other. The only way to follow someone is to tap their name on a fart on the map or feed. `other-profiles` decision 5 ruled out search to avoid a discovery surface that has to be made safe for minors, and ADR-0035 moved invite links to after launch because they need a domain. The owner approved adding a friend code to the launch scope on 2026-12-29.

## Decision
1. Every user, guests included, gets one resettable friend code such as `LOUD-TACO-7K4Q`. They share it as text; a friend types or pastes it in the app.
2. Entering a code shows the person first; Add then follows them one way under ADR-0034. The other person is offered "Follow back".
3. A code is looked up only by the server, one at a time and rate-limited. A wrong, reset or blocked code and an adult entering a teen's code all get the same answer.
4. The post-log order becomes notifications → Add a friend → guest link, still at most one per log.
5. There is still no search, no contacts access and no suggested people.

Details live in `docs/breakdown/epics/21-add-friend/epic.md`.

## Alternatives
- **Username search:** needs unique handles and opt-outs, and puts minors in a searchable list.
- **Invite link:** the smoothest for a friend, but needs the domain and store routing. It can carry the same code later.
- **Contacts matching:** a privacy cost and a permission prompt the code avoids.
- **Both people follow each other in one tap:** closes the loop faster, but a code posted in public would put strangers on its owner's Friends map. Rejected by the owner.
- **Nothing until after launch:** keeps the dates, and leaves the gap in the weeks when friends arrive together.

## Consequences
- New epic `add-friend` (M), which `launch-readiness` now waits for. Rough estimate: 2–3 days plus a device test.
- New server-only collection, callables and limits; `deleteUserData`, `DataContracts.md`, `Security.md` and `Observability.md` change with the chunks that build them.
- Updated on acceptance: `other-profiles` decision 5, `log-fart` decision 9 and `planning/product/features/social.md` (SOCIAL-05).
- Revisit when the domain exists (link), or when guessing or code spam shows up.
