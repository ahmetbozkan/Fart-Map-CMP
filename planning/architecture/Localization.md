# Localization

How strings are stored and made translatable on both platforms. The voice (what strings say) is in `planning/design/VoiceGuide.md`. Decided in ADR-0030 (strings) and design-system chunk 4 (2026-12-10): **readiness now, translations near launch**, in the order EN → ES → PT-BR → DE → FR → TR (`planning/product/Growth.md`).

## Where strings live

| Kind | Catalog | Notes |
|---|---|---|
| All app UI (both platforms) | `shared/src/commonMain/composeResources/values/strings.xml` | Compose Multiplatform resources; `stringResource`, `pluralStringResource`, `getString` |
| iOS OS-owned text (permission prompts) | `iosApp/iosApp/InfoPlist.xcstrings` | String catalog keyed by the Info.plist key; `Info.plist` keeps the English base value. The Xcode project uses synchronized folders, so the file is picked up without editing `project.pbxproj` |
| Android OS-owned text (notification channels) | `shared/src/androidMain/res/values/strings.xml` | Android resources (`R.string`) |
| App name | Android flavor `resValue`, iOS `INFOPLIST_KEY_CFBundleDisplayName` in the xcconfigs | A brand name: not translated |
| Push notification copy | `backend/functions/src/triggers/reactionPush.ts` | English only today; see Known gaps |
| Store listing | store-listing work | Not in the app |

## Rules for every string
`scripts/check-strings.sh` (run by `scripts/verify.sh`) enforces the first three.

1. **No literal UI text in code.** Composables read strings from resources. Exceptions: `@Preview` functions and the dev-only component gallery (`core/design/components/gallery`).
2. **Numbered placeholders:** `%1$s`, `%2$d`, so translators can reorder them. Never bare `%s` / `%d`.
3. **No gluing in code.** Never build a sentence with templates like `"$label, $state"` or by joining translated words: word order and punctuation differ by language. Put the whole pattern in one string (`component_with_state` = `%1$s, %2$s`) or a list string.
4. **Plurals for every count** (`<plurals>` + `pluralStringResource`), even when English looks fine with "%d items": many languages have more than two forms.
5. **Translator notes** (`<!-- translator: … -->`) above any string with a joke, slang or an ambiguous word; format in VoiceGuide §6.
6. **Caps through `displayCaps()`** (locale-aware), never written into the string.
7. **Room to grow:** layouts take text 30–40 % longer than English and 200 % font scale (DesignSpecification §13). Single-line labels ellipsize instead of clipping.

## Adding a language
1. Compose: add `composeResources/values-<code>/strings.xml` (e.g. `values-es`, `values-pt-rBR`, `values-tr`) with the translated strings; missing keys fall back to English.
2. iOS: add the language to `InfoPlist.xcstrings`, and to the project's `knownRegions` plus `CFBundleLocalizations` in `Info.plist`. iOS only reports languages the bundle declares, and Compose resources follow that list, so without this step the iOS app stays in English.
3. Android: add `res/values-<code>/strings.xml` in `shared/src/androidMain/res` for the channel strings. Consider `android:localeConfig` for the per-app language setting.
4. Store listings and screenshots for the language (store-listing work).
5. Check on a device in that language at 200 % font: no clipped text, plurals right, Turkish caps right.

## Known gaps (owned by later work)
- **Push copy** is chosen on the server in English. Before a second language ships, push either sends localization keys (`title_loc_key` / `body_loc_key` resolved from the native catalogs on each device) or the server picks the copy from the user's stored language. Owned by the notifications work.
- **Generated display names** (`core/domain/profile/Profile.kt`, adjective + noun) stay untranslated: they are identity, seen the same by everyone.
