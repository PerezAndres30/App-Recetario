package com.perezgomez.recetario.features.recetas.domain.usecases

import com.perezgomez.recetario.features.auth.domain.repositories.AuthRepository
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.features.recetas.domain.repositories.RecetaRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Observa de forma reactiva las recetas propias del Cocinero autenticado desde Room.
 * Si no existe sesión activa devuelve un flujo vacío para proteger el aislamiento entre roles.
 */
class ObservarMisRecetasUseCase @Inject constructor(
    private val recetaRepository: RecetaRepository,
    private val authRepository: AuthRepository,
) {
    operator fun invoke(): Flow<List<Receta>> {
        if (!authRepository.haySesion()) return flowOf(emptyList())
        return recetaRepository.observarMisRecetas().map { recetas ->
            recetas.filter { it.esPropia }
        }
    }
}
