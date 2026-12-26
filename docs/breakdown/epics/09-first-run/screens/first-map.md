# First map: log hint and stats question

| | |
|---|---|
| Epic / chunk | `first-run` / 5 |
| Size | S |
| Mockup | `mockups/first-map.html` (approved 2026-12-26) |
| Status | In review |

## Purpose
Show a new person the one thing that matters, the 💨 button, and ask for crash reports and usage stats only after they have looked around. The map itself doesn't change.

## Decisions
Agreed with the owner on 2026-12-26.

**The hint**
1. A bubble above 💨: "Farted? Put it on the map." It appears about a second after the map is ready, once per install, and only for people without any farts.
2. **Any tap closes it,** and that tap still does what it was meant for. Opening a fart or the log button ends it for good too. No ✕.
3. In the first session only the hint shows. "Pressure building?" (`07-explore-map/screens/app-shell.md`) starts with the next session.

**The stats question**
4. **A sheet from the bottom** with two equal buttons, "No thanks" and "Sure, share". It replaces the dialog on arrival. The wording stays.
5. **When:** about a second after a fart was closed, only on the Map tab with nothing else open.
6. **After the first log** the starter pack comes first, and the stats question waits until next time. When no starter pack is due (teens, already owned, switched off), the question may come once the celebration card is gone.
7. **Next time** is a fresh app start or a return after 30 minutes away. The question comes then even if no fart was ever opened.
8. **Swiping it away, tapping beside it or going back means "No thanks",** as before. The choice stays in Settings. An app closed while the question is up asks again.
9. Nothing is collected before a yes. No new analytics.

## States
| State | What the user sees |
|---|---|
| First arrival, no farts yet | The hint above 💨 |
| First arrival, account already has farts | Just the map |
| Hint closed | Just the map, for the rest of the session |
| A fart was opened and closed | The stats question |
| First log, starter pack due | Celebration card, then the starter pack; the stats question next time |
| First log, no starter pack | Celebration card, then the stats question |
| Next time, not answered yet | The stats question on the calm map |
| Large text | The hint wraps, the two buttons stack |

## One at a time
Hint, stats question, celebration card with its question, starter pack and "Pressure building?" never show together (journey decision 11). While the stats question is due, the idle bubble waits.

## Data
- Preferences, device-scoped: `map_visited`, `map_hint_shown`. `telemetry_consent` is unchanged.
- No backend change.

## Accessibility
- The hint is announced once and doesn't take the focus.
- The bobbing stops when the phone is set to reduce motion.
