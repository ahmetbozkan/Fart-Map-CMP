# Report sheet

| | |
|---|---|
| Epic / chunk | `fart-detail` / 4 |
| Size | S |
| Mockup | `mockups/report-sheet.html` (approved 2026-12-14) |
| Status | Done (#88) |

## Purpose
Flag a fart that hurts someone, fast and privately (MOD-01, `ContentSafety.md`: Block + Report are the floor). Opened from ⋯ → Report on someone else's fart or an official landmark. Clear first, joke last (VoiceGuide §3).

## Decisions
Agreed with the owner on 2026-12-14.

1. **Entry and exit:** ⋯ → Report on others' farts and official landmarks; never on your own. A modal sheet over the detail; dismissing it (swipe, back, Done) returns to the detail at the height it had.
2. **Reasons** (the server's 7 codes, unchanged), in this order, each a radio row:
   1. Puts a minor at risk: "Anything that could hurt a kid or teen"
   2. Harassment, threats or hate: "Aimed at a person or a group"
   3. Shares private info or location: "Someone's address, full name, number or face"
   4. Sexual content
   5. Illegal stuff
   6. Spam or scam: "Ads, sketchy links, bots"
   7. Something else
3. **Send** ("Send report") stays disabled until a reason is picked.
4. **Danger line:** only with "Puts a minor at risk", a plain line above Send: "If someone is in danger right now, contact local emergency services first." No joke, no link.
5. **Thank-you:** "Thanks. We'll take a sniff." + "Your report is private. The author won't know it was you." Buttons: **Done** and, on a person's fart, **Also block them**, which opens today's block confirm. Confirming blocks; cancelling closes it. No block offer on official landmarks.
6. **Repeat or offline:** the same thank-you. The server keeps one report per person per fart and refuses a repeat silently; an offline report is queued.
7. **No note box.** Reason code only (no backend change).
8. **Analytics unchanged:** `report_submitted` (target, reason) and `block_applied`. No ids.
9. **No purchase prompt** anywhere in this flow (Monetization.md §6).

## States
| State | What the user sees |
|---|---|
| Pick, nothing chosen | Title, body, 7 reasons, Send disabled |
| Reason picked | That row selected, Send enabled |
| Minor at risk picked | As above plus the danger line |
| Sent (person) | Thank-you, Done, Also block them |
| Sent (official landmark) | Thank-you, Done |
| Block confirm from the thank-you | Today's block dialog over the sheet |

## Accessibility
Rows are one radio each (label + hint read together, 48 dp+). The danger line is announced when it appears. Send states its disabled state.

## Copy
New or changed strings: the reason labels (minor first, "Shares private info or location", "Spam or scam"), three hints, the danger line, "Also block them". Title, body, Send and the thank-you stay.

## Build notes
- New design pieces: `ChoiceRow` and `Notice` (`core/design/components/Choices.kt`; kit `.c-choice`, `.c-notice`; gallery "Choice rows & notice").
- `FartSafetyState.canBlock` (false for official landmarks) and `FartSafetyAction.BlockAfterReport` drive "Also block them"; the confirm is the existing `BlockUserDialog`.
- Differs from the mockup: when the block confirm opens, the report sheet closes underneath it (the dialog sits over the detail, not over the thank-you). Never mind closes the whole flow, as the mockup notes.
