#!/usr/bin/env bash
# Relance mvn quand Maven Central répond 429 « Too Many Requests » (ou qu'un
# artefact ne se télécharge pas). Une erreur de compilation ou de test n'est
# pas relancée.
#
# Usage : mvn-with-retry.sh <options et buts Maven>
set -uo pipefail

max_attempts="${MVN_MAX_ATTEMPTS:-4}"
attempt=1

is_transfer_failure() {
  grep -qE '429|Too Many Requests|Could not transfer artifact|Non-resolvable parent POM|Could not resolve dependencies' "$1"
}

while true; do
  log="$(mktemp)"
  set +e
  mvn "$@" 2>&1 | tee "$log"
  status="${PIPESTATUS[0]}"
  set -e
  if [ "$status" -eq 0 ]; then
    rm -f "$log"
    exit 0
  fi
  if ! is_transfer_failure "$log"; then
    rm -f "$log"
    exit "$status"
  fi
  rm -f "$log"
  if [ "$attempt" -ge "$max_attempts" ]; then
    echo "Maven a échoué après ${max_attempts} tentatives (téléchargement) : mvn $*" >&2
    exit "$status"
  fi
  sleep_seconds=$((20 * attempt))
  echo "Maven Central a refusé ou interrompu un téléchargement (tentative ${attempt}/${max_attempts}). Nouvelle tentative dans ${sleep_seconds}s…"
  attempt=$((attempt + 1))
  sleep "$sleep_seconds"
done
