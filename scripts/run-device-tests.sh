#!/usr/bin/env bash
set -euo pipefail

# Maven Central may throttle ephemeral GitHub runners. Retry only that
# infrastructure failure; actual test failures must remain failures.
for attempt in 1 2 3; do
  log="$(mktemp)"
  if bash ./gradlew :app:connectedDebugAndroidTest --stacktrace 2>&1 | tee "$log"; then
    rm -f "$log"
    exit 0
  fi
  if ! grep -Eq 'Received status code 429|HTTP 429|Too Many Requests' "$log"; then
    rm -f "$log"
    echo "Gradle failed without Maven throttling; not retrying." >&2
    exit 1
  fi
  rm -f "$log"
  if (( attempt == 3 )); then
    echo "Maven throttling persisted after three attempts." >&2
    exit 1
  fi
  echo "Maven throttling detected; retrying Gradle after backoff (attempt $attempt)." >&2
  sleep $((attempt * 20))
done
