# ADR-0029: Visibility default at launch keeps adults PUBLIC
- Status: Accepted (2026-12-07, owner)
- Date: 2026-12-07
- Supersedes / affects: ADR-0023 decision 4 (default switches to FOLLOWERS for everyone once SOCIAL-03 ships); ADR-0010 default note; CLAUDE.md privacy defaults

## Context
- ADR-0023 sets the default visibility to PUBLIC for 18+ and FOLLOWERS for 13–17 in Phase 1, and FOLLOWERS for everyone once the follow graph (SOCIAL-03) ships.
- The launch scope now includes the follow graph (breakdown decisions 4–5). Read literally, a new adult's first fart would be followers-only, and with zero followers the Global map, Feed and share loop would start empty.
- The owner chose to keep adults PUBLIC at launch (breakdown decision 15, `docs/breakdown/INTERVIEW.md`).

## Decision (accepted)
1. Default at launch: **PUBLIC for `AGE_18_PLUS`, FOLLOWERS for `AGE_13_17`**, then the user's last-used choice wins.
2. The trigger "FOLLOWERS for everyone once the follow graph ships" is removed.
3. Unchanged: 13–17 can never post PUBLIC (enforced in rules); unknown values read as PRIVATE; public pins are fuzzed and precise coordinates stay owner-only; the selector says "your exact spot stays private".

## Alternatives
- **ADR-0023 as written (FOLLOWERS for everyone):** privacy-safest, but the map and share loop fill much more slowly at launch.
- **PRIVATE by default:** the map would be empty for everyone; rejected.

## Consequences
- No rules change: today's rules already allow this. `log-fart` keeps the current default logic; `follow-graph` doesn't flip it.
- Revisit if moderation load or privacy complaints from public posts grow after launch.
- **Applied (2026-12-07):** amendment notes in ADR-0023 and ADR-0010; CLAUDE.md.
