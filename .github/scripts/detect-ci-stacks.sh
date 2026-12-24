#!/usr/bin/env bash
# Map changed files to independent CI stacks.
#
# Usage:
#   detect-ci-stacks.sh pr <base_sha> <head_sha>
#   detect-ci-stacks.sh push
#
# Push mode requires GH_TOKEN, REPO, HEAD_SHA, HEAD_BRANCH (same as
# detect-path-changes-since-last-success.sh). Each stack is compared to the
# last successful run of its own CI workflow.
#
# Stdout: key=value lines (backend, frontend, mobile, customer_space, website,
# deploy_admin, deploy_customer_space, deploy_website).
set -euo pipefail

MODE="${1:-}"
if [ "$MODE" != "pr" ] && [ "$MODE" != "push" ]; then
  echo "Usage: $0 pr <base_sha> <head_sha> | push" >&2
  exit 2
fi

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
DETECT_SINCE="$SCRIPT_DIR/detect-path-changes-since-last-success.sh"

# Shared pipeline files: a change here must be able to retrigger every stack.
SHARED_PATHS=(
  '.github/workflows/ci-detect.yml'
  '.github/scripts/detect-ci-stacks.sh'
  '.github/scripts/detect-path-changes-since-last-success.sh'
)

# Regenerated from user-guide/docs. A guide-only change must not rebuild the API.
BACKEND_IGNORE_PATH='backend/src/main/resources/ai/user-guide-index.json'

BACKEND_PATHS=(
  'backend/**'
  '.github/workflows/ci-backend.yml'
  '.github/scripts/resolve-backend-test-filter.py'
  '.github/scripts/check-flyway-versions.py'
  '.github/scripts/mvn-ci.sh'
  '.github/maven/**'
  "${SHARED_PATHS[@]}"
)

FRONTEND_PATHS=(
  'frontend/**'
  'user-guide/**'
  'deploy/companies/**'
  '.github/workflows/ci-frontend.yml'
  '.github/scripts/check-frontend-lazy-loading.py'
  '.github/scripts/check-frontend-architecture.py'
  '.github/scripts/check-frontend-design-tokens.py'
  '.github/design-tokens-baseline.json'
  "${SHARED_PATHS[@]}"
)

MOBILE_PATHS=(
  'mobile/**'
  '.github/workflows/ci-mobile.yml'
  '.github/workflows/cd-mobile.yml'
  '.github/workflows/android-config/**'
  '.github/workflows/android-config-prod/**'
  '.github/actions/build-mobile-apk/**'
  '.github/actions/setup-gradle-resilient/**'
  '.github/scripts/validate-mobile-pipeline.sh'
  '.github/scripts/gradle-with-retry.sh'
  '.github/scripts/configure-android-firebase.sh'
  '.github/scripts/apply-mobile-android-icons.sh'
  '.github/scripts/apply-company-android-identity.sh'
  '.github/scripts/load-company-pack.py'
  'deploy/companies/**'
  "${SHARED_PATHS[@]}"
)

CUSTOMER_SPACE_PATHS=(
  'customer-space/**'
  '.github/workflows/ci-customer-space.yml'
  '.github/workflows/cd-customer-space-web.yml'
  '.github/workflows/cd-customer-space-apk.yml'
  '.github/actions/build-customer-space-apk/**'
  '.github/workflows/android-config-customer-space/**'
  '.github/scripts/publish-customer-space-apk.sh'
  '.github/scripts/validate-customer-space-pipeline.sh'
  '.github/scripts/install-customer-space-app-update-plugin.sh'
  '.github/scripts/apply-customer-space-android-icons.sh'
  '.github/scripts/verify-customer-space-api-url.sh'
  'deploy/deploy-customer-space.sh'
  'deploy/docker-compose.customer-space-*.yml'
  '.github/scripts/apply-company-android-identity.sh'
  '.github/scripts/load-company-pack.py'
  'deploy/companies/**'
  "${SHARED_PATHS[@]}"
)

WEBSITE_PATHS=(
  'website/**'
  '.github/workflows/ci-website.yml'
  '.github/workflows/cd-website.yml'
  'deploy/deploy-website.sh'
  'deploy/docker-compose.website-*.yml'
  'deploy/companies/**'
  "${SHARED_PATHS[@]}"
)

DEPLOY_ADMIN_PATHS=(
  'deploy/deploy.sh'
  'deploy/rollback.sh'
  'deploy/pre-deploy.sh'
  'deploy/update-deploy.sh'
  'deploy/docker-compose.test.yml'
  'deploy/docker-compose.prod.yml'
  'deploy/fix-backend-bind-mounts.sh'
)

DEPLOY_CUSTOMER_SPACE_PATHS=(
  'deploy/deploy-customer-space.sh'
  'deploy/docker-compose.customer-space-test.yml'
  'deploy/docker-compose.customer-space-prod.yml'
)

DEPLOY_WEBSITE_PATHS=(
  'deploy/deploy-website.sh'
  'deploy/docker-compose.website-test.yml'
  'deploy/docker-compose.website-prod.yml'
)

to_git_pathspec() {
  local p="$1"
  p="${p%/\*\*}"
  p="${p%\*\*}"
  printf '%s\n' "$p"
}

diff_matches() {
  local base="$1"
  local head="$2"
  shift 2
  local specs=()
  local p
  for p in "$@"; do
    specs+=("$(to_git_pathspec "$p")")
  done
  local changed
  changed=$(git diff --name-only "$base" "$head" -- "${specs[@]}" || true)
  if [ -n "${DIFF_IGNORE_PATH:-}" ] && [ -n "$changed" ]; then
    changed=$(printf '%s\n' "$changed" | grep -vxF "$DIFF_IGNORE_PATH" || true)
  fi
  if [ -n "$changed" ]; then
    echo "$changed" >&2
    echo "true"
  else
    echo "false"
  fi
}

emit() {
  local key="$1"
  local value="$2"
  echo "${key}=${value}"
}

if [ "$MODE" = "pr" ]; then
  BASE_SHA="${2:-}"
  HEAD_SHA="${3:-}"
  if [ -z "$BASE_SHA" ] || [ -z "$HEAD_SHA" ]; then
    echo "PR mode requires base_sha and head_sha" >&2
    exit 2
  fi
  echo "Detect mode=pr BASE=$BASE_SHA HEAD=$HEAD_SHA" >&2
  emit backend "$(DIFF_IGNORE_PATH="$BACKEND_IGNORE_PATH" diff_matches "$BASE_SHA" "$HEAD_SHA" "${BACKEND_PATHS[@]}")"
  emit frontend "$(diff_matches "$BASE_SHA" "$HEAD_SHA" "${FRONTEND_PATHS[@]}")"
  emit mobile "$(diff_matches "$BASE_SHA" "$HEAD_SHA" "${MOBILE_PATHS[@]}")"
  emit customer_space "$(diff_matches "$BASE_SHA" "$HEAD_SHA" "${CUSTOMER_SPACE_PATHS[@]}")"
  emit website "$(diff_matches "$BASE_SHA" "$HEAD_SHA" "${WEBSITE_PATHS[@]}")"
  emit deploy_admin "$(diff_matches "$BASE_SHA" "$HEAD_SHA" "${DEPLOY_ADMIN_PATHS[@]}")"
  emit deploy_customer_space "$(diff_matches "$BASE_SHA" "$HEAD_SHA" "${DEPLOY_CUSTOMER_SPACE_PATHS[@]}")"
  emit deploy_website "$(diff_matches "$BASE_SHA" "$HEAD_SHA" "${DEPLOY_WEBSITE_PATHS[@]}")"
  exit 0
fi

if [ -z "${GH_TOKEN:-}" ] || [ -z "${REPO:-}" ] || [ -z "${HEAD_SHA:-}" ] || [ -z "${HEAD_BRANCH:-}" ]; then
  echo "Push mode requires GH_TOKEN REPO HEAD_SHA HEAD_BRANCH" >&2
  exit 2
fi

chmod +x "$DETECT_SINCE"

detect_push_stack() {
  local workflow="$1"
  shift
  WORKFLOW_FILE="$workflow" JOB_NAME="ci-success" \
    "$DETECT_SINCE" "$@"
}

echo "Detect mode=push HEAD=$HEAD_SHA branch=$HEAD_BRANCH" >&2
emit backend "$(export DIFF_IGNORE_PATH="$BACKEND_IGNORE_PATH"; detect_push_stack ci-backend.yml "${BACKEND_PATHS[@]}")"
emit frontend "$(detect_push_stack ci-frontend.yml "${FRONTEND_PATHS[@]}")"
emit mobile "$(detect_push_stack ci-mobile.yml "${MOBILE_PATHS[@]}")"
emit customer_space "$(detect_push_stack ci-customer-space.yml "${CUSTOMER_SPACE_PATHS[@]}")"
emit website "$(detect_push_stack ci-website.yml "${WEBSITE_PATHS[@]}")"

# Infra windows use the matching CD workflow last success when available;
# fall back to first parent via the same helper with an empty job name by
# pointing at the CD workflow file.
detect_push_infra() {
  local workflow="$1"
  shift
  WORKFLOW_FILE="$workflow" JOB_NAME="" \
    "$DETECT_SINCE" "$@"
}

emit deploy_admin "$(detect_push_infra cd-backend.yml "${DEPLOY_ADMIN_PATHS[@]}")"
emit deploy_customer_space "$(detect_push_infra cd-customer-space-web.yml "${DEPLOY_CUSTOMER_SPACE_PATHS[@]}")"
emit deploy_website "$(detect_push_infra cd-website.yml "${DEPLOY_WEBSITE_PATHS[@]}")"
