# EntreAmigos — Gestión y control de gastos compartidos

App Android para dividir gastos en grupos (viajes, casas compartidas, salidas): registra
quién pagó, reparte en partes iguales y calcula quién le debe a quién con la menor cantidad
de transferencias posible. Funciona sin conexión y se sincroniza con un backend propio.

**Versión actual:** `1.0` · Fase 4 de 4 (100 %): producto terminado

<p>
  <img src="docs/capturas/02-inicio.png" width="200" alt="Inicio">
  <img src="docs/capturas/03-grupo-resumen.png" width="200" alt="Resumen del grupo">
  <img src="docs/capturas/04-grupo-saldos.png" width="200" alt="Saldos">
  <img src="docs/capturas/05-menu-grupo.png" width="200" alt="Menú del grupo">
</p>

Más capturas en [`docs/capturas/`](docs/capturas).

## Integrantes
- Rodrigo Gino Alejandro Castillo
- Jose Moises Alvines Villegas
- Marycielo Mengoa Oliveros
- Maciel Bresia Contreras Yauri

---

## Progreso del proyecto

| Fase | Semanas | Alcance | Avance | Estado |
|---|---|---|---|---|
| 1 | 1–4 | App local: grupos, gastos, división, saldos, liquidación, notificaciones locales, compartir | 25 % | Completada |
| 2 | 5–8 | Backend Ktor + PostgreSQL, sincronización offline-first, estados de carga/error/offline, UI fiel al mockup | 50 % | Completada |
| 3 | 9–12 | Autenticación, grupos compartidos entre dispositivos, edición/borrado, idempotencia | 75 % | Completada |
| **4** | **13–16** | **Gestión completa de grupos, perfil, configuración, sincronización en segundo plano, pruebas de UI e integración** | **100 %** | **Completada** |

### Funcionalidades

| Funcionalidad | Fase | Estado |
|---|---|---|
| Crear grupos con integrantes e ícono | 1 | ✔ |
| Registrar gastos y dividirlos en partes iguales (sin perder céntimos) | 1 → 2 | ✔ (corregido en Fase 2) |
| Saldos netos y deudas simplificadas | 1 | ✔ |
| Marcar deudas como pagadas | 1 | ✔ |
| Estadísticas por categoría | 1 | ✔ |
| Notificación local al registrar un gasto | 1 | ✔ |
| Compartir resumen del grupo (Intent) | 1 | ✔ |
| API REST con PostgreSQL en Docker | 2 | ✔ |
| Sincronización offline-first (write-through + pull con upsert) | 2 | ✔ |
| Indicador de modo offline, banner de error y reintento | 2 | ✔ |
| Pull-to-refresh | 2 | ✔ |
| Menú lateral, campana con gastos no vistos, saludo con nombre | 2 | ✔ |
| Iconografía vectorial (sin emojis) | 2 | ✔ |
| Inicio de sesión y registro (JWT) | 3 | ✔ |
| Inicio de sesión con Google (Firebase Authentication) | 3 | ✔ (requiere configurar Firebase) |
| Usuarios semilla del equipo + grupo demo (`seed.sql`) | 3 | ✔ |
| Grupos compartidos entre dispositivos (código de invitación) | 3 | ✔ |
| Editar / eliminar gastos (también offline) | 3 | ✔ |
| Idempotencia en los POST (`Idempotency-Key`) | 3 | ✔ |
| Cerrar sesión (borra los datos locales de la cuenta) | 3 | ✔ |
| Agregar integrantes a un grupo existente (también offline) | 4 | ✔ |
| Editar nombre e ícono del grupo | 4 | ✔ |
| Salir de un grupo / eliminarlo (solo quien lo creó) | 4 | ✔ |
| Deshacer un pago marcado por error (también offline) | 4 | ✔ |
| Editar perfil (nombre y color del avatar) | 4 | ✔ |
| Configuración: tema claro/oscuro/sistema, notificaciones, sincronización | 4 | ✔ |
| Sincronización en segundo plano cada 15 min (WorkManager) | 4 | ✔ |
| Notificación cuando otro integrante registra un gasto | 4 | ✔ |
| Migración de Room v3 → v4 sin perder cambios pendientes | 4 | ✔ |
| Pruebas de integración del backend (PostgreSQL real con Testcontainers) | 4 | ✔ |
| Pruebas de UI instrumentadas (Compose) de extremo a extremo | 4 | ✔ |
| **Asistente de IA:** escanear una boleta (galería o cámara) y completar el gasto | Extra | ✔ (requiere `GEMINI_API_KEY`, gratuita) |
| **Asistente de IA:** describir el gasto en una frase (“Pagué 120 de la cena entre todos”) | Extra | ✔ (requiere `GEMINI_API_KEY`, gratuita) |

---

## Cuentas de prueba

Al levantar la base por primera vez el backend carga
[`backend/src/main/resources/db/seed.sql`](backend/src/main/resources/db/seed.sql): una cuenta
por integrante y el grupo compartido **“Proyecto Desarrollo Móvil”** (código `DEMO26`) con
tres gastos de ejemplo.

| Integrante | Email | Contraseña |
|---|---|---|
| Rodrigo Gino Alejandro Castillo | `gino@entreamigos.test` | `EntreAmigos2026` |
| Jose Moises Alvines Villegas | `moises@entreamigos.test` | `EntreAmigos2026` |
| Marycielo Mengoa Oliveros | `marycielo@entreamigos.test` | `EntreAmigos2026` |
| Maciel Bresia Contreras Yauri | `maciel@entreamigos.test` | `EntreAmigos2026` |

- El seed corre automáticamente justo después de las migraciones de Flyway, **solo si la tabla
  `usuarios` está vacía** (base nueva). Así, reiniciar la API no “resucita” gastos de demo
  que alguien borró. Para desactivarlo: `DB_SEED=false` en `.env`.
- No se monta en `/docker-entrypoint-initdb.d` porque ahí Postgres lo ejecutaría antes de
  que Flyway cree las tablas.
- Para volver a empezar con datos limpios: `docker compose down -v && docker compose up -d`.

---

## Asistente de IA (Gemini, capa gratuita)

En **Registrar gasto** hay una tarjeta *Asistente de IA* con dos atajos:

- **Escanear boleta** → *Elegir de la galería* o *Tomar foto*: lee el comercio, el **total** y
  la categoría de la boleta.
- **Describir gasto**: “Pagué 120 de la cena entre Moisés, Marycielo y yo” completa
  descripción, monto, categoría, quién pagó y entre quiénes se divide.

El asistente solo **rellena el formulario**; la persona revisa y pulsa *Guardar gasto*, así
que un error de lectura nunca se guarda solo. Necesita conexión (el resto de la app sigue
funcionando sin ella).

**Cómo funciona:** la app envía la foto (reducida a 1568 px, ~300 KB) o el texto al backend
(`POST /ia/boleta`, `POST /ia/gasto-texto`, ver [`backend/API.md`](backend/API.md)); el backend
llama al modelo de IA pidiendo la respuesta con un esquema JSON fijo (salidas estructuradas) y
valida el resultado antes de devolverlo. La clave de la API vive **solo en el servidor**, nunca
en el APK.

**Proveedores** (se elige con `IA_PROVEEDOR`; el resto del sistema no cambia):

| Proveedor | Costo | Modelo por defecto | Clave |
|---|---|---|---|
| `gemini` (por defecto) | **Gratis** (capa gratuita de Google AI Studio, con límite de pedidos por minuto y por día) | `gemini-3.5-flash-lite` | [aistudio.google.com/apikey](https://aistudio.google.com/apikey) |
| `claude` | De pago (créditos prepagados) | `claude-haiku-5-5` | [platform.claude.com/settings/keys](https://platform.claude.com/settings/keys) |

> En la capa gratuita de Gemini, Google puede usar el contenido enviado para mejorar sus
> productos: para la demo usen las boletas ficticias de `scripts/demo/boletas/`, no boletas
> con datos personales.

**Configuración:**

```properties
# .env (no se versiona)
IA_PROVEEDOR=gemini
GEMINI_API_KEY=...        # aistudio.google.com/apikey
IA_MODELO=                # vacío = modelo por defecto del proveedor
```

Luego `docker compose up -d api` y comprueba con `./scripts/probar-ia.sh`, que lee una boleta
de ejemplo e interpreta una frase (2 pedidos de la cuota gratuita). Sin clave, los botones
aparecen igual y muestran “El asistente de IA no está configurado”. Si se agota la cuota
gratuita, la app lo indica y basta con esperar.

---

## Cómo levantar el backend

**Requisitos:** Docker Desktop (o Docker Engine + Compose v2).

```bash
# 1. Variables de entorno (opcional: sin .env se usan valores de desarrollo)
cp .env.example .env
#    edita POSTGRES_PASSWORD y, si 5432/8080 están ocupados, POSTGRES_PORT / API_PORT

# 2. Levantar base de datos + API
docker compose up -d

# 3. Verificar
curl http://localhost:8080/health          # {"estado":"ok"}
curl -X POST http://localhost:8080/auth/login -H "Content-Type: application/json" \
     -d '{"email":"gino@entreamigos.test","password":"EntreAmigos2026"}'   # {"token":"…"}
```

- La primera vez la imagen de la API tarda unos minutos en compilar; las siguientes usan caché.
- Las tablas se crean solas al arrancar la API (Flyway aplica `V1__esquema_inicial.sql`,
  `V2__autenticacion_e_idempotencia.sql` y `V3__login_con_google.sql`) y luego se cargan los
  datos semilla.
- Los datos persisten en el volumen `entreamigos_db_data`.

| Acción | Comando |
|---|---|
| Ver logs de la API | `docker compose logs -f api` |
| Reconstruir tras cambiar el backend | `docker compose up -d --build api` |
| Detener (conserva datos) | `docker compose down` |
| Borrar también los datos | `docker compose down -v` |
| Consola SQL | `docker compose exec db psql -U entreamigos entreamigos` |

El contrato completo (endpoints, cuerpos, respuestas y códigos HTTP) está en
[`backend/API.md`](backend/API.md).

### Ejecutar el backend sin Docker (desarrollo)
Con un PostgreSQL local accesible:

```bash
cd backend
DB_URL=jdbc:postgresql://localhost:5432/entreamigos DB_USER=entreamigos DB_PASSWORD=entreamigos ./gradlew run
```

---

## Cómo ejecutar la app

1. Abrir el proyecto en Android Studio (JDK 17+, SDK 34).
2. Levantar el backend (sección anterior).
3. Ejecutar la configuración `app` en un emulador.

La app apunta a `http://10.0.2.2:8080/`, que es como el emulador ve el `localhost` de la
máquina. Para usar un **teléfono físico** en la misma red Wi-Fi, agrega en
`local.properties` (no se versiona) la IP de la PC:

```properties
entreamigos.api.url=http://192.168.1.50:8080/
```

Si el backend no está levantado la app funciona igual en modo offline.

### Sincronización y notificaciones

- Cada cambio se guarda primero en Room y se sube en cuanto hay conexión.
- Con la app cerrada, **WorkManager** sincroniza cada 15 minutos (con red). Si otro
  integrante registró un gasto en uno de tus grupos, llega una notificación
  “Nuevo gasto en …”. Ambas cosas se pueden apagar en **Configuración**.
- Agregar integrantes, registrar/editar/borrar gastos, liquidar y deshacer pagos funcionan
  sin conexión. Editar el grupo, salir, eliminarlo y editar el perfil necesitan conexión
  (la app lo avisa).

---

## Pruebas

| Suite | Comando | Qué cubre |
|---|---|---|
| Backend: unitarias + integración | `cd backend && ./gradlew test` | Cálculo de saldos, verificación de tokens de Google, validación de las respuestas del asistente de IA (con un modelo falso), la petición que se envía a Gemini y a Claude (contra servidores simulados, sin gastar cuota) y **22 pruebas de la API completa** (auth, grupos, gastos, pagos, idempotencia, permisos, asistente de IA) contra un PostgreSQL real que levanta **Testcontainers** en Docker. Sin Docker, las de integración se omiten. |
| App: unitarias | `./gradlew :app:testDebugUnitTest` | `BalanceCalculator`, el manejo de errores HTTP de `RemoteDataSource` y `AsistenteIaRepository`. |
| App: instrumentadas (UI) | `./gradlew :app:connectedDebugAndroidTest` | 10 pruebas de extremo a extremo con la app real contra el backend de Docker: login/registro/cierre de sesión, ciclo de vida completo de un grupo (crear → gasto → saldo → liquidar → deshacer → agregar integrante → editar → eliminar), perfil y configuración, sincronización entre dos dispositivos (incluida la notificación del worker) y *Describir gasto* del asistente de IA (con o sin clave configurada). |

Para las instrumentadas:

1. `docker compose up -d` (el backend debe responder en `http://localhost:8080/health`).
2. Un emulador con API 26+ encendido (se probaron en el AVD **Lite-A**, API 34). Conviene
   desactivar las animaciones (*Opciones de desarrollador → Escalas de animación → No*).
3. `./gradlew :app:connectedDebugAndroidTest`. Cada prueba crea su propia cuenta
   (`ui-…@prueba.test`, `sync-…@prueba.test`), así que no tocan los datos semilla. Si el
   backend no responde, se omiten.

