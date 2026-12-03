package com.perezgomez.recetario.features.follow.data.datasources.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface SeguimientoDao {

    @Query("SELECT * FROM seguimientos_usuario WHERE actorKey = :actorKey AND autorId = :autorId LIMIT 1")
    fun observarSeguimiento(actorKey: String, autorId: String): Flow<SeguimientoEntity?>

    @Query("SELECT * FROM seguimientos_usuario WHERE actorKey = :actorKey ORDER BY siguiendoDesde DESC, autorId ASC")
    fun observarSeguidos(actorKey: String): Flow<List<SeguimientoEntity>>

    @Query("SELECT * FROM seguimientos_usuario WHERE actorKey = :actorKey AND autorId = :autorId LIMIT 1")
    suspend fun obtenerSeguimiento(actorKey: String, autorId: String): SeguimientoEntity?

    @Upsert
    suspend fun upsert(item: SeguimientoEntity)

    @Upsert
    suspend fun upsertTodos(items: List<SeguimientoEntity>)

    @Query("DELETE FROM seguimientos_usuario WHERE actorKey = :actorKey AND autorId = :autorId")
    suspend fun eliminar(actorKey: String, autorId: String)

    @Query("DELETE FROM seguimientos_usuario WHERE actorKey = :actorKey")
    suspend fun eliminarDeActor(actorKey: String)

    @Transaction
    suspend fun reemplazarSeguidos(actorKey: String, items: List<SeguimientoEntity>) {
        eliminarDeActor(actorKey)
        if (items.isNotEmpty()) {
            upsertTodos(items)
        }
    }
}
