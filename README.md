# Recetario · App Android Nativa (Kotlin + Jetpack Compose)

Aplicación Android nativa construida con **Kotlin**, **Jetpack Compose (Material 3)**, **Clean Architecture**, **MVVM**, **Hilt** y **Room (offline-first)** que consume la API REST de Recetario desplegada en AWS (`recetario-api`).

---

## Tecnologías y Stack Real

- **Lenguaje y UI:** Kotlin, Jetpack Compose (BOM), Material 3, tipografía editorial (`Fraunces` + `DM Sans`) y paleta cálida fija independiente del tema del sistema.
- **Arquitectura:** Clean Architecture por característica (`domain` / `data` / `presentation` / `di`), MVVM con flujo unidireccional de datos (UDF), `StateFlow`, `UiState` anotados con `@Immutable` y `collectAsStateWithLifecycle()`.
- **Inyección de dependencias:** Dagger Hilt (`@HiltAndroidApp`, `@AndroidEntryPoint`, `@HiltViewModel`, `@Module` / `@Binds` / `@Provides`).
- **Persistencia local y seguridad de sesión:** Room (`RecetarioDatabase` v3 con `exportSchema = true`, esquema exportado en `app/schemas/`, migraciones conservadoras `MIGRATION_1_2` y `MIGRATION_2_3` sin `fallbackToDestructiveMigration()`), `SharedPreferences` para sesión JWT e identidad anónima de visitante, `data_extraction_rules.xml` y `backup_rules.xml` para excluir credenciales locales y SQLite de copias en la nube o transferencias D2D en Android 12+, y caché temporal controlada en `cacheDir/fotos` vía `FileProvider`.
- **Red y serialización:** Retrofit 3, OkHttp (`AuthInterceptor` + `HttpLoggingInterceptor` condicionado a `BuildConfig.DEBUG` + cliente aislado para Cloudinary), `kotlinx.serialization` y `ConnectivityManager` (`AndroidObservadorConectividad` consumido vía `ObservarConectividadUseCase`).
- **Hardware del dispositivo (5 integraciones completas con Clean Architecture, Hilt y Casos de Uso):**
  - **Cámara y galería:** `ActivityResultContracts.TakePicture()` (vía `FileProvider` y `AlmacenTemporalFotos`) y `PickVisualMedia()` + compresión JPEG/EXIF con reciclaje de `Bitmap` (`PrepararCapturaFotoUseCase`, `PrepararImagenRecetaUseCase`, `SubirImagenRecetaUseCase`).
  - **Bocina (Text-to-Speech):** `AndroidTtsEngine` (DataSource) → `TtsRepositoryImpl` (`TtsEngine`) → `RecetaTtsServiceImpl` → `ObservarLecturaRecetaUseCase` y `ControlarLecturaRecetaUseCase`.
  - **Micrófono (Comandos de voz):** `AndroidSpeechRecognizerEngine` (DataSource) → `ReconocedorVozRepositoryImpl` (`ReconocedorVozEngine`) → `ObservarEstadoVozUseCase` y `ControlarReconocimientoVozUseCase` (permiso `RECORD_AUDIO`, rechazo simple/permanente con acceso a Ajustes y `EstadoVoz` puro en dominio mapeado a `VozUiState`).
  - **Vibración (Temporizador de cocina):** `AndroidVibradorEngine` (DataSource) → `VibradorRepositoryImpl` (`VibradorEngine`) → `ControlarVibracionUseCase`.
  - **Almacenamiento local:** Room SQLite + gestión segura de archivos temporales de captura con limpieza automática al cancelar, procesar o iniciar la aplicación (`LimpiarTemporalesFotosUseCase`).
- **Trabajo en segundo plano y Push (FCM):** Firebase Cloud Messaging (`com.google.gms.google-services` 4.4.2, `firebase-bom` 33.7.0, `firebase-messaging`) para notificaciones de nuevas recetas de cocineros seguidos y likes, coordinado con WorkManager (`LikesWorker` y `RecomendacionWorker`) para evitar duplicaciones.
- **Gestión de versiones:** Gradle 8.9, KSP y Version Catalog (`gradle/libs.versions.toml`).

---

## Arquitectura Real del Proyecto

```text
app/src/main/java/com/perezgomez/recetario/
├── core/
│   ├── database/          # RecetarioDatabase (Room v3, exportSchema = true, MIGRATION_1_2, MIGRATION_2_3 sin fallback destructivo), TypeConverters, DatabaseModule
│   ├── di/                # NetworkModule (logging condicionado a DEBUG), ConnectivityModule
│   ├── domain/            # AppException, UnauthorizedException (401), ForbiddenException (403), Validadores, ObservarConectividadUseCase
│   ├── hardware/
│   │   ├── storage/       # AlmacenTemporalFotos (domain), AndroidAlmacenTemporalFotos (data), UseCases, StorageModule
│   │   ├── tts/           # TtsEngine (domain), AndroidTtsEngine + TtsRepositoryImpl (data), Observar/ControlarLecturaRecetaUseCase, TtsModule
│   │   ├── voz/           # ReconocedorVozEngine + EstadoVoz (domain), AndroidSpeechRecognizerEngine + ReconocedorVozRepositoryImpl (data), UseCases, VozModule
│   │   └── vibracion/     # VibradorEngine (domain), AndroidVibradorEngine + VibradorRepositoryImpl (data), ControlarVibracionUseCase, VibracionModule
│   ├── navigation/        # Rutas, AppNavHost
│   ├── network/           # ApiCaller, AuthInterceptor, ObservadorConectividad, TokenProvider
│   ├── notificaciones/    # FCM (RecetarioFirebaseMessagingService, RemoteDispositivoFcmRepository, NotificacionNavBus, FcmSesionViewModel), canales y WorkManager
│   └── ui/components/     # Componentes editoriales reutilizables (Material 3)
├── features/
│   ├── auth/              # Bienvenida, Login, Registro con selector de rol, perfil (GET /users/me), sesión JWT y visitante anónimo
│   ├── recetas/           # Explorar, Mis recetas, Favoritos, Detalle (+ TTS/voz/temporizador), Formulario CRUD (+ foto)
│   ├── follow/            # Seguimiento real de cocineros (RemoteFollowRepository + FollowApiService + SeguimientoDao Room v3)
│   └── contacto/          # Contáctame (formulario validado conectado a POST /contact + Intents correo/teléfono/WhatsApp)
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

## URL de la API y Contratos Reales Consumidos

Configurada en `app/build.gradle.kts` (`BuildConfig.API_BASE_URL`):

```text
https://9zk01zpds3.execute-api.us-east-1.amazonaws.com/dev/
```

Rutas y contratos implementados en los `ApiService` y DTOs de Android (contrastados con `Api_Recetario/main`):

- **Autenticación, visitante y perfil (`AuthApiService` + `AuthDtos.kt`):**
  - `POST /visitante/sesion` → crea sesión anónima firmada (`{ visitorId, visitorToken }`) para likes públicos.
  - `POST /register` → envía `{ nombre, correo, password, rol }` (`rol`: `"EXPLORADOR"` o `"COCINERO"`) + encabezado opcional `X-Visitor-Token` para migrar likes; conserva el rol devuelto por el servidor como fuente de verdad.
  - `POST /login` → envía `{ correo, password }` + encabezado opcional `X-Visitor-Token`.
  - `GET /users/me` → sincroniza el perfil autenticado (`Authorization: Bearer <jwt>`).
- **Recetas, likes y favoritos (`RecetaApiService`):**
  - `GET /recetas` (catálogo público) y `GET /recetas?mias=true` (recetas propias del cocinero autenticado).
  - `GET /recetas/{id}`, `POST /recetas`, `PUT /recetas/{id}`, `DELETE /recetas/{id}`, `POST /recetas/{id}/imagen-firma` (subida firmada a Cloudinary).
  - `POST /recetas/{id}/like`, `DELETE /recetas/{id}/like` (JWT o `X-Visitor-Id` / `X-Visitor-Token`).
  - `GET /favoritos`, `POST /favoritos/{id}`, `DELETE /favoritos/{id}` (requiere JWT).
  - Campos de autoría y seguimiento en recetas: `autorId`, `autorNombre` y `siguiendoAutor`.
- **Seguimiento de cocineros (`FollowApiService` + `RemoteFollowRepository`):**
  - `POST /cocineros/{autorId}/seguir`
  - `DELETE /cocineros/{autorId}/seguir`
  - `GET /cocineros/{autorId}/seguimiento`
  - `GET /seguidos`
  - Todos requieren `Authorization: Bearer <jwt>` (`EXPLORADOR` y `COCINERO`).
- **Dispositivos FCM (`DispositivoFcmApiService` + `RemoteDispositivoFcmRepository`):**
  - `POST /devices` (`{ token, plataforma: "ANDROID" }`) — alias en backend: `/notificaciones/token`.
  - `DELETE /devices?token=<token>` — alias en backend: `/notificaciones/token`.
  - Requieren `Authorization: Bearer <jwt>` (`EXPLORADOR` y `COCINERO`); visitantes anónimos nunca registran dispositivo.
- **Contacto (`ContactoApiService` + `RemoteContactoRepository`):**
  - `POST /contact` → envía `{ nombre, correo, asunto, mensaje }`.
- **Manejo de errores HTTP en `ApiCaller`:**
  - **`401 Unauthorized` (`UnauthorizedException`):** invalida la sesión local expirada, cancela notificaciones activas, marca/ejecuta revocación del token FCM sin conservar el JWT expirado y redirige a inicio de sesión.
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

### Operativas en Android (Offline-First y Hardware)
- **Registro con selección explícita de rol y control de permisos:** `RegisterScreen` exige elegir el tipo de cuenta (**Explorador**: descubre recetas, guarda favoritos y sigue cocineros; **Cocinero**: además de explorar, puede publicar y gestionar sus propias recetas) y envía `rol` (`EXPLORADOR` o `COCINERO`) en `POST /register`, conservando el rol devuelto por el servidor como fuente de verdad. En `RolUsuario.fromRaw()`, los valores ausentes/en blanco heredados mantienen compatibilidad (`COCINERO`), mientras que cualquier valor desconocido no vacío aplica principio de mínimo privilegio (`EXPLORADOR`).
- **Autenticación persistente:** registro, inicio de sesión, conservación de sesión al reabrir la app y cierre de sesión con limpieza de pila de navegación y cancelación de notificaciones activas.
- **CRUD de recetas con fotografía:** formulario unificado de creación/edición con captura por cámara (`FileProvider`) o selección desde galería (`PickVisualMedia`), compresión JPEG con corrección EXIF y subida firmada a Cloudinary.
- **Likes y Favoritos:** likes públicos para visitantes y registrados, favoritos privados sincronizados con el servidor y reflejados en Room tras confirmación.
- **Lectura en voz alta paso a paso (TTS), voz y temporizador:** reproducción de título, descripción e ingredientes con cantidades/unidades, avance (`Continuar`), repetición (`Repetir`), comandos de voz, temporizador con vibración y detención automática al salir o enviar la app a segundo plano.

### Persistencia Local (Room Offline-First)
- **Fuente única de verdad (SSOT):** `Explorar`, `Mis recetas`, `Favoritos`, `Detalle` y el estado de seguimiento observan flujos reactivos `Flow` en SQLite (`RecetarioDatabase` v3: `RecetaDao` y `SeguimientoDao`).
- **Persistencia completa:** almacena metadatos (`autorId`, `autorNombre`), ingredientes con cantidades y unidades, pasos de preparación (`RecetarioTypeConverters`) y cocineros seguidos (`seguimientos_usuario` + `receta_estado_usuario.siguiendoAutor`).
- **Aislamiento estricto por usuario:** las tablas `receta_estado_usuario` (con `ON DELETE CASCADE`) y `seguimientos_usuario` se particionan por `actorKey` (`USER#<userId>` vs `ANON`), evitando fugas de propiedad, favoritos, likes o seguimientos entre cuentas y visitantes.
- **Consistencia de seguimiento y reconexión automática:** `RemoteFollowRepository` actualiza `seguimientos_usuario` y todas las recetas del mismo autor en `receta_estado_usuario` únicamente tras confirmación exitosa del servidor; `sincronizarSeguidos()` limpia además estados obsoletos (`reemplazarSiguiendoPorAutores`) cuando el usuario deja de seguir a un cocinero. `AndroidObservadorConectividad` dispara la actualización de caché de recetas y seguimiento al recuperar conectividad.
- **Migraciones seguras sin pérdida de datos (`exportSchema = true`, sin `fallbackToDestructiveMigration()`):**
  - `MIGRATION_1_2`: añade columnas opcionales `autorId` y `autorNombre` en `recetas`.
  - `MIGRATION_2_3`: añade `siguiendoAutor` (`INTEGER NOT NULL DEFAULT 0`) en `receta_estado_usuario` y crea la tabla `seguimientos_usuario` con índice por `actorKey`.
  - Las rutas `v1→v2`, `v2→v3` y `v1→v3` están verificadas con pruebas instrumentadas reales en SQLite (`RecetarioDatabaseRoomTest`, 8 pruebas) y esquema exportado en `app/schemas/`.

---

## Configuración de Firebase, Contáctame y Estado Real del Despliegue en AWS

### 1. Firebase Cloud Messaging (`core/notificaciones/`)
- **Configuración local:** plugin `com.google.gms.google-services` (`4.4.2`), `firebase-bom` (`33.7.0`), `firebase-messaging` y `app/google-services.json` (solo local para `com.perezgomez.recetario`, excluido en `.gitignore`; sin credenciales de Firebase Admin SDK en Android ni registro de tokens en logs).
- **Ciclo de vida endurecido del token:**
  - `RemoteDispositivoFcmRepository` serializa registro, renovación (`onNewToken`) y desasociación mediante `Mutex` + contador monotónico `generacionSesion` para impedir condiciones de carrera.
  - Al cerrar sesión con conexión intenta `DELETE /devices?token=<token>` con el JWT activo (nunca envía `DELETE /devices` sin `?token=` para no borrar otros dispositivos del usuario).
  - Si `DELETE /devices` falla (sin red, 5xx, 404, 401/JWT expirado o timeout), al expirar la sesión (`401` en cualquier ViewModel) o al cambiar de cuenta sin desasociación previa, revoca el token en FCM mediante `FirebaseMessaging.deleteToken()`. Si tampoco hay red, persiste una marca local no sensible (`invalidacionPendiente`, **sin conservar nunca el JWT**) que se ejecuta automáticamente al reconectar, al reiniciar la app (incluso sin sesión) o antes de registrar una nueva cuenta.
  - Al cerrar sesión o expirar el JWT se cancelan las notificaciones activas en la barra del sistema (`cancelAll()`) y se ignoran deep-links privados (`NUEVA_RECETA` / `LIKE`) sin sesión activa.
- **Limitación conocida dependiente del backend:** el backend actual (`Api_Recetario/main`) envía mensajes híbridos con bloques `notification` y `data` (sin `targetUserId` y usando `channelId: "recomendaciones"` para `NUEVA_RECETA`), y `DispositivosTable` usa clave `(userId, fcmToken)` sin desasociar el token de otros usuarios al registrarlo. Si el usuario cierra sesión completamente sin conexión, ningún filtro local puede interceptar un mensaje con bloque `notification` que llegue en segundo plano justo antes de completarse `deleteToken()` al recuperar red. La solución definitiva en backend consiste en migrar a mensajes `data`-only con `targetUserId`, garantizar unicidad global de `fcmToken` en `POST /devices` y alinear `channelId` a `"nuevas_recetas"`.

### 2. Canales Oficiales de Contáctame (`features/contacto/`)
Configurados en `RemoteContactoRepository.CANALES_OFICIALES` (activos para Visitante, `EXPLORADOR` y `COCINERO` con manejo de `ActivityNotFoundException`):
- **Correo electrónico:** `alexperez071130@gmail.com` (`ACTION_SENDTO` / `mailto:`)
- **Teléfono de atención:** `+529625996018` (`ACTION_DIAL` / `tel:`)
- **WhatsApp:** `+529681176457` (`ACTION_VIEW` / `https://wa.me/529681176457`)
- **Formulario remoto:** conectado a `POST /contact` (`{ nombre, correo, asunto, mensaje }`).

### 3. Estado real de las pruebas contra AWS
> **Aviso honesto de integración:** en la verificación en vivo contra `https://9zk01zpds3.execute-api.us-east-1.amazonaws.com/dev/`, los endpoints `GET /users/me`, `POST /contact`, `POST/DELETE /devices`, `GET /seguidos` y `/cocineros/{autorId}/*` devolvieron `404 Not Found`, y `GET /recetas`, `POST /login` y `POST /register` devolvieron `500 Internal Server Error`. Por ello, **no existen pruebas E2E en vivo aprobadas contra AWS todavía**; la validación actual corresponde a pruebas unitarias, pruebas de contrato HTTP simuladas (Retrofit 3 + OkHttp), Room SQLite real, SDK de Firebase real y pruebas instrumentadas UI/E2E con repositorios fake en `Pixel_8_API35`. La validación E2E real contra AWS queda pendiente del redespliegue de `Api_Recetario/main` (`sam build && sam deploy`).

---

## Requisitos y Compilación desde una Instalación Limpia

### Requisitos previos
1. **JDK 17** (configurado en `JAVA_HOME` o en Android Studio Koala/Ladybug+).
2. **Android SDK 35** (`compileSdk = 35`, `targetSdk = 35`, `minSdk = 24`) y archivo local `local.properties` apuntando al SDK (`sdk.dir=...`).
3. **Archivo `app/google-services.json`** del proyecto Firebase para el paquete `com.perezgomez.recetario` (requerido por el plugin `com.google.gms.google-services` para compilar; mantenido solo localmente e ignorado en `.gitignore`).
4. **Emulador o dispositivo físico** con API 24+ (p. ej. `Pixel_8_API35` con Google Play Services) para ejecutar pruebas instrumentadas.

### Comandos de compilación y verificación

```powershell
# Compilación Debug
.\gradlew.bat assembleDebug

# Pruebas unitarias JVM (JUnit + Coroutines Test + contratos Retrofit/OkHttp)
.\gradlew.bat testDebugUnitTest

# Análisis estático Android Lint
.\gradlew.bat lintDebug

# Compilación de pruebas instrumentadas
.\gradlew.bat compileDebugAndroidTestKotlin

# Ejecución completa de pruebas instrumentadas en emulador conectado (Pixel_8_API35)
.\gradlew.bat connectedDebugAndroidTest
```

### Cobertura de pruebas verificada
- **Pruebas unitarias y de contrato HTTP simuladas (`src/test` — 236 pruebas en 32 suites, 0 fallos):** validadores, `RolUsuario`, `LoginViewModelTest` (validación de campos, éxito, credenciales inválidas, error de red, estado de carga y protección contra doble envío, error de servidor, roles `EXPLORADOR`/`COCINERO` y resolución de navegación), `RegisterRoleAndPermissionsTest` (selector obligatorio de rol, JSON real en `POST /register` con campo `password` y `rol`, rol del servidor como fuente de verdad), `ApiCaller` (401/403), `RecetaRepositoryImpl`, `RemoteFollowRepository` (mutaciones confirmadas, aislamiento por usuario, limpieza de `siguiendoAutor` obsoleto en `sincronizarSeguidos` y protección contra cierre en vuelo), `RemoteDispositivoFcmRepository` (registro, deduplicación, `onNewToken`, fallo de `DELETE /devices`, logout offline + revocación diferida sin JWT, `401`, rotación en cambio de cuenta, token desconocido y condiciones de carrera), `FcmNotificacionesUseCasesTest`, `HardwareAndArchitectureUseCasesTest` (casos de uso de TTS, micrófono, vibración, conectividad, notificaciones y `FcmSesionViewModel`), `RemoteContactoRepository` + `RemoteContactoRepositoryCanalesTest`, `FormViewModelTest` (incluyendo estado de error y reintento en precarga de edición), mappers, `RecetarioTypeConverters`, `RecetaTtsService`, notificaciones locales/WorkManager, almacenamiento temporal de fotos y los 8 ViewModels de la aplicación.
- **Análisis estático (`lintDebug`):** **0 errores**, **69 advertencias** (únicamente avisos informativos de versiones más recientes de dependencias en `gradle/libs.versions.toml`; 0 advertencias de seguridad, manifiesto, recursos o código propio).
- **Pruebas instrumentadas en `Pixel_8_API35` (`connectedDebugAndroidTest` — 55 pruebas en 10 suites, 0 fallos):**
  - *Verificaciones reales de dispositivo/SDK:* inicialización real de `FirebaseApp`, generación real de token FCM desde el emulador (sin exponerlo en logs), creación de canales (`nuevas_recetas`, `likes`, `recomendaciones`), cancelación de notificaciones activas al cerrar sesión, supresión de push y deep-links privados sin sesión, SQLite Room real (`v1→v2`, `v2→v3`, `v1→v3` y `reemplazarSiguiendoPorAutores`), almacenamiento `FileProvider`, TTS nativo, micrófono (`AndroidSpeechRecognizerEngine` vía `ReconocedorVozRepositoryImpl` y UseCases) y vibración (`AndroidVibradorEngine` vía `VibradorRepositoryImpl` y `ControlarVibracionUseCase`).
  - *Verificaciones UI/E2E con repositorios fake inyectados por Hilt:* `RolesPermisosInstrumentedTest` (2), `FollowInstrumentedTest` (2), `FcmInstrumentedTest` (5), `ContactoInstrumentedTest` (2), `HardwareStorageInstrumentedTest` (3), `HardwareVozVibracionInstrumentedTest` (2), `RecetarioDatabaseRoomTest` (8), `OfflineRoomTtsInstrumentedTest` (2), `RecetarioInstrumentedTest` (5) y `VisualRedesignCaptureTest` (24).
