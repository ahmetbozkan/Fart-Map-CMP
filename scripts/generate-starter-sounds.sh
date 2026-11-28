#!/usr/bin/env bash
# Regenerates the bundled starter fart sounds (shared/src/commonMain/composeResources/files/sounds/*.wav).
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
node scripts/generate-starter-sounds.mjs
