#!/usr/bin/env bash
# Translation readiness (planning/architecture/Localization.md). Fails on:
#   1. literal UI text in presentation / core/design composables (previews and the dev gallery excepted);
#   2. unnumbered %s / %d / %f placeholders in any strings.xml (translators can't reorder them);
#   3. sentences glued in code with templates like "$label, $state" (use withState / localizedList / a string);
#   4. Android-style \' or \" escapes in Compose strings, which show up with their backslash.
set -uo pipefail
cd "$(dirname "$0")/.."

fail=0
ui_dirs=$(find shared/src/commonMain/kotlin -type d \( -name presentation -o -path '*/core/design' \) 2>/dev/null)

# Prints file:line:text for lines outside @Preview functions. A preview runs from its @Preview line to the next
# line that closes a top-level declaration ("}" in column 1).
outside_previews() {
  awk '
    /^@Preview/ { inPreview = 1; seenFun = 0 }
    # An expression-body preview has no closing brace: the next top-level fun ends it.
    inPreview && /^((private|internal|public) )?fun / { if (seenFun) inPreview = 0; else seenFun = 1 }
    { if (!inPreview) printf "%s:%d:%s\n", FILENAME, FNR, $0 }
    inPreview && /^}/ { inPreview = 0 }
  ' "$@"
}

kt_files=$(find $ui_dirs -name '*.kt' -not -path '*/gallery/*' 2>/dev/null)
if [ -n "$kt_files" ]; then
  # Template variables ($name, ${expr}) are values, not words: blank them before looking for literal words.
  literals=$(outside_previews $kt_files | grep -v '// strings-ok' | awk '
    { line = $0; gsub(/\$\{[^}]*\}|\$[A-Za-z_][A-Za-z0-9_]*/, "", line) }
    line ~ /Text\( *"[^"]*[A-Za-z][A-Za-z]/ || line ~ /(text|contentDescription|placeholder|label|title|body|message|stateDescription) = "[^"]*[A-Za-z][A-Za-z]/ { print }
  ')
  if [ -n "$literals" ]; then
    echo "check-strings: literal UI text; move it to composeResources/values/strings.xml:"
    echo "$literals"
    fail=1
  fi

  glued=$(outside_previews $kt_files | grep -E '"\$\{?[A-Za-z_][^"]*(,|;|:|·|-|\() *\$|joinToString\(" ?(,|;|·)' | grep -v '// strings-ok')
  if [ -n "$glued" ]; then
    echo "check-strings: text glued in code; use withState(), localizedList() or one string with numbered placeholders:"
    echo "$glued"
    fail=1
  fi
fi

placeholders=$(grep -nE '(^|[^%])%[sdf]' $(find shared -path '*/build' -prune -o -name strings.xml -print) /dev/null)
if [ -n "$placeholders" ]; then
  echo "check-strings: unnumbered placeholders; use %1\$s, %2\$d …:"
  echo "$placeholders"
  fail=1
fi

escaped=$(grep -nE "\\\\['\"]" $(find shared -path '*/build' -prune -o -path '*/composeResources/*' -name strings.xml -print) /dev/null)
if [ -n "$escaped" ]; then
  echo "check-strings: Compose resources show the backslash of \\' and \\\"; write the plain character:"
  echo "$escaped"
  fail=1
fi

if [ "$fail" -eq 0 ]; then echo "check-strings: ok"; fi
exit "$fail"
