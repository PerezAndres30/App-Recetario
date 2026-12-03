package com.perezgomez.recetario.features.recetas.data.datasources.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/** Representación persistible en Room de un ingrediente con su cantidad y unidad. */
@Serializable
data class IngredienteLocal(
    val nombre: String,
    val cantidad: String = "",
    val unidad: String = "",
)

/**
 * Datos compartidos/públicos de una receta cacheados localmente en SQLite (Room).
 * La información privada dependiente de cada usuario (propiedad, favoritos, me gusta)
 * se almacena por separado en [RecetaEstadoUsuarioEntity] particionada por [actorKey].
 */
@Entity(tableName = "recetas")
data class RecetaEntity(
    @PrimaryKey val id: String,
    val titulo: String,
    val descripcion: String,
    val categoria: String,
    val tiempoMinutos: Int,
    val porciones: Int,
    val ingredientes: List<IngredienteLocal>,
    val pasos: List<String>,
    val creadaEn: String,
    val actualizadaEn: String,
    val imagenUrl: String?,
    val imagenPublicId: String?,
    val likesCount: Int,
    val enCatalogoPublico: Boolean,
    val actualizadoLocalEn: Long,
    val autorId: String? = null,
    val autorNombre: String? = null,
)

/**
 * Estado privado por actor ([actorKey]: "USER#<userId>" para cocineros autenticados o "ANON" para visitante).
 * Garantiza aislamiento estricto de recetas propias, favoritos y me gusta entre cuentas distintas
 * y al alternar entre Cocinero y Visitante.
 */
@Entity(
    tableName = "receta_estado_usuario",
    primaryKeys = ["actorKey", "recetaId"],
    foreignKeys = [
        ForeignKey(
            entity = RecetaEntity::class,
            parentColumns = ["id"],
            childColumns = ["recetaId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["recetaId"]),
        Index(value = ["actorKey", "esPropia", "enMisRecetas"]),
        Index(value = ["actorKey", "esFavorito", "enFavoritos"]),
    ],
)
data class RecetaEstadoUsuarioEntity(
    val actorKey: String,
    val recetaId: String,
    val esPropia: Boolean,
    val esFavorito: Boolean,
    val leDiLike: Boolean,
    val favorita: Boolean,
    val enMisRecetas: Boolean,
    val enFavoritos: Boolean,
    val siguiendoAutor: Boolean = false,
)

/** Proyección resultante de unir [RecetaEntity] con el estado privado del actor activo. */
data class RecetaConEstadoRow(
    @Embedded val receta: RecetaEntity,
    val esPropia: Boolean?,
    val esFavorito: Boolean?,
    val leDiLike: Boolean?,
    val favorita: Boolean?,
    val siguiendoAutor: Boolean? = null,
)
