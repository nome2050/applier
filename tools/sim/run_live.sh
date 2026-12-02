#!/usr/bin/env bash
# LIVE run: real job boards + real application forms (read-only; nothing is submitted). Needs internet.
set -euo pipefail
cd "$(dirname "$0")/../.."
export NODE_PATH="${NODE_PATH:-$(npm root -g)}"
PORT=${PORT:-8765}
node tools/sim/server.js >/tmp/applier-sim.log 2>&1 & SRV=$!
trap 'kill $SRV 2>/dev/null || true' EXIT
for _ in $(seq 1 30); do grep -q "sim ready" /tmp/applier-sim.log 2>/dev/null && break; sleep 0.5; done
LIVE=1 SIM_URL="http://127.0.0.1:$PORT" gradle :app:testDebugUnitTest --tests 'app.applier.sim.LiveCensusTest' --rerun >/dev/null
cat app/build/live-report.md
