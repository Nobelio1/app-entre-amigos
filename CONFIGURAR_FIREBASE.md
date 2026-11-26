# Configurar Firebase en una PC nueva (login con Google)

El botón **“Continuar con Google”** usa Firebase Authentication. Todo lo demás de la app
funciona sin Firebase: si no está configurado, el botón simplemente no aparece.

Para que funcione en una PC hacen falta **3 cosas**:

| Qué | Dónde | Por qué es por PC |
|---|---|---|
| La huella **SHA-1** de esta PC registrada en Firebase | Consola de Firebase | Cada PC tiene su propio keystore de debug (`~/.android/debug.keystore`). Google solo acepta el login desde APKs firmados con un SHA-1 registrado. |
| El archivo `app/google-services.json` | Carpeta `app/` del proyecto | Está en `.gitignore`: no viene al clonar el repo. |
| `FIREBASE_PROJECT_ID` en `.env` | Raíz del proyecto | `.env` tampoco se versiona. El backend lo usa para validar los tokens. |

> Si el proyecto de Firebase ya existe (se creó en la PC anterior), **no hay que crear otro**:
> sigue la **Opción A**. Solo usa la **Opción B** si nadie del equipo tiene acceso a ese proyecto.

---

## Paso 0 — Requisitos en esta PC

1. Android Studio instalado y el proyecto compilado **al menos una vez** (esto crea
   `~/.android/debug.keystore`).
2. Docker funcionando (`docker compose up -d` levanta la base y la API).
3. Una cuenta de Google con acceso al proyecto de Firebase.

## Paso 1 — Obtener el SHA-1 de esta PC

En Linux/macOS:

```bash
keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android | grep SHA1
```

En Windows (PowerShell):

```powershell
keytool -list -v -keystore "$env:USERPROFILE\.android\debug.keystore" -alias androiddebugkey -storepass android
```

También sirve, desde la raíz del proyecto: `./gradlew signingReport` → variante `debug` → línea `SHA1`.

Copia el valor, tiene la forma `AB:CD:12:...` (20 pares de caracteres).

---

## Opción A — El proyecto de Firebase ya existe (lo normal)

1. Entra a <https://console.firebase.google.com> con una cuenta que tenga acceso y abre el
   proyecto de EntreAmigos. Si no aparece, pide a quien lo creó que te agregue en
   *Configuración del proyecto → Usuarios y permisos → Agregar miembro*.
2. Ve a **⚙ Configuración del proyecto → General → Tus apps** y elige la app Android
   `com.entreamigos.app`.
3. En **Huellas digitales del certificado SHA** pulsa **Agregar huella digital**, pega el
   SHA-1 del Paso 1 y guarda. Las huellas de las otras PCs se dejan como están.
4. En la misma pantalla pulsa **Descargar google-services.json** y cópialo en:

   ```
   app-entre-amigos/app/google-services.json
   ```

   Descárgalo **después** de agregar la huella (el archivo nuevo ya la incluye).
5. Anota el **ID del proyecto** (está arriba en *Configuración del proyecto → General*, por
   ejemplo `entreamigos-1a2b3`). Se usa en el Paso 3.

Sigue en el **Paso 3**.

## Opción B — Crear un proyecto de Firebase nuevo

Solo si no hay acceso al proyecto anterior. Como la base de datos es local (Docker de cada
PC), las cuentas de Google de la otra PC no existen aquí y no hay conflicto. Ojo: en una base
donde alguien ya entró con Google usando el proyecto **viejo**, esa cuenta queda atada a él y
el backend responde 409; en ese caso recrea la base con `docker compose down -v && docker compose up -d`.

1. <https://console.firebase.google.com> → **Agregar proyecto** → nombre (ej. `entreamigos`).
   Google Analytics es opcional (se puede desactivar).
2. En la página del proyecto pulsa el ícono de **Android** para registrar la app:
   - Nombre del paquete: `com.entreamigos.app` (exactamente este)
   - Sobrenombre: `EntreAmigos` (opcional)
   - Certificado SHA-1: el del Paso 1
   - Pulsa **Registrar app**. Puedes saltar los pasos de “Agregar el SDK” (el proyecto ya
     lo tiene).
3. **Activar Google como proveedor:** menú *Compilación → Authentication → Comenzar →
   Sign-in method → Google → Habilitar*, elige un correo de asistencia y **Guardar**.
4. **Ahora sí** descarga el `google-services.json` (*⚙ Configuración del proyecto → Tus apps*)
   y cópialo en `app/google-services.json`. Si lo descargas antes del paso 3, le falta el
   *Web client ID* y el login falla.
5. Anota el **ID del proyecto** para el Paso 3.

---

## Paso 2 — Comprobar el archivo

```bash
ls app/google-services.json
grep -c '"client_type": 3' app/google-services.json   # debe ser 1 o más (el Web client ID)
grep '"package_name"' app/google-services.json        # debe decir com.entreamigos.app
```

Si el `grep` de `client_type` da `0`, Google no está habilitado en Authentication
(Opción B, paso 3): habilítalo y vuelve a descargar el archivo.

## Paso 3 — Configurar el backend

1. Si no existe `.env` en la raíz del proyecto, créalo a partir del ejemplo:

   ```bash
   cp .env.example .env
   ```

2. Edita `.env` y pon el ID del proyecto:

   ```properties
   FIREBASE_PROJECT_ID=entreamigos-1a2b3
   ```

3. Reinicia la API para que tome el valor:

   ```bash
   docker compose up -d api
   docker compose logs api | grep -i google
   ```

   Debe aparecer: `Inicio de sesión con Google habilitado para el proyecto Firebase '...'`.
   Si dice `FIREBASE_PROJECT_ID no está definido`, revisa el `.env`.

## Paso 4 — Compilar y probar

1. En Android Studio: **File → Sync Project with Gradle Files** y luego ejecuta `app`.
   (El plugin de Google Services solo se activa si existe `app/google-services.json`.)
2. Usa un **emulador con imagen “Google Play”** o un teléfono físico. El login con Google
   necesita Google Play Services actualizado y una cuenta de Google en el dispositivo
   (*Ajustes → Cuentas → Agregar cuenta*).
   - En esta laptop: **Phone-A** y **Phone-B** son imágenes *Google Play* (sirven).
     **Lite-A** y **Lite-B** son *Google APIs*, sin Play Store: para el login con Google
     mejor no usarlos (para el resto de la app sí sirven).
3. En la pantalla de inicio debe aparecer **“Continuar con Google”**. Al tocarlo se elige la
   cuenta y se entra a la app.

---

## Problemas frecuentes

| Síntoma | Causa | Solución |
|---|---|---|
| No aparece el botón “Continuar con Google” | Falta `app/google-services.json` o no se sincronizó Gradle | Copia el archivo en `app/` y haz *Sync Project with Gradle Files* |
| `DEVELOPER_ERROR`, error `[28444]` o “No hay cuentas de Google disponibles” justo después de elegir la cuenta | El SHA-1 de **esta** PC no está en Firebase, o el `google-services.json` es anterior a agregarlo | Paso 1 + Opción A (pasos 3 y 4). Espera 1–2 minutos tras guardar la huella |
| “No hay cuentas de Google disponibles” sin mostrar selector | El dispositivo no tiene cuenta de Google o no tiene Google Play | Agrega una cuenta en *Ajustes → Cuentas* o usa Phone-A/Phone-B |
| La app muestra un error 503 / “no está configurado en el servidor” | El backend no tiene `FIREBASE_PROJECT_ID` | Paso 3 |
| Error 401 “token inválido” al volver del selector | `FIREBASE_PROJECT_ID` no coincide con el proyecto del `google-services.json` | Copia el ID exacto (campo `project_id` dentro del `google-services.json`) en `.env` y reinicia la API |
| “Ya existe una cuenta con ese email. Inicia sesión con tu contraseña.” | Ese email ya tenía cuenta con contraseña y Google no confirmó el email | Entra con email y contraseña |

## Qué NO se sube al repositorio

`app/google-services.json` y `.env` están en `.gitignore`. Compártelos con el equipo por un
canal privado, o que cada integrante descargue el JSON desde la consola (Opción A). Cada
integrante debe agregar el SHA-1 de **su** PC en Firebase.
