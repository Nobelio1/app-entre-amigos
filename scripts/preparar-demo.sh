#!/usr/bin/env bash
set -euo pipefail

RAIZ="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
ADB="$SDK/platform-tools/adb"
EMULADOR="$SDK/emulator/emulator"
AVD="${AVD:-Lite-A}"
PAQUETE="com.entreamigos.app"
LOG_EMULADOR="${TMPDIR:-/tmp}/entreamigos-emulador.log"

WEBCAM=false; SIN_VENTANA=false; INSTALAR=true
for arg in "$@"; do
  case "$arg" in
    --webcam) WEBCAM=true ;;
    --sin-ventana) SIN_VENTANA=true ;;
    --sin-instalar) INSTALAR=false ;;
    -h|--help) echo "Uso: ./scripts/preparar-demo.sh [--webcam] [--sin-ventana] [--sin-instalar]"; exit 0 ;;
    *) echo "Opción desconocida: $arg (usa --help)"; exit 1 ;;
  esac
done

ok()    { printf '  \033[32m✔\033[0m %s\n' "$1"; }
aviso() { printf '  \033[33m!\033[0m %s\n' "$1"; }
paso()  { printf '\n\033[1m%s\033[0m\n' "$1"; }
falla() { printf '  \033[31m✘\033[0m %s\n' "$1"; exit 1; }

cd "$RAIZ"
[ -x "$ADB" ] || falla "No encuentro adb en $ADB (define ANDROID_HOME)"
[ -x "$EMULADOR" ] || falla "No encuentro el emulador en $EMULADOR (define ANDROID_HOME)"

paso "1/6 Backend (Docker)"
[ -f .env ] || { cp .env.example .env; aviso "No había .env: se creó desde .env.example"; }
docker compose up -d --build >/dev/null 2>&1 || falla "docker compose up falló (¿Docker está encendido?)"
for _ in $(seq 1 60); do
  curl -sf http://localhost:"${API_PORT:-8080}"/health >/dev/null 2>&1 && break
  sleep 2
done
curl -sf http://localhost:"${API_PORT:-8080}"/health >/dev/null || falla "La API no responde en /health. Mira: docker compose logs api"
ok "API respondiendo en http://localhost:${API_PORT:-8080}"

paso "2/6 Asistente de IA"
PROVEEDOR=$(grep -E '^IA_PROVEEDOR=' .env 2>/dev/null | tail -1 | cut -d= -f2- | tr -d '"[:space:]' | tr '[:upper:]' '[:lower:]')
PROVEEDOR="${PROVEEDOR:-gemini}"
if [ "$PROVEEDOR" = "claude" ]; then
  VARIABLE="ANTHROPIC_API_KEY"; HOST_IA="api.anthropic.com"
else
  VARIABLE="GEMINI_API_KEY"; HOST_IA="generativelanguage.googleapis.com"
fi
if docker compose logs api 2>/dev/null | grep -q "Asistente de IA habilitado"; then
  ok "$(docker compose logs api 2>/dev/null | grep -o "Asistente de IA habilitado.*" | tail -1)"
  if curl -s -m 5 -o /dev/null "https://$HOST_IA"; then
    ok "Hay conexión a internet con $HOST_IA"
  else
    aviso "Sin conexión a $HOST_IA: los botones de IA mostrarán un error (el resto de la app funciona)"
  fi
  aviso "Para probar las llamadas reales antes de presentar: ./scripts/probar-ia.sh"
else
  aviso "$VARIABLE está vacío en .env (IA_PROVEEDOR=$PROVEEDOR): los botones de IA responderán \"no está configurado\"."
  aviso "Cuando tengas la clave: agrégala a .env y vuelve a ejecutar este script."
fi

paso "3/6 Emulador ($AVD)"
if "$ADB" devices | grep -q '^emulator-.*device$'; then
  ok "Ya hay un emulador encendido: se usa ese"
  $WEBCAM && aviso "--webcam solo aplica al arrancar: cierra el emulador y vuelve a ejecutar el script"
else
  OPCIONES=(-avd "$AVD" -no-snapshot -no-boot-anim -no-audio -gpu host)
  $SIN_VENTANA && OPCIONES+=(-no-window)
  $WEBCAM && OPCIONES+=(-camera-back webcam0)
  nohup "$EMULADOR" "${OPCIONES[@]}" >"$LOG_EMULADOR" 2>&1 &
  ok "Arrancando (registro en $LOG_EMULADOR)…"
fi
"$ADB" wait-for-device
for _ in $(seq 1 90); do
  [ "$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break
  sleep 2
done
[ "$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] || falla "El emulador no terminó de arrancar. Mira $LOG_EMULADOR"
ok "Emulador listo"

paso "4/6 App"
if $INSTALAR; then
  ./gradlew -q :app:installDebug 2>&1 | grep -v -E "SDK XML|^w:" || true
  "$ADB" shell pm path "$PAQUETE" >/dev/null || falla "La app no quedó instalada"
  ok "App instalada"
else
  ok "Se mantiene la app instalada"
fi

paso "5/6 Boletas de ejemplo en la galería"
[ -n "$(ls scripts/demo/boletas/*.jpg 2>/dev/null)" ] || python3 scripts/demo/generar_boletas.py >/dev/null
"$ADB" shell mkdir -p /sdcard/Pictures/Boletas
for img in scripts/demo/boletas/*.{jpg,jpeg,png,webp}; do
  [ -f "$img" ] && "$ADB" push "$img" /sdcard/Pictures/Boletas/ >/dev/null 2>&1
done
"$ADB" shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null 2>&1 || true
CANTIDAD=$("$ADB" shell content query --uri content://media/external/images/media --projection _display_name:relative_path 2>/dev/null | grep -c "Pictures/Boletas" || true)
ok "$CANTIDAD imagen(es) en Pictures/Boletas"

paso "6/6 Abriendo EntreAmigos"
"$ADB" shell monkey -p "$PAQUETE" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
ok "Listo"

cat <<'TXT'

Guion sugerido para la demo:
  • Inicia sesión con gino@entreamigos.test / EntreAmigos2026 → grupo "Proyecto Desarrollo Móvil".
  • "+" (Registrar gasto) → Asistente de IA → Escanear boleta → Elegir de la galería → Boletas.
  • "+" → Describir gasto → "Pagué 120 de la cena entre Moisés, Marycielo y yo".
  • Revisa lo que se completó y pulsa "Guardar gasto".
TXT
