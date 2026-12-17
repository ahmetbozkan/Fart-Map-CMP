# Followers / Following lists

| | |
|---|---|
| Epic / chunk | `other-profiles` / 4 |
| Size | M |
| Mockup | `mockups/follow-lists.html` (Mockup approved 2026-12-17) |
| Status | In review |

## Purpose
The counts on My profile, a Following count on someone's profile, or a "wants to follow you" push → the lists, full screen over the current tab → open a person's profile, remove a follower, approve a request, unfollow, or show who I follow.

## Decisions
Agreed with the owner on 2026-12-17. Journey decisions 5, 6 and 8–13 in `epic.md` apply.

1. **My lists: one page, two tabs** "Followers | Following", opened on the count tapped; swipe or tap to switch. Full screen with no bottom bar; Back pops it.
2. **Rows:** avatar + name; a tap opens that person's profile (`profile_viewed(source = list)`). The viewer never appears in a list. Order: newest first where the data has a time, otherwise as served.
3. **My Followers:** each row has Remove → a small confirm sheet ("Remove X from your followers? They won't be told.") → [Remove] [Cancel]. Silent to them.
4. **Teen owner:** pending requests sit on top of Followers in their own section, each with Approve / Decline. Decline is silent and has no confirm (the requester keeps seeing "Requested"; the server clears it after 7 days).
5. **Adult owner:** teen fans are never listed. A last line "+N young fans" (N = follower count − listed followers, hidden when 0), no names, no links (follow-graph decision 14).
6. **My Following:** the "Show who I follow" switch on top (default off, ADR-0012) with a one-line explainer of who can then see it: anyone signed in for an adult's list, other teens only for a teen's (the rules). Each row has a Following or Requested button → the same Unfollow / Cancel request sheets as someone's profile.
7. **Their Following** (they opted in): one list titled "Following", rows tap-only (no buttons). Their Following count is tappable only when they opted in and the Follow signal isn't NONE; the rules would refuse the read for an adult on a teen or across a block, so the count stays plain there. Their Followers count is never tappable.
8. **My profile** gains "42 followers · 17 following" under the name, both tappable, opening the lists on that tab.
9. **States:** skeleton rows while loading; a funny empty line per list; list failed → funny line + Retry; offline → the cached list plus the quiet offline line, and an action says it needs a connection (follow writes are online-only).
10. **Push:** the "wants to follow you" / "new follower" push (`SocialLink.Followers`, Android here) opens my lists on Followers.
11. **Analytics (no ids):** `follower_removed`, `following_list_visibility_changed(on)`, `follow_request_resolved(result = approved | declined | cancelled)`, `unfollowed`, `profile_viewed(source = list)`.
12. **Accessibility and voice:** row buttons are at least 48 dp with the person's name in the screen-reader label; the switch reads its state; at least 3 voice lines per empty or error state.

## States
| State | What the user sees |
|---|---|
| Loading | Skeleton rows under the tabs |
| Empty – my Followers | Funny "no fans yet" line (teen owner: plus no requests) |
| Empty – my Following | Funny "you follow no one" line, switch still shown |
| Empty – their Following | Funny "they follow no one (that you can see)" line |
| Error | Funny line + Retry |
| Offline | Cached rows + quiet offline line; actions → "needs a connection" snackbar |
| Followers (adult owner) | Rows with Remove, then "+N young fans" |
| Followers (teen owner) | "Requests" section with Approve / Decline, then rows with Remove |
| Following (mine) | Switch + explainer, rows with Following / Requested |
| Their Following | Rows only |
| Confirm sheets | Remove / Unfollow / Cancel request |

## Data and backend
- Reads: `FollowRepository.observeFollowers(owner, band)`, `observeFollowing(uid)`, `observeRequests(owner, band)`, `observeCounts`; names and avatars from `ProfileRepository.observePublicProfile` per row; `followingListPublic` from the owner's public profile.
- Writes: `removeFollower`, `approveRequest`, `declineRequest`, `unfollow`, and setting `is_following_list_public`.
- The rules enforce: an adult's followers query excludes teens (`from_minor == false`); someone's Following list is readable only when they opted in, there's no block, and a teen's list only by teens. No backend changes in this chunk.

## Monetization and safety
- Nothing for sale here. No ads, no Store links.
- Teen fans stay anonymous to adults; teen lists are never shown to adults; Remove and Decline are silent.

## Analytics
- See decision 11. Added to `Observability.md` with the build.

## Existing code
- Kept: the `FollowRepository` reads and writes from `follow-graph`, the profile header, the confirm sheet from chunk 3, `DeepLinkInbox.social`.
- New: a follow-lists route, ViewModel and screen; the counts row on My profile; the Following-count tap on someone's profile; the `SocialLink.Followers` hand-off.

## Out of scope
- Search or filter inside a list, a Followers list for anyone else, Settings › Privacy link to the switch (`settings-safety`), iOS push taps (`push-ios`).

## Build notes
- New read `FollowRepository.observeSentRequests` (from = me, status PENDING) for the Requested rows; the rules already allowed it, now with an emulator test.
- The "Show who I follow" switch is a local write the server applies later (`setFollowingListPublic`), so it also works offline; the graph changes (Remove, Approve, Decline, Unfollow) need a connection.
- A list that sends no snapshot within 10 s (offline with nothing cached, or a refused read) shows the failed state with Retry.
- Rows read each person's public profile live; a list is capped at 500 by the repository.
