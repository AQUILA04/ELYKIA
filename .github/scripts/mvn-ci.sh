#!/usr/bin/env bash
# Lance Maven en CI avec le miroir Google de Maven Central, puis 3 tentatives
# si le téléchargement échoue (429, timeout, parent POM illisible).
# Un échec de test ou de compilation n'est pas relancé.
# Dès la 2e tentative, -U ignore le cache d'échec (.lastUpdated).
#
# Usage : mvn-ci.sh <arguments Maven>
set -uo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
SETTINGS="$ROOT/.github/maven/settings.xml"
max_attempts="${MVN_MAX_ATTEMPTS:-3}"
attempt=1
extra=()

if [ ! -f "$SETTINGS" ]; then
  echo "Fichier Maven CI introuvable : $SETTINGS" >&2
  exit 1
fi

is_transfer_failure() {
  local log_file="$1"
  grep -Eq \
    'status code: 429|Too Many Requests|status code: 503|Could not transfer artifact|Non-resolvable parent POM|Failed to read artifact descriptor|Plugin .* could not be resolved|Temporary failure in name resolution|Connection timed out|Read timed out' \
    "$log_file"
}

while true; do
  log_file="$(mktemp)"
  set +e
  mvn -gs "$SETTINGS" "$@" "${extra[@]}" 2>&1 | tee "$log_file"
  status="${PIPESTATUS[0]}"
  set -e
  if [ "$status" -eq 0 ]; then
    rm -f "$log_file"
    exit 0
  fi
  if [ "$attempt" -ge "$max_attempts" ] || ! is_transfer_failure "$log_file"; then
    rm -f "$log_file"
    exit "$status"
  fi
  sleep_seconds=$((30 * attempt))
  echo "Maven a échoué au téléchargement (tentative ${attempt}/${max_attempts}). Nouvelle tentative dans ${sleep_seconds}s avec -U…"
  rm -f "$log_file"
  attempt=$((attempt + 1))
  extra=(-U)
  sleep "$sleep_seconds"
done
