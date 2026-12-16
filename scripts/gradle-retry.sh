#!/usr/bin/env bash
# Bounded Gradle wrapper that retries ONLY transient Maven/network failures
# (such as Maven Central HTTP 429 Too Many Requests, 502/503/504, or socket resets).
# Real compile, resource, lint, or test failures exit immediately on attempt 1.
set -uo pipefail

LOG_FILE="${GRADLE_RETRY_LOG:-/tmp/gradle-build.log}"
MAX_ATTEMPTS="${GRADLE_RETRY_MAX:-3}"
DELAYS=(0 15 30 60)

mkdir -p "$(dirname "$LOG_FILE")"

attempt=1
while true; do
  if [ "$attempt" -gt 1 ]; then
    sleep_s="${DELAYS[$((attempt - 1))]:-30}"
    echo "[gradle-retry] Transient network/rate-limit failure detected; retrying attempt $attempt/$MAX_ATTEMPTS after ${sleep_s}s..." >&2
    sleep "$sleep_s"
  fi

  gradle "$@" 2>&1 | tee "$LOG_FILE"
  rc=${PIPESTATUS[0]}
  if [ "$rc" -eq 0 ]; then
    exit 0
  fi

  if [ "$attempt" -ge "$MAX_ATTEMPTS" ]; then
    exit "$rc"
  fi

  if grep -Eq 'status code 429|Too Many Requests|HTTP 429|status code 50[234]|Read timed out|Connection reset|Could not GET |Could not HEAD |Temporary failure in name resolution|ConnectException|SocketTimeoutException|org\.codehaus\.groovy:groovy:3\.0\.17' "$LOG_FILE"; then
    attempt=$((attempt + 1))
    continue
  fi

  exit "$rc"
done
