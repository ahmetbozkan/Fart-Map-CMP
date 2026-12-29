# Other people

| | |
|---|---|
| ID | `other-profiles` |
| Kind | Journey |
| Size | M |
| Wave | 5 |
| Depends on | `my-profile`, `follow-graph` |
| Unlocks | `launch-readiness`, `add-friend` |
| Launch bar | Core loop, no dead ends |
| Status | Owner test |

## Goal
Someone else's profile (reached from detail and feed authors) with follow/unfollow, their visible farts and stats, followers/following lists, block and report from the profile. Extends the profile screen from my-profile.

Done when: The owner opens another user's profile on Android and iOS, follows them, sees them on the Friends map tab, and the other user gets the follow push.

## Journey
taps an author on detail or feed → their profile → follows → sees them on the Friends map tab → (they get a push) → opens followers/following → can block or report

## Screens
- Someone's profile (extends the my-profile screen)
- Followers / following list

## Chunks

Flow map: [`mockups/flow.html`](mockups/flow.html).

| # | Chunk | Kind | Size | Status |
|---|---|---|---|---|
| 1 | Framing | frame | S | Done (#109) |
| 2 | Backend: public stats copy (streak, best, last streak day, farts, country count) kept by functions; follow signal gated by rules (hides Follow for adult→teen and across a block); "farts by author" query + index + rules (PUBLIC, plus FOLLOWERS for approved followers); USER reports from the app; `deleteUserData`, DataContracts, emulator tests | backend | M | Done (#110) |
| 3 | Screen: someone's profile (identity, counts, public stats, Follow / Request / Requested / Following, their farts, ⋯ Report user / Block, blocked and not-available variants), author tap on the fart sheet, Android social push hand-off | screen | L | Done (#111) |
| 4 | Screen: Followers / Following lists (Remove, Unfollow, teen request inbox, "+N young fans", "Show who I follow" switch, their Following list) + Followers · Following counts on My profile | screen | M | Done (#112) |
| 5 | Journey close: end-to-end check, launch bar, `test-plan.md` | close | S | In review |

## Launch-bar check (close, 2026-12-18)
Device test plan: [`test-plan.md`](test-plan.md).
- **Done when** (open someone's profile, follow, see them on the Friends map tab, they get the follow push): met in code on Android. On iOS everything except the push, which waits on `push-ios` (gated by `owner-apple`).
- **Core loop, no dead ends:** met for this epic's part. Authors on the map sheet open a profile; pushes open a profile or my Followers; every page has Back and a loading, empty, error and offline state; no placeholder screens. Feed author taps arrive with `feed`.
- **Rules that apply:**
  - Following list private by default: met (`is_following_list_public` defaults off; the switch is on My Following).
  - Minors not in discovery: met (no search; adults get no Follow on a teen; teen fans stay an anonymous count; a teen's opened list is teen-only).
  - Block + report available: met (⋯ on every profile).

## Builds on
- `follow-graph`, my-profile screen, `blocks`, report flow

## Out of scope
- Verified badges (post-launch)

## Rules that apply
- Following list private by default
- Minors not in discovery
- Block + report available

## Decisions from the breakdown
- Follow + others' profiles in the MVP (decision 5)
- Profile screen built once in `my-profile`, extended here (gate 2, call 3)

(Decision numbers refer to `docs/breakdown/INTERVIEW.md`.)

## Open questions for the epic session
None; settled in Journey decisions 1–2 and 11–12 (2026-12-17).

## From follow-graph framing (2026-12-15)
- This epic also builds: your own Followers / Following lists (Remove follower, Unfollow) and the teen request inbox (Approve / Decline) on top of Followers.
- The Follow button follows the model in ADR-0034: instant for an 18+ target, "Request" for a teen viewing a teen, and no button when an adult views a teen. A declined request still shows "Requested" for 7 days.
- Push taps reach `DeepLinkInbox.social` (a `SocialLink`: `User(uid)` or `Followers`); this epic consumes it.
- Push taps land here: new follower / request accepted → that person's profile; teen request → Followers with requests; an anonymous new follower → Followers.
- Teen fans of an adult are anonymous (follow-graph decision 14): the adult's Followers query adds `from_minor == false`, and the gap between `follower_count` and the listed followers shows as "+N young fans" with no names or links. A teen sees their own followers normally.

## Journey decisions
Agreed with the owner on 2026-12-17. The follow-graph journey decisions (ADR-0034) stay as they are; these add to them.

1. **Public stats (answers ADR-0027's open point).** Others see streak + best, total farts and the country count; the country list stays owner-only. Functions keep a public copy; `user_stats` stays owner-only. Follower and following counts are already public.
2. **A 13–17 profile looks the same to adults:** name, avatar, counts and stats. Their farts list is empty (teen farts are FOLLOWERS-only) and there is no Follow button (ADR-0034). The app learns "no button" from a signal the rules control, which also covers a block. The empty-list line is not age-specific ("Nothing public here yet"). Accepted: the empty list plus the missing button hints at a teen to an adult who arrives by link.
3. **Their farts:** a paged list (20), newest first, of only what the viewer may read: PUBLIC, plus FOLLOWERS when the viewer is an approved follower. Fuzzed fields only, never a location; same row as "My farts" minus the owner-only badges. Needs a new query, index and rules tests.
4. **Opening one of their farts** goes to the Map tab with its sheet (`FartLink`, origin UserProfile). Back or closing the sheet returns to their profile. The stack is capped so map↔profile hops don't pile up.
5. **Ways in:** the author row on a fart's map sheet (Friends and Everyone), follow push taps (`SocialLink.User` → profile, `SocialLink.Followers` → my Followers; Android here, iOS taps with `push-ios`), and list rows. Feed author taps come with `feed`. **No search at launch**: no new discovery surface to make safe for minors; revisit with @handles. Amended by ADR-0036: people can also be reached by a friend code (`add-friend`); there is still no search.
6. **Navigation:** someone's profile and the lists are full-screen pages over the current tab (no bottom bar). Opening your own uid switches to the Profile tab. A deleted or missing user shows a "not available" card.
7. **Follow button:** Follow / Request / Requested / Following per ADR-0034. Unfollow and cancelling a request are instant and silent.
8. **Counts:** My profile gains Followers · Following counts that open my lists. On someone's profile, Following opens their list only when they opted in; Followers is never tappable (follow-graph decision 6).
9. **My Followers:** Remove follower (silent). An adult owner sees teen fans only as "+N young fans" (no names, no links; follow-graph decision 14). A teen owner sees pending requests on top with Approve / Decline.
10. **My Following:** Unfollow or cancel a request, plus the **"Show who I follow"** switch at the top (default off, ADR-0012). It lives only here at launch; `settings-safety` may link to it.
11. **Report and block on a profile:** a ⋯ menu with Report (a USER report, same reasons, MINOR_SAFETY first, then "also block") and Block. **USER reports go to the review queue only**: no auto-hide and no auto-reset; the owner acts by hand.
12. **Opening someone you blocked:** name, avatar, "You blocked them" and Unblock, nothing else. Unblocking restores nothing (ADR-0034). The blocked person can't be told: on their side your profile shows no farts and no Follow button.
13. **Analytics (no ids):** new `profile_viewed(source: map_sheet | push | list)` and `following_list_visibility_changed(on)`. Fired for the first time: `follow_created`, `follow_request_resolved`, `unfollowed`, `follower_removed`; `report_submitted` / `block_applied` gain target `user`. Added to `Observability.md` in the chunks that ship them.
14. **Kept vs rebuilt.** Kept: `FollowRepository`, `SafetyRepository` (gains `reportUser`), the report sheet and block dialog (generalized from a fart to a user), `StreakBlock`, `StatCards`, `HistoryRow`, `ProfileHeader` (gains a variant for other people). Rebuilt: the new screens.
15. **Out of scope:** search, share-profile links, verified badges, the supporter badge (`store`), feed author taps (`feed`), iOS push taps (`push-ios`).

### Backend decisions (chunk 2, agreed 2026-12-17)
16. **Public stats copy:** `public_stats/{uid}` with `current_streak`, `best_streak`, `last_streak_day`, `fart_count`, `country_count`, `updated_at`. It counts **every fart, PRIVATE included**, the same numbers as the owner's own profile (owner, 2026-12-17: a private log may show in the public numbers; "private" hides the pin, not the count). Readable by any signed-in user, never written by clients. A new `onUserStatsWritten` trigger copies the fields from `user_stats` (and deletes the copy with it); a dev-only backfill fills existing users.
17. **Follow signal:** `follow_gates/{uid}` with `mode` OPEN (18+ target) or REQUEST (13–17 target), written by a trigger when `users/{uid}/private/account` is created, plus a backfill. A read is allowed when the viewer isn't the target, there's no block either way, and the mode is OPEN or the viewer is 13–17. A denied or missing read means no Follow button and no farts list on the profile; it covers adult→teen and the blocked side without saying which, and fails closed.
18. **"Farts by author":** the `farts` list rule also lets an approved, unblocked follower list that author's visible FOLLOWERS farts (PUBLIC ones are already listable). One combined query (`visibility_mode in [PUBLIC, FOLLOWERS]`) is proven by the rules and served by the existing index author + hidden + removed + visibility + time desc, so no new index; emulator tests for each allowed and denied case.
19. **USER reports:** the app files `target_type: USER` (rules already accept it); `onReportCreated` already skips non-FART targets, so there's no automation (journey decision 11).
20. **Account deletion:** `deleteUserData` also deletes `public_stats` and `follow_gates`.
21. **This chunk ships the data layer, no UI:** a public-stats read, a follow-mode read, a paged author-farts query, `SafetyRepository.reportUser`, `is_following_list_public` read and set; fakes and tests. DataContracts and the `user_stats` rules comment are updated.
