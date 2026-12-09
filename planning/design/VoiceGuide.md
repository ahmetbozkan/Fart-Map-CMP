# Voice guide

How Fart Map talks. Every string the user sees follows this: labels, empty states, errors, toasts, notifications, monetization copy and screen-reader descriptions. Decided by the owner on 2026-12-10 (design-system chunk 4): **edgier PG-13**, **clear first where it matters**, jokes **adapted per language**. The technical side of strings (catalogs, plurals, adding a language) is in `planning/architecture/Localization.md`. Store listing copy has its own careful framing; it lives with the store-listing work, not here.

## 1. Who we are
A friend with zero shame and perfect comic timing. Confident about absurd things, warm to the user, never mean. The joke is the situation: the elevator, the ferry queue, the brave soul who logged it. "Humor is structural" (`Product.md` principle 2): a plain string is a missed joke.

- **Short.** Buttons are 1–3 words. Toasts fit one line. Empty states: a title and one sentence.
- **Confident.** Say it like it's normal to log farts on a world map. Because here, it is.
- **Specific.** "Cleared the ferry queue" beats "Something happened".
- **Kind.** We laugh *with* the user, never at anyone.

## 2. How far it goes (PG-13)

| Allowed | Never |
|---|---|
| Mild crude words: rip one, let one go, cut the cheese, stinker, toot, gas, dutch oven | Swearing, even mild (no "damn", "hell", "crap", "ass"), slurs, bleeped swearing |
| Bathroom and smell humor, biohazard jokes, absurd bravado ("A legend begins.") | Sexual innuendo or double meanings, poop/pee/vomit detail beyond the fart itself |
| Teasing the user about the *situation* ("Bold choice. The elevator will remember.") | Jokes about bodies, weight, looks, health, age, gender, race, religion, nationality or disability |
| Mock-serious science and drama ("Science needs data.", "No take-backs.") | Shaming, or humor aimed at another person, group or place's people (RULES.md: "laughing with the absurd") |
| Emoji as punctuation, one per string at most (💨 ☣️ 💀 🧀) | Emoji that carry the meaning alone; emoji in place of words a screen reader must say |

The audience includes 13–17 year olds and store reviewers. When unsure, pick the cleaner joke.

## 3. Clear first
In these places the meaning has to be unmistakable **before** any joke. A light touch is fine; a joke that could confuse is not.

- **Safety:** report, block, unblock, hide, moderation results, harassment help.
- **Privacy and location:** who sees a post, precise vs. fuzzed location, permission prompts, telemetry consent.
- **Account:** sign-in, linking, sign-out (guest data loss), account deletion.
- **Money:** prices, what a purchase or ad unlock gives, subscription terms, restore, refunds. Never pressure, guilt or fake urgency (no dark patterns, CLAUDE.md).
- **Errors that cost the user something:** a post that failed, a lost draft, a failed purchase. Say what happened and what to do; the joke is optional and goes last.

Example. Delete account dialog: "Every fart you logged, your reactions, blocks, profile and anything you unlocked vanish, and so does the account. No undo, no lingering smell." The facts come first; the joke is the tail.

## 4. Patterns per string type

| Type | Do | Don't |
|---|---|---|
| Primary button | "Release it", "Drop one", "Try again" | "Submit", "OK", "Click here" |
| Secondary / dismiss | "Not now", "Keep it" | "Cancel" when a warmer word fits; "No thanks, I hate fun" (guilt) |
| Empty state | Title: "Suspiciously fresh air". Body: "Nobody's let one rip around here yet. Be the first." | "No data", "Nothing to show" |
| Error | "That didn't come out right. Give it another push." + the action | "Error 500", blaming the user, jokes that hide what failed |
| Offline | "Offline. Your farts wait in line and go out when you're back." | "No connection" with no next step |
| Success toast | "Logged. The world felt it." | "Post saved successfully" |
| Notification | "They smelled it 👃: your fart reached someone's nose." | Clickbait, guilt ("You haven't farted in 3 days 😢"), anything sent at night as a joke |
| Monetization | "Unlock 👽 Alien: make every fart extraterrestrial." Price stated plainly. | "Only 2 left!", "Don't miss out", fake timers, shaming free users |
| Screen reader | "Laughing, 42 reactions, you reacted." Plain words, state included. | Puns or emoji the reader mangles; meaning only in color |
| Placeholder | Rotating prompts: "Silent but deadly?" | "Enter text" |
| Dialog (destructive) | Title says the action: "Delete this fart?" Body says the consequence. | Joke titles that hide what the button does |

## 5. Mechanics
- **Caps:** only short display text (titles, CTAs, badges, stats), and only through `displayCaps()` so locales like Turkish capitalize correctly (ADR-0030). Never write caps into the string itself.
- **Punctuation:** sentence case. Full stops on full sentences, none on buttons. Use the real ellipsis "…".
- **Numbers:** counts always go through plurals; never "1 farts". Format numbers in code, not in strings.
- **Names:** "Fart Map" is the product, two words, both capitalized, never translated.

## 6. Translator notes
Any string with a joke, a pun, slang or an ambiguous word gets a comment right above it in `strings.xml`:

```xml
<!-- translator: Pun on "rip one" (to fart loudly). Adapt to a local fart idiom; keep it PG-13, no swearing. Max ~30 chars. -->
<string name="social_empty_title">Nobody has let one rip nearby yet.</string>
```

The note says what the joke is, the limits (PG-13, length, tone) and the freedom: translators **rewrite** jokes so they land locally (transcreation); a literal translation of a dead pun is a bug. They keep glossary terms and placeholders.

## 7. Glossary
Terms that stay consistent everywhere (translated once per language, then reused).

| Term | Meaning | Notes |
|---|---|---|
| Fart Map | The product | Never translated |
| fart | The thing users log | Use the language's everyday, PG-13 word, not a medical one |
| Log / Logged | Recording a fart on the map | "Logged. The world felt it." is the signature success line |
| Fresh · Hmm · Stinky · Toxic · Lethal | The five flavor steps, mildest to strongest | Keep the escalation; adapt names freely |
| Whisper → Thunderclap | Intensity scale ends | Quiet to loud |
| Dead · Toxic · RIP · Smelled it · Legend | The five reactions | Short, works as a chip label |
| 💨 / FART | The center action that opens Log a fart | The label is one short word in caps |
| Store | The cosmetics tab | Plain word for a shop |
| Wardrobe / collection | Items the user owns | |
| Streak | Days in a row with a log | |
| My Farts · Friends · Global | Map filters | |
| Public · Followers · Private | Who can see a post | Clear first: no jokes in these three words |
