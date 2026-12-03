package com.perezgomez.recetario.features.recetas.domain.repositories

import com.perezgomez.recetario.features.recetas.domain.entities.CambioImagen
import com.perezgomez.recetario.features.recetas.domain.entities.EventoSocialReceta
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.features.recetas.domain.entities.ResultadoLike
import kotlinx.coroutines.flow.Flow

interface RecetaRepository {
    val eventosSociales: Flow<EventoSocialReceta>

    /** Flujo reactivo (SSOT Room) del catálogo público para el actor activo (Visitante o Cocinero). */
    fun observarCatalogo(): Flow<List<Receta>>

    /** Flujo reactivo (SSOT Room) de las recetas propias del usuario autenticado (vacío si es Visitante). */
    fun observarMisRecetas(): Flow<List<Receta>>

    /** Flujo reactivo (SSOT Room) de los favoritos privados del usuario autenticado (vacío si es Visitante). */
    fun observarFavoritos(): Flow<List<Receta>>

    /** Flujo reactivo (SSOT Room) de una receta individual con ingredientes, cantidades y pasos. */
    fun observarReceta(id: String): Flow<Receta?>

    /** [soloMias] = true pide solo las recetas del usuario autenticado (requiere sesión) y sincroniza Room. */
    suspend fun listar(soloMias: Boolean = false): Result<List<Receta>>
    suspend fun obtener(id: String): Result<Receta>

    /** Crea la receta sin foto en la API y, tras confirmar éxito, actualiza Room. */
    suspend fun crear(receta: Receta): Result<Receta>
    suspend fun actualizar(receta: Receta, imagen: CambioImagen = CambioImagen.Mantener): Result<Receta>
    suspend fun eliminar(id: String): Result<Unit>

    suspend fun listarFavoritos(): Result<List<Receta>>
    suspend fun darLike(recetaId: String): Result<ResultadoLike>
    suspend fun quitarLike(recetaId: String): Result<ResultadoLike>
    suspend fun guardarFavorito(recetaId: String): Result<Boolean>
    suspend fun quitarFavorito(recetaId: String): Result<Boolean>
}
