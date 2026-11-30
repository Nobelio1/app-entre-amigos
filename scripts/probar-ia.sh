#!/usr/bin/env bash
set -euo pipefail

RAIZ="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
API="http://localhost:${API_PORT:-8080}"
IMAGEN="${1:-$RAIZ/scripts/demo/boletas/01-polleria.jpg}"
TEXTO="${2:-Pagué 120 de la cena entre Moisés, Marycielo y yo}"

command -v python3 >/dev/null || { echo "Se necesita python3"; exit 1; }
curl -sf "$API/health" >/dev/null || { echo "La API no responde en $API (docker compose up -d)"; exit 1; }
[ -f "$IMAGEN" ] || python3 "$RAIZ/scripts/demo/generar_boletas.py" >/dev/null

TOKEN=$(curl -sf -X POST "$API/auth/login" -H 'Content-Type: application/json' \
  -d '{"email":"gino@entreamigos.test","password":"EntreAmigos2026"}' |
  python3 -c 'import json,sys; print(json.load(sys.stdin)["token"])') ||
  { echo "No se pudo iniciar sesión con la cuenta semilla (¿DB_SEED=false?)"; exit 1; }

mostrar() { python3 -c 'import json,sys; d=sys.stdin.read(); print(json.dumps(json.loads(d), ensure_ascii=False, indent=2))' 2>/dev/null || cat; }

echo "▶ Boleta: $(basename "$IMAGEN")"
TIPO="image/jpeg"; case "$IMAGEN" in *.png) TIPO="image/png" ;; *.webp) TIPO="image/webp" ;; esac
CUERPO=$(mktemp); trap 'rm -f "$CUERPO"' EXIT
python3 - "$IMAGEN" "$TIPO" >"$CUERPO" <<'PY'
import base64, json, sys
print(json.dumps({"imagenBase64": base64.b64encode(open(sys.argv[1], "rb").read()).decode(), "tipoMime": sys.argv[2]}))
PY
curl -s -w '\n(HTTP %{http_code}, %{time_total}s)\n' -X POST "$API/ia/boleta" \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' --data-binary @"$CUERPO" |
  { read -r -d '' salida || true; echo "${salida%$'\n'(*}" | mostrar; echo "${salida##*$'\n'}"; }

echo
echo "▶ Texto: \"$TEXTO\""
python3 - "$TEXTO" >"$CUERPO" <<'PY'
import json, sys
miembros = [{"id": 1, "nombre": "Gino", "esUsuarioActual": True}, {"id": 2, "nombre": "Moisés"},
            {"id": 3, "nombre": "Marycielo"}, {"id": 4, "nombre": "Maciel"}]
print(json.dumps({"texto": sys.argv[1], "miembros": miembros}, ensure_ascii=False))
PY
curl -s -w '\n(HTTP %{http_code}, %{time_total}s)\n' -X POST "$API/ia/gasto-texto" \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' --data-binary @"$CUERPO" |
  { read -r -d '' salida || true; echo "${salida%$'\n'(*}" | mostrar; echo "${salida##*$'\n'}"; }
echo "(ids: 1 Gino, 2 Moisés, 3 Marycielo, 4 Maciel)"
