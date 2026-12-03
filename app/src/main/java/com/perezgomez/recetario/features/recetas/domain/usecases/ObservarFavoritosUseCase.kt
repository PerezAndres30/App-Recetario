package com.perezgomez.recetario.features.recetas.domain.usecases

import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.features.recetas.domain.repositories.RecetaRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Observa de forma reactiva la colección privada de favoritos del Cocinero autenticado en Room.
 * Si no hay sesión activa emite lista vacía sin exponer información privada de ninguna cuenta.
 */
class ObservarFavoritosUseCase @Inject constructor(
    private val recetaRepository: RecetaRepository,
    private val authRepository: AuthRepository,
) {
    operator fun invoke(): Flow<List<Receta>> {
        if (!authRepository.haySesion()) return flowOf(emptyList())
        return recetaRepository.observarFavoritos()
    }
}
