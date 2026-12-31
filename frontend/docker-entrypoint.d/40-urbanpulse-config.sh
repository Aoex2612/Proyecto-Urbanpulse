#!/bin/sh
# Genera /usr/share/nginx/html/config.js al arrancar el contenedor con las URLs
# de API inyectadas por entorno, usando los valores locales por defecto si faltan.
set -eu

CONFIG_FILE="/usr/share/nginx/html/config.js"
API_URL="${VITE_API_URL:-http://localhost:8080}"
AUDIT_API_URL="${VITE_AUDIT_API_URL:-http://localhost:8082}"

# Escapa el valor para insertarlo como cadena JavaScript segura.
escape_js() {
    printf '%s' "$1" \
        | sed -e 's/\\/\\\\/g' -e 's/"/\\"/g' -e 's/</\\u003c/g' -e 's/>/\\u003e/g' \
        | tr -d '\r\n'
}

API_URL_ESCAPED=$(escape_js "$API_URL")
AUDIT_API_URL_ESCAPED=$(escape_js "$AUDIT_API_URL")

cat > "$CONFIG_FILE" <<EOF
window.__URBANPULSE_CONFIG__ = {
  "VITE_API_URL": "${API_URL_ESCAPED}",
  "VITE_AUDIT_API_URL": "${AUDIT_API_URL_ESCAPED}"
};
EOF
