package com.perezgomez.recetario.features.follow.data.datasources.local

import androidx.room.Entity
import androidx.room.Index

/**
 * Caché local en SQLite (Room) de cocineros seguidos por cada actor autenticado (`USER#<userId>`).
 * Solo se actualiza tras respuestas confirmadas del servidor (sin cola de escrituras offline).
 */
@Entity(
    tableName = "seguimientos_usuario",
    primaryKeys = ["actorKey", "autorId"],
    indices = [Index(value = ["actorKey"])],
)
data class SeguimientoEntity(
    val actorKey: String,
    val autorId: String,
    val autorNombre: String? = null,
    val siguiendoDesde: String = "",
    val seguidores: Int? = null,
    val actualizadoLocalEn: Long = System.currentTimeMillis(),
)
