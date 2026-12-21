#!/usr/bin/env bash
# Apply a company pack to a Capacitor Android app (launcher name + icons).
# Usage:
#   apply-company-android-identity.sh <customer|mobile> <phase>
# phase = config   (before cap add/sync: patch capacitor.config.ts)
#         android  (after cap sync: strings.xml + launcher icons)
set -euo pipefail

APP="${1:?app required (customer|mobile)}"
PHASE="${2:?phase required (config|android)}"
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
SLUG="${COMPANY_SLUG:-amenouveve-yaveh}"

eval "$(python3 "$ROOT/.github/scripts/load-company-pack.py" "$SLUG" --shell)"

if [ "$APP" = "customer" ]; then
  CONFIG="$ROOT/customer-space/capacitor.config.ts"
  ANDROID="$ROOT/customer-space/android"
  LABEL="$APK_LABEL_CUSTOMER"
  ICONS="$ROOT/$CUSTOMER_ICONS"
  ICON_SCRIPT="$ROOT/.github/scripts/apply-customer-space-android-icons.sh"
elif [ "$APP" = "mobile" ]; then
  CONFIG="$ROOT/mobile/capacitor.config.ts"
  ANDROID="$ROOT/mobile/android"
  LABEL="$APK_LABEL_MOBILE"
  ICONS="$ROOT/$MOBILE_ICONS"
  ICON_SCRIPT="$ROOT/.github/scripts/apply-mobile-android-icons.sh"
else
  echo "Unknown app: $APP" >&2
  exit 2
fi

if [ "$PHASE" = "config" ]; then
  python3 - "$CONFIG" "$LABEL" <<'PY'
import pathlib, sys
path, label = sys.argv[1], sys.argv[2]
text = pathlib.Path(path).read_text(encoding="utf-8")
import re
updated, count = re.subn(r"appName:\s*'[^']*'", f"appName: '{label}'", text, count=1)
if count != 1:
    raise SystemExit(f"appName not found in {path}")
pathlib.Path(path).write_text(updated, encoding="utf-8")
print(f"appName={label} in {path}")
PY
  exit 0
fi

if [ "$PHASE" != "android" ]; then
  echo "Unknown phase: $PHASE" >&2
  exit 2
fi

VALUES="$ANDROID/app/src/main/res/values"
mkdir -p "$VALUES"
python3 - "$VALUES/strings.xml" "$LABEL" <<'PY'
import pathlib, sys
path, label = sys.argv[1], sys.argv[2]
file = pathlib.Path(path)
if file.is_file():
    text = file.read_text(encoding="utf-8")
    if 'name="app_name"' in text:
        import re
        text = re.sub(
            r'(<string name="app_name">)(.*?)(</string>)',
            lambda m: m.group(1) + label + m.group(3),
            text,
            count=1,
        )
        file.write_text(text, encoding="utf-8")
        print(f"Updated app_name in {path}")
        raise SystemExit(0)
file.write_text(
    '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
    f'    <string name="app_name">{label}</string>\n'
    f'    <string name="title_activity_main">{label}</string>\n'
    "</resources>\n",
    encoding="utf-8",
)
print(f"Wrote app_name={label} to {path}")
PY

bash "$ICON_SCRIPT" "$ANDROID" "$ICONS"

python3 - "$ANDROID/app/src/main/res/values/ic_launcher_background.xml" "$ICON_BACKGROUND" <<'PY'
import pathlib, sys
path, color = sys.argv[1], sys.argv[2]
pathlib.Path(path).parent.mkdir(parents=True, exist_ok=True)
pathlib.Path(path).write_text(
    '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
    f'    <color name="ic_launcher_background">{color}</color>\n'
    "</resources>\n",
    encoding="utf-8",
)
print(f"icon background {color}")
PY
