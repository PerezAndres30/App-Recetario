package com.perezgomez.recetario.core.notificaciones.domain

import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.features.recetas.domain.repositories.RecetaRepository
import javax.inject.Inject

/**
 * Recomienda una receta ajena de las categorías que más le gustan al usuario
 * (según sus favoritas y las recetas a las que dio like).
 */
class RecomendarRecetaUseCase @Inject constructor(
    private val recetaRepository: RecetaRepository,
    private val authRepository: AuthRepository,
    private val prefs: NotificacionesPrefs,
    private val notificador: NotificadorSistema,
) {
    /** Devuelve true si se mandó una recomendación. */
    suspend operator fun invoke(): Result<Boolean> {
        if (!authRepository.haySesion()) return Result.success(false)
        val usuario = authRepository.usuarioActual() ?: return Result.success(false)

        val catalogo = recetaRepository.listar(soloMias = false).getOrElse { return Result.failure(it) }
        // Si fallan los favoritos, se sigue con lo que ya trae el catálogo (esFavorito / leDiLike).
        val favoritos = recetaRepository.listarFavoritos().getOrDefault(emptyList())

        // Evita emitir notificaciones si la sesión cerró o cambió mientras corría el Worker.
        if (!authRepository.haySesion() || authRepository.usuarioActual()?.id != usuario.id) {
            return Result.success(false)
        }

        val gustos = (favoritos + catalogo.filter { it.esFavorito || it.leDiLike }).distinctBy { it.id }
        if (gustos.isEmpty()) return Result.success(false)

        val yaRecomendadas = prefs.recomendadas(usuario.id)
        var receta = elegirRecomendacion(gustos, catalogo, yaRecomendadas)
        var historial = yaRecomendadas
        if (receta == null && yaRecomendadas.isNotEmpty()) {
            // Ya se recomendó todo lo disponible: se empieza otra vuelta.
            historial = emptySet()
            receta = elegirRecomendacion(gustos, catalogo, historial)
        }
        if (receta == null) return Result.success(false)

        notificador.avisarRecomendacion(receta)
        prefs.guardarRecomendadas(usuario.id, historial + receta.id)
        return Result.success(true)
    }

    companion object {
        /**
         * Categoría más frecuente entre [gustos] primero; dentro de ella, la receta con más likes.
         * Excluye recetas propias, ya favoritas, ya con like y las ya recomendadas.
         */
        fun elegirRecomendacion(
            gustos: List<Receta>,
            catalogo: List<Receta>,
            yaRecomendadas: Set<String>,
        ): Receta? {
            val categorias = gustos.groupingBy { it.categoria }.eachCount()
                .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .map { it.key }

            for (categoria in categorias) {
                val candidata = catalogo
                    .filter {
                        it.categoria == categoria && !it.esPropia && !it.esFavorito &&
                            !it.leDiLike && it.id !in yaRecomendadas
                    }
                    .sortedWith(compareByDescending<Receta> { it.likesCount }.thenBy { it.titulo })
                    .firstOrNull()
                if (candidata != null) return candidata
            }
            return null
        }
    }
}
