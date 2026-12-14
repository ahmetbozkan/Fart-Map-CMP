# ADR-0032: Logging requires a location fix; fine location asked on log; pin moves within 500 m
- Status: Accepted (2026-12-14, owner)
- Date: 2026-12-14
- Supersedes / affects: replaces Proposed ADR-0026 (coarse only); amends `create.md` CREATE-03.1 (manual pin when GPS is denied)

## Context
- `create.md` lets a user with location denied place a pin anywhere by hand. Anyone can then log in another city or at someone's house; the map stops meaning "someone was here".
- Android asks only `ACCESS_COARSE_LOCATION` today (ADR-0026, Proposed). A coarse fix can be about 2 km off.
- The public map shows only a fuzzed geohash-6 point (ADR-0019); the exact point stays owner-only. That does not change here.
- Owner, `log-fart` framing 2026-12-14: "GPS is one of the main requirements of the app"; adjusting the pin is fine, but only close to where you are.

## Decision
1. **No fix, no log.** "Let It Rip" stays disabled until the device gives a location. There is no manual-pin fallback. The sheet asks in context ("Use my location"); blocked or services off shows "Open settings".
2. **Android adds `ACCESS_FINE_LOCATION`**, asked by the log sheet's "Use my location". Map centring keeps the coarse ask. No background location. iOS is unchanged (when-in-use; the user keeps the Precise toggle).
3. **The pin moves at most 500 m from the fix**, clamped in the picker on both platforms (camera target bounds on Google Maps, camera boundary on MapKit). A client check only: the server cannot know the true fix.
4. **An approximate fix is allowed** (Android 12+ approximate, iOS Precise off): the thumbnail says "Roughly here" with a link to turn on precise location; the 500 m limit still applies around the coarse fix.

## Alternatives
- **Keep the manual-pin fallback** (`create.md`): logging without permission works, but the map loses its honesty and gains an abuse path.
- **Keep coarse only, widen the limit to ~3 km for approximate fixes** (ADR-0026 + wide clamp): no new permission, but most Android points stay wrong and the limit means little.
- **Pin required on every Android log** (ADR-0026 option B): slow quick log.

## Consequences
- `log-fart` builds the gated sheet, the clamped picker and the fine ask (`LocationProvider` Android implementation and manifest).
- Docs to update on acceptance: `create.md` CREATE-03.1, `screens/LogFartScreen.md`, `Security.md` and the data map (fine location held, owner-only, unchanged storage); store privacy labels at release.
- ADR-0026 becomes Superseded by ADR-0032.
- Revisit if test users often cannot log indoors because no fix arrives in time.
