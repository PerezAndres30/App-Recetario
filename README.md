# Recetario · App Android Nativa (Kotlin + Jetpack Compose)

Aplicación Android nativa construida con **Kotlin**, **Jetpack Compose (Material 3)**, **Clean Architecture**, **MVVM**, **Hilt** y **Room (offline-first)** que consume la API REST de Recetario desplegada en AWS (`recetario-api`).

---

## Tecnologías y Stack Real

- **Lenguaje y UI:** Kotlin, Jetpack Compose (BOM), Material 3, tipografía editorial (`Fraunces` + `DM Sans`) y paleta cálida fija independiente del tema del sistema.
- **Arquitectura:** Clean Architecture por característica (`domain` / `data` / `presentation` / `di`), MVVM con flujo unidireccional de datos (UDF), `StateFlow`, `UiState` anotados con `@Immutable` y `collectAsStateWithLifecycle()`.
- **Inyección de dependencias:** Dagger Hilt (`@HiltAndroidApp`, `@AndroidEntryPoint`, `@HiltViewModel`, `@Module` / `@Binds` / `@Provides`).
- **Persistencia local:** Room (`RecetarioDatabase` v3 con migraciones conservadoras `MIGRATION_1_2` y `MIGRATION_2_3`), `SharedPreferences` para sesión JWT e identidad anónima de visitante, y caché temporal controlada en `cacheDir/fotos` vía `FileProvider`.
- **Red y serialización:** Retrofit 3, OkHttp (`AuthInterceptor` + cliente aislado para Cloudinary), `kotlinx.serialization` y `ConnectivityManager` (`AndroidObservadorConectividad`).
- **Hardware del dispositivo:**
  - **Cámara y galería:** `ActivityResultContracts.TakePicture()` (vía `FileProvider` y `AlmacenTemporalFotos`) y `PickVisualMedia()` + compresión JPEG/EXIF con reciclaje de `Bitmap`.
  - **Bocina (Text-to-Speech):** `android.speech.tts.TextToSpeech` encapsulado detrás de `TtsEngine` (`AndroidTtsEngine`) y `RecetaTtsService`.
  - **Micrófono y Vibración (Unidad 4 — integrado en `15a3e18`):** `AndroidSpeechRecognizerEngine` (`ReconocedorVozEngine`) para comandos de voz en el detalle y temporizador de cocina con `AndroidVibradorEngine` (`VibradorEngine`).
  - **Almacenamiento local:** Room SQLite + gestión segura de archivos temporales de captura con limpieza automática al cancelar, procesar o iniciar la aplicación.
- **Trabajo en segundo plano y Push (FCM):** Firebase Cloud Messaging (`com.google.gms.google-services` 4.4.2, `firebase-bom` 33.7.0, `firebase-messaging`) para notificaciones en tiempo real de nuevas recetas de cocineros seguidos y likes, coordinado con WorkManager para evitar duplicaciones.
- **Gestión de versiones:** Gradle 8.9, KSP y Version Catalog (`gradle/libs.versions.toml`).

---

## Arquitectura Real del Proyecto

```text
app/src/main/java/com/perezgomez/recetario/
├── core/
│   ├── database/          # RecetarioDatabase (Room v3, MIGRATION_1_2, MIGRATION_2_3), TypeConverters, DatabaseModule
│   ├── di/                # NetworkModule, ConnectivityModule
│   ├── domain/            # AppException, UnauthorizedException (401), ForbiddenException (403), Validadores
│   ├── hardware/
│   │   ├── storage/       # AlmacenTemporalFotos (domain), AndroidAlmacenTemporalFotos (data), UseCases, StorageModule
│   │   └── tts/           # TtsEngine (domain), AndroidTtsEngine (data), TtsModule
│   ├── navigation/        # Rutas, AppNavHost
│   ├── network/           # ApiCaller, AuthInterceptor, ObservadorConectividad, TokenProvider
│   ├── notificaciones/    # FCM (RecetarioFirebaseMessagingService, RemoteDispositivoFcmRepository, NotificacionNavBus, FcmSesionViewModel), canales y WorkManager
│   └── ui/components/     # Componentes editoriales reutilizables (Material 3)
├── features/
│   ├── auth/              # Bienvenida, Login, Registro, perfil (GET /users/me), sesión JWT y visitante anónimo
│   ├── recetas/           # Explorar, Mis recetas, Favoritos, Detalle (+ TTS/voz/temporizador), Formulario CRUD (+ foto)
│   ├── follow/            # Seguimiento real de cocineros (RemoteFollowRepository + FollowApiService + SeguimientoDao Room v3)
│   └── contacto/          # Contáctame (formulario validado conectado a `POST /contact` + Intents correo/teléfono/WhatsApp)
└── ui/theme/              # Color, Type, Shape, Theme editorial fijo
```

Flujo de datos unidireccional (UDF) en todas las pantallas:

```text
Screen (Compose + collectAsStateWithLifecycle)
   │ eventos                               ▲ StateFlow<UiState @Immutable>
   ▼                                       │
ViewModel (@HiltViewModel) ──▶ UseCases (domain) ──▶ Repository (interfaz domain)
                                                           │
                                                           ▼
                                               RepositoryImpl (data)
                                              ├── Room DAO (SSOT reactivo)
                                              └── Retrofit ApiService (AWS)
```

---

## URL de la API

Configurada en `app/build.gradle.kts` (`BuildConfig.API_BASE_URL`):

```text
https://9zk01zpds3.execute-api.us-east-1.amazonaws.com/dev/
```

Rutas consumidas contra `recetario-api` (API Gateway + Lambda + DynamoDB + firma Cloudinary):
- Autenticación y perfil: `POST /register` (envía `{ nombre, correo, contrasena, rol }` con `"EXPLORADOR"` o `"COCINERO"` y toma el rol devuelto por el servidor como fuente de verdad), `POST /login`, `GET /users/me` (`Authorization: Bearer <jwt>` y token anónimo de visitante para migración de likes).
- Recetas y social: `GET /recetas`, `GET /recetas/mias`, `GET /recetas/{id}`, `POST /recetas`, `PUT /recetas/{id}`, `DELETE /recetas/{id}`, `POST /recetas/{id}/imagen-firma`, `POST/DELETE /recetas/{id}/like`, `GET /favoritos`, `POST/DELETE /favoritos/{id}` (con campos oficiales `autorId`, `autorNombre` y `siguiendoAutor`).
- Seguimiento de cocineros (`FollowApiService` + `RemoteFollowRepository`): `POST /cocineros/{autorId}/seguir`, `DELETE /cocineros/{autorId}/seguir`, `GET /cocineros/{autorId}/seguimiento`, `GET /seguidos` (todos requieren `Authorization: Bearer <jwt>` según `Api_Recetario/main`).
- Dispositivos FCM (`DispositivoFcmApiService` + `RemoteDispositivoFcmRepository`): `POST /devices` (`{ token, plataforma: "ANDROID" }`) y `DELETE /devices` (`?token=...`), ambos con `Authorization: Bearer <jwt>` (`COCINERO` y `EXPLORADOR`; visitantes anónimos reciben `401`).
- Contacto: `POST /contact` (`ContactoApiService` + `RemoteContactoRepository`, envía `{ nombre, correo, asunto, mensaje }`).
- Manejo de errores HTTP en `ApiCaller`:
  - **`401 Unauthorized` (`UnauthorizedException`):** invalida la sesión local expirada y redirige a inicio de sesión en pantallas protegidas y acciones autenticadas.
  - **`403 Forbidden` (`ForbiddenException`):** informa la falta de permisos sobre el recurso **sin cerrar** la sesión activa del usuario.

---

## Funcionalidades Implementadas

### Matriz de Permisos por Rol (Alineada con `Api_Recetario/main`)

| Funcionalidad | Visitante (sin registro) | `EXPLORADOR` (autenticado) | `COCINERO` (autenticado) |
|---|:---:|:---:|:---:|
| Registro explícito con elección de rol (`POST /register`) | No aplica (acceso anónimo) | **Sí** (elige `EXPLORADOR`) | **Sí** (elige `COCINERO`) |
| Navegación inicial y barra inferior | `Bienvenida` → `Explorar` (sin barra inferior) | `Explorar` (`Explorar` + `Favoritos`) | `Mis recetas` (`Explorar` + `Mis recetas` + `Favoritos`) |
| Explorar catálogo público y detalle de recetas (online y offline Room) | Sí | Sí | Sí |
| Dar / quitar *Me gusta* (Likes) | Sí | Sí | Sí |
| Lectura paso a paso por voz (TTS), comandos de voz y temporizador | Sí | Sí | Sí |
| Contáctame (`POST /contact` + Correo, Teléfono, WhatsApp) y etiqueta de sesión | Sí (`ACCESO VISITANTE`) | Sí (`SESIÓN DE EXPLORADOR`) | Sí (`SESIÓN DE COCINERO`) |
| Guardar y consultar Favoritos privados | No | Sí | Sí |
| Seguir y dejar de seguir cocineros (`POST/DELETE /cocineros/{autorId}/seguir`) | **No** (botón oculto, 0 peticiones) | **Sí** | **Sí** |
| Registro de dispositivo FCM (`POST/DELETE /devices`) y notificaciones de seguimiento | **No** (bloqueado en dominio/repo/push) | **Sí** | **Sí** |
| Crear, editar y eliminar recetas propias (`Mis recetas`, FAB `Nueva receta`, `Editar`/`Eliminar` y cámara/galería) | No | **No** (controles ocultos y bloqueados en dominio/navegación) | **Sí** (solo en recetas propias) |

### Operativas contra la API real y Room offline-first
- **Registro con selección explícita de rol y control de permisos:** `RegisterScreen` exige elegir el tipo de cuenta (**Explorador**: descubre recetas, guarda favoritos y sigue cocineros; **Cocinero**: además de explorar, puede publicar y gestionar sus propias recetas) y envía `rol` (`EXPLORADOR` o `COCINERO`) en `POST /register`, conservando el rol devuelto por el servidor como fuente de verdad. En `RolUsuario.fromRaw()`, los valores ausentes/en blanco heredados mantienen compatibilidad (`COCINERO`), mientras que cualquier valor desconocido no vacío aplica principio de mínimo privilegio (`EXPLORADOR`).
- **Roles Visitante, Explorador y Cocinero:** los visitantes sin registro conservan exploración pública, detalle, likes, TTS/voz/temporizador, caché offline y Contáctame, sin acceso a seguimiento ni notificaciones de seguimiento; `EXPLORADOR` inicia directamente en `Explorar` con `Favoritos`, seguimiento y notificaciones push (sin `Mis recetas`, `Nueva receta`, `Editar` ni `Eliminar`); `COCINERO` inicia en `Mis recetas` con gestión CRUD completa de recetas propias.
- **Autenticación persistente:** registro, inicio de sesión, conservación de sesión al reabrir la app y cierre de sesión con limpieza de pila de navegación.
- **CRUD de recetas con fotografía:** formulario unificado de creación/edición con captura por cámara (`FileProvider`) o selección desde galería (`PickVisualMedia`), compresión JPEG con corrección EXIF y subida firmada a Cloudinary.
- **Likes y Favoritos:** likes públicos para visitantes y registrados, favoritos privados sincronizados con el servidor y reflejados en Room tras confirmación.
- **Lectura en voz alta paso a paso (TTS):** reproducción de título, descripción e ingredientes con cantidades/unidades, avance paso a paso (`Continuar`), repetición (`Repetir`), reinicio, resaltado del paso activo, progreso y detención automática al salir o enviar la app a segundo plano. Funciona también sin internet sobre recetas cacheadas en Room.

### Persistencia Local (Room Offline-First)
- **Fuente única de verdad (SSOT):** `Explorar`, `Mis recetas`, `Favoritos`, `Detalle` y el estado de seguimiento observan flujos reactivos `Flow` en SQLite (`RecetarioDatabase` v3: `RecetaDao` y `SeguimientoDao`).
- **Persistencia completa:** almacena metadatos (`autorId`, `autorNombre`), ingredientes con cantidades y unidades, pasos de preparación (`RecetarioTypeConverters`) y cocineros seguidos (`seguimientos_usuario` + `receta_estado_usuario.siguiendoAutor`).
- **Aislamiento estricto por usuario:** las tablas `receta_estado_usuario` (con `ON DELETE CASCADE`) y `seguimientos_usuario` se particionan por `actorKey` (`USER#<userId>` vs `ANON`), evitando fugas de propiedad, favoritos, likes o seguimientos entre cuentas y visitantes.
- **Consistencia de seguimiento y reconexión automática:** `RemoteFollowRepository` actualiza tanto `seguimientos_usuario` como todas las recetas del mismo autor en `receta_estado_usuario` únicamente tras confirmación exitosa del servidor (sin Outbox ni mutaciones optimistas persistidas). `AndroidObservadorConectividad` dispara la actualización de caché de recetas y seguimiento al recuperar conectividad.
- **Migraciones seguras sin pérdida de datos:**
  - `MIGRATION_1_2`: añade columnas opcionales `autorId` y `autorNombre` en `recetas`.
  - `MIGRATION_2_3`: añade `siguiendoAutor` (`INTEGER NOT NULL DEFAULT 0`) en `receta_estado_usuario` y crea la tabla `seguimientos_usuario` con índice por `actorKey`.
  - Ambas migraciones están respaldadas por pruebas instrumentadas reales en SQLite (`RecetarioDatabaseRoomTest`, incluyendo persistencia tras cierre y reapertura de BD).

---

## Integraciones de Contratos y Bloqueos Pendientes del Backend

> **Aviso importante:** Tras integrar los contratos oficiales publicados en `Api_Recetario/main` (`7deb423` / `d03cbe3`) y re-verificar el despliegue vivo en AWS (`https://9zk01zpds3.execute-api.us-east-1.amazonaws.com/dev/`), el estado real es:

1. **Seguimiento de cocineros (`features/follow/`) — Integrado en Android contra `Api_Recetario/main`, pendiente de redespliegue en AWS:**
   - **Android:** `RemoteFollowRepository` (Retrofit 3 + `kotlinx.serialization` + `SeguimientoDao` + `RecetaDao`) sustituyó completamente a `SimulatedFollowRepository` en producción mediante `FollowModule` y `FollowNetworkModule`. Integrados los 4 endpoints oficiales (`POST/DELETE /cocineros/{autorId}/seguir`, `GET /cocineros/{autorId}/seguimiento`, `GET /seguidos`) y los campos reales `autorId`, `autorNombre`, `siguiendoAutor` en DTO, dominio, mappers y Room v3.
   - **Política definitiva de permisos:** únicamente usuarios autenticados con rol `EXPLORADOR` o `COCINERO` pueden seguir/dejar de seguir cocineros. Para **Visitantes sin registro**, el botón de seguimiento permanece oculto en `DetalleScreen` y no se emite ninguna solicitud de seguimiento (`0` peticiones en `DetalleViewModel`, casos de uso y `RemoteFollowRepository`).
   - **Bloqueo AWS:** las 4 rutas de seguimiento devolvieron `404 Not Found` en el despliegue actual de AWS (requiere `sam build && sam deploy` desde `Api_Recetario/main`).

2. **Perfil y Roles (`POST /register` con `rol` + `GET /users/me`) — Alineado en Android, pendiente de redespliegue en AWS:**
   - **Android:** selector explícito obligatorio (`EXPLORADOR` / `COCINERO`) en `RegisterScreen`, envío de `rol` en `POST /register`, rol devuelto por el servidor como fuente de verdad, sincronización de perfil con `GET /users/me` (`SincronizarPerfilUseCase`), navegación inicial diferenciada por rol, ocultación de `Mis recetas`/`Nueva receta`/`Editar`/`Eliminar` para `EXPLORADOR`, etiquetas de sesión diferenciadas en `Contáctame` y mapeo de mínimo privilegio en `RolUsuario.fromRaw()`.
   - **Bloqueo AWS:** `GET /users/me` devuelve `404 Not Found` y `POST /register` devuelve `500 Internal Server Error` en el despliegue actual de AWS hasta redesplegar `Api_Recetario/main`.

3. **Pantalla Contáctame (`POST /contact` + Canales directos oficiales) — Completo en Android, formulario pendiente de redespliegue en AWS:**
   - **Android (canales directos activos para Visitante, Explorador y Cocinero):** configurados en `RemoteContactoRepository.CANALES_OFICIALES` y listos mediante Android Intents con manejo de `ActivityNotFoundException`:
     - Correo electrónico: `alexperez071130@gmail.com` (`ACTION_SENDTO` / `mailto:`)
     - Teléfono de atención: `+529625996018` (`ACTION_DIAL` / `tel:`)
     - WhatsApp: `+529681176457` (`ACTION_VIEW` / `https://wa.me/529681176457`)
   - **Formulario (`POST /contact`):** conectado mediante `ContactoApiService`, `ContactoRequestDto(nombre, correo, asunto, mensaje)` y `RemoteContactoRepository`.
   - **Bloqueo despliegue AWS:** `POST /contact` continúa devolviendo `404 Not Found` en AWS hasta que se redespliegue `Api_Recetario/main`.

4. **Firebase Cloud Messaging (`core/notificaciones/`) — Integrado completamente en Android contra `Api_Recetario/main`, pendiente de redespliegue en AWS:**
   - **Android:** configurado con plugin `com.google.gms.google-services` (`4.4.2`), `firebase-bom` (`33.7.0`), `firebase-messaging` y `app/google-services.json` local excluido en `.gitignore` (sin credenciales de Firebase Admin SDK en Android ni exposición de tokens en logs).
   - **Gestión de tokens:** `RemoteDispositivoFcmRepository` (Retrofit 3 + `kotlinx.serialization` + `Mutex` + `SharedPrefsFcmTokenStorage`) registra vía `POST /devices` tras login/registro/arranque/reconexión, evita registros duplicados, gestiona `onNewToken` desasociando el token anterior, reintenta errores transitorios de red (sin reintentar `401`/`403`) y desasocia con `DELETE /devices` antes de limpiar el JWT al cerrar sesión.
   - **Recepción y navegación deep-link:** `RecetarioFirebaseMessagingService` + `AndroidNotificador` (canal dedicado `nuevas_recetas` de alta prioridad + canales `likes` y `recomendaciones` creados al arranque) + `NotificacionNavBus` + `FcmSesionViewModel` + `MainActivity` (`singleTop` + `onNewIntent`) + `AppNavHost`. Soporta app cerrada, segundo plano y abierta, deduplicando contra `WorkManager`, y navega directo a `DetalleReceta` con el payload oficial `{ recetaId, tipo: "NUEVA_RECETA" | "LIKE" }`.
   - **Política definitiva de permisos FCM:** el registro de dispositivos (`POST /devices` / `DELETE /devices`) y el despliegue de notificaciones push relacionadas con seguimiento (`NUEVA_RECETA`) están restringidos exclusivamente a usuarios autenticados (`EXPLORADOR` y `COCINERO`); los visitantes sin registro no registran dispositivo ni reciben avisos de seguimiento (`ProcesarNotificacionPushUseCase`).
   - **Estado general del despliegue actual en AWS:** en la verificación en vivo contra `https://9zk01zpds3.execute-api.us-east-1.amazonaws.com/dev/`, `POST /devices`, `DELETE /devices`, `POST /notificaciones/token`, `/visitante/sesion`, `/users/me`, `/contact`, `/seguidos` y `/cocineros/{autorId}/*` devolvieron `404 Not Found`, y `GET /recetas`, `POST /login` y `POST /register` devolvieron `500 Internal Server Error`. Las pruebas E2E en vivo contra AWS (incluida la recepción push disparada por `POST /recetas` en AWS) quedan bloqueadas hasta redesplegar `Api_Recetario/main`.

---

## Instrucciones de Ejecución y Pruebas

### Requisitos
- Android Studio (Koala / Ladybug o superior) con **JDK 17** y **Android SDK 35**.
- Emulador Android (p. ej. `Pixel_8_API35` con Google Play Services) o dispositivo físico con API 24+.
- Archivo `app/google-services.json` del proyecto Firebase (mantenido solo localmente, ignorado en `.gitignore`).

### Abrir y ejecutar
1. Abrir la carpeta raíz del proyecto Android en Android Studio y completar *Gradle Sync*.
2. Seleccionar un emulador o dispositivo y pulsar **Run**, o compilar desde consola:

```powershell
.\gradlew.bat assembleDebug
```

### Comandos de verificación y pruebas

```powershell
# Compilación Debug
.\gradlew.bat assembleDebug

# Pruebas unitarias JVM (JUnit + Coroutines Test)
.\gradlew.bat testDebugUnitTest

# Análisis estático Android Lint
.\gradlew.bat lintDebug

# Compilación de APK de pruebas instrumentadas
.\gradlew.bat assembleDebugAndroidTest

# Ejecución de pruebas instrumentadas en emulador conectado (HiltTestRunner)
adb shell am instrument -w -r `
  -e class com.perezgomez.recetario.RolesPermisosInstrumentedTest,com.perezgomez.recetario.FollowInstrumentedTest,com.perezgomez.recetario.FcmInstrumentedTest,com.perezgomez.recetario.ContactoInstrumentedTest,com.perezgomez.recetario.HardwareStorageInstrumentedTest,com.perezgomez.recetario.RecetarioDatabaseRoomTest,com.perezgomez.recetario.OfflineRoomTtsInstrumentedTest,com.perezgomez.recetario.RecetarioInstrumentedTest `
  com.perezgomez.recetario.test/com.perezgomez.recetario.HiltTestRunner
```

### Cobertura de pruebas verificada
- **Unitarias y de contrato HTTP simuladas (`src/test` — 212 pruebas en 29 suites, 0 fallos):** validadores, `RolUsuario` (`fromRaw` compatible con legado y mínimo privilegio, `puedeGestionarRecetas`, `puedeSeguirCocineros`, `puedeRecibirNotificacionesSeguimiento`), `RegisterRoleAndPermissionsTest` (selección obligatoria de rol, registro con `EXPLORADOR` y `COCINERO`, verificación de JSON real enviado en `POST /register` con Retrofit 3 + OkHttp, conservación del rol del servidor como fuente de verdad), `ApiCaller` (401/403), `RecetaRepositoryImpl`, `RemoteFollowRepository`, `RemoteDispositivoFcmRepository` (`POST/DELETE /devices`, deduplicación, cambio de cuenta, `onNewToken`, visitante, reintentos y `401`), `FcmNotificacionesUseCasesTest` (parser de payloads oficiales, supresión de push para visitantes, deduplicación con WorkManager, `NotificacionNavBus` y `FcmSesionViewModel`), `RemoteContactoRepository`, mappers, `RecetarioTypeConverters`, `RecetaTtsService`, notificaciones locales, almacenamiento temporal de fotos, casos de uso y ViewModels (`HomeViewModel`, `DetalleViewModel`, `ContactoViewModel`, `RegisterViewModel`).
- **Análisis estático (`lintDebug`):** 0 errores.
- **Instrumentadas en `Pixel_8_API35` (`src/androidTest` — 26 pruebas en 8 suites, 0 fallos):**
  - *Verificaciones reales de dispositivo/SDK:* inicialización real de `FirebaseApp` desde `app/google-services.json`, generación real de token FCM contra Firebase desde el emulador (sin exponerlo en logs), creación real de canales (`nuevas_recetas`, `likes`, `recomendaciones`), supresión de push de seguimiento para visitantes y publicación real en `NotificationManager.activeNotifications` para usuarios autenticados con permiso `POST_NOTIFICATIONS`, SQLite Room real con migraciones `v1→v3` y `v2→v3`, almacenamiento `FileProvider` y TTS nativo.
  - *Verificaciones UI/E2E con repositorios fake inyectados por Hilt:* `RolesPermisosInstrumentedTest` (selector obligatorio en `RegisterScreen`, registro de `EXPLORADOR` y `COCINERO`, inicio directo por rol, ocultación de `Mis recetas`/`Nueva receta`/`Editar`/`Eliminar` para `EXPLORADOR`, etiquetas de sesión en `Contáctame` y preservación de flujo público de Visitante), navegación deep-link desde notificación en app cerrada y abierta (`onNewIntent`), registro/desasociación FCM al cerrar sesión, flujo offline + reconexión, matriz de permisos de seguimiento, CRUD/Likes/Favoritos y Contáctame con Intents oficiales.
