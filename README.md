# Recetario · App Android Nativa (Kotlin + Jetpack Compose)

Aplicación Android nativa construida con **Kotlin**, **Jetpack Compose (Material 3)**, **Clean Architecture**, **MVVM**, **Hilt** y **Room (offline-first)** que consume la API REST de Recetario desplegada en AWS (`recetario-api`).

---

## Tecnologías y Stack Real

- **Lenguaje y UI:** Kotlin, Jetpack Compose (BOM), Material 3, tipografía editorial (`Fraunces` + `DM Sans`) y paleta cálida fija independiente del tema del sistema.
- **Arquitectura:** Clean Architecture por característica (`domain` / `data` / `presentation` / `di`), MVVM con flujo unidireccional de datos (UDF), `StateFlow`, `UiState` anotados con `@Immutable` y `collectAsStateWithLifecycle()`.
- **Inyección de dependencias:** Dagger Hilt (`@HiltAndroidApp`, `@AndroidEntryPoint`, `@HiltViewModel`, `@Module` / `@Binds` / `@Provides`).
- **Persistencia local:** Room (`RecetarioDatabase` v2 con migración conservadora `MIGRATION_1_2`), `SharedPreferences` para sesión JWT e identidad anónima de visitante, y caché temporal controlada en `cacheDir/fotos` vía `FileProvider`.
- **Red y serialización:** Retrofit, OkHttp (`AuthInterceptor` + cliente aislado para Cloudinary), `kotlinx.serialization` y `ConnectivityManager` (`AndroidObservadorConectividad`).
- **Hardware del dispositivo:**
  - **Cámara y galería:** `ActivityResultContracts.TakePicture()` (vía `FileProvider` y `AlmacenTemporalFotos`) y `PickVisualMedia()` + compresión JPEG/EXIF con reciclaje de `Bitmap`.
  - **Bocina (Text-to-Speech):** `android.speech.tts.TextToSpeech` encapsulado detrás de `TtsEngine` (`AndroidTtsEngine`) y `RecetaTtsService`.
  - **Almacenamiento local:** Room SQLite + gestión segura de archivos temporales de captura con limpieza automática al cancelar, procesar o iniciar la aplicación.
- **Trabajo en segundo plano:** WorkManager (notificaciones locales periódicas de recomendaciones y actividad de likes).
- **Gestión de versiones:** Gradle 8.9, KSP y Version Catalog (`gradle/libs.versions.toml`).

---

## Arquitectura Real del Proyecto

```text
app/src/main/java/com/perezgomez/recetario/
├── core/
│   ├── database/          # RecetarioDatabase (Room v2, MIGRATION_1_2), TypeConverters, DatabaseModule
│   ├── di/                # NetworkModule, ConnectivityModule
│   ├── domain/            # AppException, UnauthorizedException (401), ForbiddenException (403), Validadores
│   ├── hardware/
│   │   ├── storage/       # AlmacenTemporalFotos (domain), AndroidAlmacenTemporalFotos (data), UseCases, StorageModule
│   │   └── tts/           # TtsEngine (domain), AndroidTtsEngine (data), TtsModule
│   ├── navigation/        # Rutas, AppNavHost
│   ├── network/           # ApiCaller, AuthInterceptor, ObservadorConectividad, TokenProvider
│   ├── notificaciones/    # NotificadorSistema, WorkManager, casos de uso de alertas locales
│   └── ui/components/     # Componentes editoriales reutilizables (Material 3)
├── features/
│   ├── auth/              # Bienvenida, Login, Registro, sesión persistente JWT y visitante anónimo
│   ├── recetas/           # Explorar, Mis recetas, Favoritos, Detalle (+ TTS), Formulario CRUD (+ foto)
│   ├── follow/            # Seguimiento de cocineros (contrato de dominio + simulación local aislada; pendiente de API)
│   └── contacto/          # Contáctame (formulario validado + Intents correo/teléfono/WhatsApp; pendiente de API)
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

Rutas consumidas actualmente contra `recetario-api` (API Gateway + Lambda + DynamoDB + firma Cloudinary):
- Autenticación: `POST /register`, `POST /login` (`Authorization: Bearer <jwt>` y token anónimo de visitante para migración de likes).
- Recetas y social: `GET /recetas`, `GET /recetas/mias`, `GET /recetas/{id}`, `POST /recetas`, `PUT /recetas/{id}`, `DELETE /recetas/{id}`, `POST /recetas/{id}/imagen/firma`, `POST/DELETE /recetas/{id}/like`, `GET /favoritos`, `POST/DELETE /favoritos/{id}`.
- Manejo de errores HTTP en `ApiCaller`:
  - **`401 Unauthorized` (`UnauthorizedException`):** invalida la sesión local expirada y redirige a inicio de sesión en pantallas protegidas y acciones autenticadas.
  - **`403 Forbidden` (`ForbiddenException`):** informa la falta de permisos sobre el recurso **sin cerrar** la sesión activa del usuario.

---

## Funcionalidades Implementadas

### Operativas contra la API real y Room offline-first
- **Roles Visitante y Cocinero:** exploración pública del catálogo para visitantes; creación, edición, eliminación y favoritos privados exclusivos para cocineros autenticados.
- **Autenticación persistente:** registro, inicio de sesión, conservación de sesión al reabrir la app y cierre de sesión con limpieza de pila de navegación.
- **CRUD de recetas con fotografía:** formulario unificado de creación/edición con captura por cámara (`FileProvider`) o selección desde galería (`PickVisualMedia`), compresión JPEG con corrección EXIF y subida firmada a Cloudinary.
- **Likes y Favoritos:** likes públicos para visitantes y registrados, favoritos privados sincronizados con el servidor y reflejados en Room tras confirmación.
- **Lectura en voz alta paso a paso (TTS):** reproducción de título, descripción e ingredientes con cantidades/unidades, avance paso a paso (`Continuar`), repetición (`Repetir`), reinicio, resaltado del paso activo, progreso y detención automática al salir o enviar la app a segundo plano. Funciona también sin internet sobre recetas cacheadas en Room.

### Persistencia Local (Room Offline-First)
- **Fuente única de verdad (SSOT):** `Explorar`, `Mis recetas`, `Favoritos` y `Detalle` observan flujos reactivos `Flow` de `RecetaDao` en SQLite (`RecetarioDatabase` v2).
- **Persistencia completa:** almacena metadatos, ingredientes con cantidades y unidades, y pasos de preparación mediante `RecetarioTypeConverters`.
- **Aislamiento estricto por usuario:** tabla `receta_estado_usuario` particionada por `actorKey` (`USER#<userId>` vs `ANON`) con `ON DELETE CASCADE`, evitando fugas de propiedad, favoritos o likes entre cuentas y visitantes.
- **Reconexión automática:** `AndroidObservadorConectividad` dispara la actualización de caché al recuperar conectividad; las escrituras actualizan Room únicamente tras confirmación exitosa del servidor (sin Outbox ni cola offline).
- **Migración segura:** `RecetarioDatabase.MIGRATION_1_2` añade columnas opcionales de autor (`autorId`, `autorNombre`) preservando los datos existentes en v1, respaldada por prueba instrumentada real en SQLite.

---

## Integraciones Pendientes con el Backend

> **Aviso importante:** Las siguientes dos funcionalidades cuentan con arquitectura, validaciones e interfaz preparadas en Android, pero **NO están terminadas de extremo a extremo** mientras no se conecten a los contratos oficiales del backend.

1. **Seguimiento de cocineros (`features/follow/`) — Pendiente de API real:**
   - **Estado actual:** contrato de dominio (`FollowRepository`), casos de uso reactivos con `Flow` e integración visual en `DetalleScreen`. Utiliza temporalmente `SimulatedFollowRepository` **bloqueado en compilaciones de producción** (`BuildConfig.DEBUG`) y etiquetado explícitamente como simulación local. En respuestas reales del backend actual (`RecetaDto`), `autorId` es `null` y el botón de seguimiento permanece oculto para evitar operaciones ficticias.
   - **Pendiente del backend:** exponer `autorId` y `autorNombre` (y opcionalmente `siguiendoAutor`) en las respuestas de recetas, y publicar los endpoints oficiales para seguir, dejar de seguir y consultar seguidos. Al recibirlos, se implementará `RemoteFollowRepository` + tabla confirmada en Room sustituyendo únicamente el binding en `FollowModule.kt`.

2. **Pantalla Contáctame (`features/contacto/`) — Pendiente de API real y datos oficiales:**
   - **Estado actual:** pantalla accesible para **Visitante** y **Cocinero**, formulario provisional (`nombre`, `correo`, `asunto`, `mensaje`) con validaciones en dominio y ViewModel, y construcción de Android Intents para correo (`mailto:`), teléfono (`ACTION_DIAL` `tel:`) y WhatsApp (`https://wa.me/...`). Utiliza `PendingRemoteContactoRepository`, que **no simula envíos exitosos** en producción ni inventa direcciones/teléfonos oficiales.
   - **Pendiente del backend y equipo:** definir el endpoint oficial del formulario de contacto y confirmar los datos oficiales de soporte (correo, teléfono y WhatsApp) para sustituir `PendingRemoteContactoRepository` en `ContactoModule.kt`.

---

## Instrucciones de Ejecución y Pruebas

### Requisitos
- Android Studio (Koala / Ladybug o superior) con **JDK 17** y **Android SDK 35**.
- Emulador Android (p. ej. `Pixel_8_API35`) o dispositivo físico con API 24+.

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
  -e class com.perezgomez.recetario.ContactoInstrumentedTest,com.perezgomez.recetario.HardwareStorageInstrumentedTest,com.perezgomez.recetario.FollowInstrumentedTest,com.perezgomez.recetario.RecetarioDatabaseRoomTest,com.perezgomez.recetario.OfflineRoomTtsInstrumentedTest,com.perezgomez.recetario.RecetarioInstrumentedTest `
  com.perezgomez.recetario.test/com.perezgomez.recetario.HiltTestRunner
```

### Cobertura de pruebas verificada
- **Unitarias (`src/test`):** validadores, `ApiCaller` (401/403), `RecetaRepositoryImpl` (SSOT Room), mappers, `RecetarioTypeConverters`, `RecetaTtsService`, notificaciones, almacenamiento temporal de fotos, casos de uso y ViewModels (`Home`, `Favoritos`, `Detalle`, `Form`, `Contacto`, `Follow`).
- **Instrumentadas (`src/androidTest`):** SQLite Room real + migración v1→v2, almacenamiento temporal `FileProvider`, flujo offline + TTS nativo + reconexión automática, flujo E2E de Visitante/Cocinero/CRUD/Likes/Favoritos, seguimiento simulado en entorno de prueba y Contáctame con Intents.
