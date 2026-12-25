# Someone's profile

| | |
|---|---|
| Epic / chunk | `other-profiles` / 3 |
| Size | L |
| Mockup | `mockups/someone-profile.html` (Mockup approved 2026-12-17) |
| Status | Built |

## Purpose
A fart's author row on the map sheet, or a follow push (Android) → someone's profile, full screen over the current tab → Follow, open one of their farts on the Map (Back returns here), open their Following list (chunk 4), or report or block them.

## Decisions
Agreed with the owner on 2026-12-17. Journey decisions 1–15 and backend decisions 16–21 in `epic.md` apply.

1. **Layout mirrors My profile:** top bar ← · ⋯ → identity (avatar, name) → Followers · Following counts → Follow button → streak card (🔥 N, best M) → two stat cards (Farts, Countries; not tappable) → "Their farts". No Collection card, no Edit.
2. **Follow button:** Follow (gate OPEN) / Request (gate REQUEST) / Requested / Following, from `followGate` + `observeFollowState`. A spinner while the server answers. A failure shows a funny snackbar with Retry. Offline: a tap says following needs a connection (writes are online-only).
3. **Unfollow / cancel:** tapping Following or Requested opens a small confirm sheet ("Unfollow X?" / "Cancel request?") → [Unfollow] [Cancel]. Silent to the other person.
4. **No button** (gate NONE: an adult viewing a teen, a block either way, a missing gate): the button slot stays empty and "Their farts" shows a neutral "Nothing public here yet" instead of the list (the list isn't queried).
5. **Counts:** Following is tappable only when `followingListPublic` is true (opens their list, chunk 4); Followers is never tappable.
6. **Streak card for others:** 🔥 N · best M (`PublicStats.displayStreak` with the viewer's local date). Zero or lapsed: a calm line, no loss framing. No "today's still open" or "log one to start" hints; those are owner-only.
7. **Their farts:** the My farts row (avatar · flavor + intensity · story snippet · time ago · reaction count) plus a small "Friends" tag on FOLLOWERS farts; no visibility tag otherwise, no hidden or posting badge, never a location. 20 a page (`AuthorFartsRepository.page`, `includeFollowers` when the viewer follows). A tap opens the fart on the Map (`FartLink`, origin UserProfile); Back or closing the sheet returns here (journey decision 4; stack capped).
8. **⋯ menu:** Report (the report sheet for a user: same reasons, MINOR_SAFETY first, then "also block") and Block (confirm dialog; afterwards the page turns into the blocked card).
9. **Blocked card** (the viewer blocked them): avatar, name, "You blocked them", Unblock. After Unblock the normal profile returns with Follow (nothing restored, ADR-0034). Since `settings-safety` chunk 5, Unblock asks first and ⋯ offers Report.
10. **Not available:** a deleted or missing user (no public profile doc) gets a funny "This farter has left the building" card with Back.
11. **"Get this look":** tapping their avatar opens a small sheet: avatar art + name, and how to get it. If the viewer owns it or it's free → "Wear it" (swaps the viewer's avatar, today's write path). If it's premium and not owned → "See in Store" (Store tab). No ad option, no countdown, no scarcity copy.
12. **Ways in built here:** the fart sheet's author row becomes tappable (not for official markers or the viewer's own fart) and opens this page; the Android follow-push hand-off (`DeepLinkInbox.social`, `SocialLink.User`) opens it over the Map. iOS push taps come with `push-ios`. Opening the viewer's own uid switches to the Profile tab.
13. **Loading and errors:** placeholder blocks for identity, counts and stats; profile failed → funny line + Retry; offline → cached data plus the quiet offline line; a farts page failed → inline Retry row; spinner row while the next page loads.
14. **Analytics (no ids):** `profile_viewed(source: map_sheet | push | list)`, `follow_created(path)`, `unfollowed`, `follow_request_resolved(result = cancelled)`, `report_submitted` / `block_applied(target_type = user)`, new `look_viewed` and `look_tapped(target: wear | store)`.
15. **Accessibility and voice:** the Follow button is at least 48 dp with its state in the screen-reader label; system Back behaves the same on both platforms; numbers use the type tokens; at least 3 voice lines per empty or error state.

## States
| State | What the user sees |
|---|---|
| Loading | Placeholder blocks for identity, counts, streak and stats; placeholder rows for farts |
| Normal, can follow | Identity, counts, Follow (or Request), streak, stats, their PUBLIC farts |
| Following | Following button (tap → confirm sheet); farts list includes FOLLOWERS farts with a "Friends" tag |
| Requested | Requested button (tap → "Cancel request?" sheet); PUBLIC farts only (teens post FOLLOWERS-only, so usually empty) |
| No button (gate NONE) | Identity, counts, stats; no button; "Nothing public here yet" instead of the list |
| No farts | Can follow but nothing visible: a funny empty line under "Their farts" |
| Lapsed / zero streak | 🔥 0 · best M with a calm line |
| Follow in flight | Spinner in the button; other actions stay usable |
| Follow failed / offline tap | Snackbar: funny line (+ Retry when online) |
| Blocked by me | Avatar, name, "You blocked them", Unblock |
| Not available | "This farter has left the building" + Back |
| Profile failed | Funny line + Retry |
| Offline | Cached data; quiet "You're offline. Showing what we've got." line |
| Farts page failed | Inline row: funny line + Retry |
| Get this look sheet | Avatar art + name; Wear it (owned or free) or See in Store (premium, not owned) |

## Data and backend
- Reads: `ProfileRepository.observePublicProfile(uid)` (name, avatar, `followingListPublic`; null → not available), `FollowRepository.observeCounts`, `followGate`, `observeFollowState`, `PublicStatsRepository.observePublicStats`, `AuthorFartsRepository.page`, `SafetyRepository.observeBlockedUids` (blocked card), `CosmeticRepository` (catalog + owned, for Get this look), the session (viewer uid and age band).
- Writes: `follow` / `unfollow` (online-only, awaited, bounded), `reportUser`, `blockUser`, `unblockUser` (fire-and-forget), `updateAvatar` (Wear it).
- The server enforces who can follow, what farts list, and every count (#110).

## Monetization and safety
- Get this look (decision 11) is the only money touchpoint: opt-in, no ads, no paywall, no scarcity.
- Report and Block in the ⋯ menu (RULES "report and block on every social surface"); USER reports go to the review queue only.
- Teens: an adult never gets a Follow button or farts on a teen's profile (rules + gate); the page never says why.

## Analytics
- See decision 14. Added to `Observability.md` with the build.

## Existing code
- Kept: `StreakBlock`, `StatCards`, `HistoryRow`, `ProfileHeader` (gains a variant without Edit, avatar tappable), the report sheet and block dialog (generalized from a fart to a user), the `FartLink` hand-off (new origin UserProfile), `DeepLinkInbox.social`.
- New: `UserProfileRoute(uid, source)`, `UserProfileViewModel`, `UserProfileScreen` + `UserProfileHost`, the Get this look sheet, the author-row tap on `FartSheetContent`, the social push hand-off and the back-to-profile hand-off (`UserProfileHandOff`) in `MainShell`.
- Build note: back from a fart to the profile pushes the profile fresh, so its scroll position and loaded pages start over.

## Out of scope
- Followers / Following lists (chunk 4), iOS push taps (`push-ios`), feed author taps (`feed`), search, share-profile links.
