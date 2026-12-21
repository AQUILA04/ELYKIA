#!/bin/sh
set -eu
API_BASE="${ELYKIA_API_BASE:-https://elykia.amenouveve-yaveh.com/api}"
CUSTOMER_SPACE_URL="${CUSTOMER_SPACE_URL:-https://clients.amenouveve-yaveh.com}"
CUSTOMER_SPACE_URL="${CUSTOMER_SPACE_URL%/}"
COMPANY_NAME="${COMPANY_NAME:-Aménouvévé-Yaveh}"
mkdir -p /usr/share/nginx/html/js
{
  printf "window.ELYKIA_API_BASE = '%s';\n" "$API_BASE"
  printf "window.ELYKIA_CUSTOMER_SPACE_URL = '%s';\n" "$CUSTOMER_SPACE_URL"
  printf "window.ELYKIA_COMPANY_NAME = '%s';\n" "$COMPANY_NAME"
} > /usr/share/nginx/html/js/config.js
if [ -f /usr/share/nginx/html/index.html ]; then
  sed -i "s/Aménouvévé-Yaveh/${COMPANY_NAME}/g" /usr/share/nginx/html/index.html
fi
exec nginx -g 'daemon off;'
