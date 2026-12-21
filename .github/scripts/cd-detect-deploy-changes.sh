#!/usr/bin/env bash
# Detect whether deploy paths changed since the last successful CD job.
# Required env: GH_TOKEN REPO WORKFLOW_FILE JOB_NAME HEAD_SHA HEAD_BRANCH
# Args: pathspecs
# Stdout: true|false
set -euo pipefail

if [ -z "${GH_TOKEN:-}" ] || [ -z "${REPO:-}" ] || [ -z "${WORKFLOW_FILE:-}" ] \
  || [ -z "${HEAD_SHA:-}" ] || [ -z "${HEAD_BRANCH:-}" ]; then
  echo "Missing required env: GH_TOKEN REPO WORKFLOW_FILE HEAD_SHA HEAD_BRANCH" >&2
  exit 2
fi

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
chmod +x "$SCRIPT_DIR/detect-path-changes-since-last-success.sh"
JOB_NAME="${JOB_NAME:-}" \
  WORKFLOW_FILE="$WORKFLOW_FILE" \
  "$SCRIPT_DIR/detect-path-changes-since-last-success.sh" "$@"
