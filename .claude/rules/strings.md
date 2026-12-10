---
paths:
  - "shared/src/commonMain/composeResources/**"
  - "shared/src/androidMain/res/**"
  - "shared/src/**/presentation/**"
  - "shared/src/**/core/design/**"
  - "iosApp/**/*.xcstrings"
---

# String rules

Voice: `planning/design/VoiceGuide.md`. Mechanics: `planning/architecture/Localization.md`. `scripts/check-strings.sh` enforces 1–3.

1. No literal UI text in composables (previews and the dev gallery excepted). A line that must stay literal ends with `// strings-ok` and a reason.
2. Placeholders are numbered: `%1$s`, `%2$d`.
3. Never glue translated text in code (`"$a, $b"`, `joinToString(", ")`). Use `withState()` / `localizedList()` (`core/design/components/TextPatterns.kt`) or one string holding the whole pattern.
4. Every count is a `<plurals>` read with `pluralStringResource`.
5. A string with a joke, slang or an ambiguous word gets `<!-- translator: … -->` above it: the joke, the limits (PG-13, length), freedom to adapt.
6. Caps only through `displayCaps()`; store the string in normal case.
7. Voice: edgier PG-13 (mild crude words, teasing the situation; no swearing, innuendo, body/identity jokes, humor at another person). Safety, privacy, account, money and costly errors are clear first.
8. Use glossary terms (VoiceGuide §7) consistently. OS-owned text goes to the native catalogs (`InfoPlist.xcstrings`, `androidMain/res`).
