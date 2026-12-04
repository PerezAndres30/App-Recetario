package com.perezgomez.recetario.core.notificaciones.domain

import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import com.perezgomez.recetario.features.recetas.domain.repositories.RecetaRepository
import javax.inject.Inject

/**
 * Compara los likes actuales de las recetas del usuario con los de la última revisión y avisa de los nuevos.
 * La primera revisión solo guarda la línea base, para no avisar de likes antiguos.
 */
class RevisarLikesNuevosUseCase @Inject constructor(
    private val recetaRepository: RecetaRepository,
    private val authRepository: AuthRepository,
    private val prefs: NotificacionesPrefs,
    private val notificador: NotificadorSistema,
) {
    /** Devuelve cuántas recetas tuvieron likes nuevos. */
    suspend operator fun invoke(): Result<Int> {
        if (!authRepository.haySesion()) return Result.success(0)
        val usuario = authRepository.usuarioActual() ?: return Result.success(0)
        if (!usuario.rol.puedeGestionarRecetas) return Result.success(0)

        val mias = recetaRepository.listar(soloMias = true)
            .getOrElse { return Result.failure(it) }
            .filter { it.esPropia }

        // Si el usuario cerró sesión o cambió de cuenta mientras se consultaba la API, no notificar.
        if (!authRepository.haySesion() || authRepository.usuarioActual()?.id != usuario.id) {
            return Result.success(0)
        }

        val previos = prefs.likesConocidos(usuario.id)
        val nuevos = if (previos == null) {
            emptyList()
        } else {
            mias.mapNotNull { receta ->
                val diferencia = receta.likesCount - (previos[receta.id] ?: 0)
                if (diferencia > 0) LikeNuevo(receta.id, receta.titulo, diferencia, receta.likesCount) else null
            }
        }

        if (nuevos.isNotEmpty()) notificador.avisarLikes(nuevos)
        // La línea base se actualiza al final: si algo falló antes, el aviso se reintenta en la próxima revisión.
        prefs.guardarLikesConocidos(usuario.id, mias.associate { it.id to it.likesCount })
        return Result.success(nuevos.size)
    }
}
