# ADR-0034: Open follow for adults, approval-only teen-to-teen follows

- Status: Accepted (2026-12-15, owner)
- Date: 2026-12-15
- Supersedes / affects: amends ADR-0009 (follow with approval); relies on ADR-0012, ADR-0029

## Context
ADR-0009 requires every follow to be approved by the target. The launch breakdown treats the follow graph as a growth loop (Friends map tab, followed Feed, new-follower push; INTERVIEW decisions 4, 5, 9), and a request step for every follow slows that loop. The same graph has to stay safe for the 13–17 band: ContentSafety asks for no adult-to-minor contact routes, and RULES.md keeps minors out of discovery. The owner settled this in the `follow-graph` framing on 2026-12-15.

## Decision
1. **The target is 18+:** a follow is instant. There's no request, and the target gets "X is now following you".
2. **The target is 13–17:** only another 13–17 user can follow them, and only by a request the target approves. An adult never sees a Follow button on a teen, and the server rejects an adult's request.
3. **Teens can follow adults instantly**, as in point 1.
4. **Requests:** a request stays pending until approved, declined or cancelled. A decline is silent: the requester still sees "Requested" for 7 days, then can ask again. The requester can cancel any time.
5. **Followers-only content** goes only to active follows (instant or approved). Unfollowing or removing a follower is silent and takes effect at once.
6. **Blocks are mutual in effect:** a block deletes follows in both directions and stops new ones either way. Unblocking restores nothing. This settles the parked "block both ways" question.
7. **No follow-rate limits at launch.** Follower pushes are batched per hour, at most one per follower per day.

## Alternatives
- **Approval for everyone (ADR-0009 as written):** safest, but every follow needs a request inbox round trip, which hurts the viral loop.
- **Open follow for everyone:** creates the adult-to-minor contact route ContentSafety forbids.
- **Opt-in private accounts:** both flows plus a setting, for a choice nobody has asked for at launch.
- **Anyone may request a teen, the teen approves:** the request itself still lets an adult reach a minor.

## Consequences
- The data contract changes. `follow_relationships` stays, with status `APPROVED` (instant follows are written as `APPROVED` directly; the name is kept so the existing rule helper and tests stay valid) or `PENDING`. A decline is stored as a target-only marker (`follow_declines`, DataContracts §3.5a; built as a separate doc so the requester can't read it), and a sweep clears it with the pending request after 7 days. REJECTED, REVOKED and BLOCKED become deletions. Update DataContracts §3.5 and §5.3, and the rules `approvedFollower` helper.
- Docs to update on acceptance: `SocialSystems.md` §4 and §8, `features/social.md` (SOCIAL-03 is in launch scope, model per this ADR), `ContentSafety.md` (the minors note), and ADR-0009 marked "Amended by 0034".
- Revisit when spam follows show up (add limits), or when the owner defines more minor-safe defaults.
