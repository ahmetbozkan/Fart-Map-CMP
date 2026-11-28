#!/usr/bin/env bash
# Regenerates the bundled fart sounds, free and paid (shared/src/commonMain/composeResources/files/sounds/*.wav).
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
node scripts/generate-sounds.mjs
