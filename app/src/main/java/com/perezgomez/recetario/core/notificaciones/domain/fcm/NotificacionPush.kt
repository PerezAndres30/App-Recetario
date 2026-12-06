package com.perezgomez.recetario.core.notificaciones.domain.fcm

/** Tipos oficiales de eventos push emitidos por `Api_Recetario/main` (`src/handlers/crear.ts` y `likeDar.ts`). */
enum class TipoNotificacionPush {
    NUEVA_RECETA,
    LIKE,
    DESCONOCIDO,
}

/** Representación de dominio de un mensaje recibido desde Firebase Cloud Messaging. */
data class NotificacionPush(
    val tipo: TipoNotificacionPush,
    val recetaId: String?,
    val titulo: String,
    val cuerpo: String,
    val canalOrigen: String? = null,
)

/** Destino de navegación resuelto al pulsar una notificación push. */
sealed interface DestinoNotificacion {
    data class DetalleReceta(val recetaId: String) : DestinoNotificacion
}

/**
 * Interpreta los payloads oficiales enviados por `Api_Recetario/main`:
 * - Nueva receta de cocinero seguido (`src/handlers/crear.ts`):
 *   `data = { "recetaId": "...", "tipo": "NUEVA_RECETA" }`
 * - Me gusta en receta propia (`src/handlers/likeDar.ts`):
 *   `data = { "recetaId": "...", "tipo": "LIKE" }`
 */
object NotificacionPushParser {

    const val CLAVE_RECETA_ID = "recetaId"
    const val CLAVE_TIPO = "tipo"

    fun parsearTipo(valor: String?): TipoNotificacionPush = when (valor?.trim()?.uppercase()) {
        "NUEVA_RECETA" -> TipoNotificacionPush.NUEVA_RECETA
        "LIKE" -> TipoNotificacionPush.LIKE
        else -> TipoNotificacionPush.DESCONOCIDO
    }

    fun parsear(
        data: Map<String, String>,
        tituloRemoto: String?,
        cuerpoRemoto: String?,
        canalOrigen: String? = null,
    ): NotificacionPush {
        val tipo = parsearTipo(data[CLAVE_TIPO])
        val recetaId = data[CLAVE_RECETA_ID]?.trim()?.takeIf { it.isNotEmpty() }

        val tituloPorDefecto = when (tipo) {
            TipoNotificacionPush.NUEVA_RECETA -> "Nueva receta disponible"
            TipoNotificacionPush.LIKE -> "¡Nuevo me gusta en tu receta!"
            TipoNotificacionPush.DESCONOCIDO -> "Recetario"
        }
        val cuerpoPorDefecto = when (tipo) {
            TipoNotificacionPush.NUEVA_RECETA -> "Un cocinero que sigues publicó una nueva receta."
            TipoNotificacionPush.LIKE -> "A alguien le gustó una de tus recetas."
            TipoNotificacionPush.DESCONOCIDO -> "Abre Recetario para ver las novedades."
        }

        val titulo = tituloRemoto?.trim()?.takeIf { it.isNotEmpty() }
            ?: data["titulo"]?.trim()?.takeIf { it.isNotEmpty() }
            ?: data["title"]?.trim()?.takeIf { it.isNotEmpty() }
            ?: tituloPorDefecto

        val cuerpo = cuerpoRemoto?.trim()?.takeIf { it.isNotEmpty() }
            ?: data["cuerpo"]?.trim()?.takeIf { it.isNotEmpty() }
            ?: data["body"]?.trim()?.takeIf { it.isNotEmpty() }
            ?: cuerpoPorDefecto

        return NotificacionPush(
            tipo = tipo,
            recetaId = recetaId,
            titulo = titulo,
            cuerpo = cuerpo,
            canalOrigen = canalOrigen?.trim()?.takeIf { it.isNotEmpty() },
        )
    }

    fun resolverDestino(recetaId: String?, tipo: String? = null): DestinoNotificacion? {
        val idLimpio = recetaId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return when (parsearTipo(tipo)) {
            TipoNotificacionPush.NUEVA_RECETA,
            TipoNotificacionPush.LIKE,
            TipoNotificacionPush.DESCONOCIDO,
            -> DestinoNotificacion.DetalleReceta(idLimpio)
        }
    }
}
