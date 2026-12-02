package com.perezgomez.recetario.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.perezgomez.recetario.features.recetas.data.datasources.local.RecetaDao
import com.perezgomez.recetario.features.recetas.data.datasources.local.RecetaEntity
import com.perezgomez.recetario.features.recetas.data.datasources.local.RecetaEstadoUsuarioEntity

@Database(
    entities = [
        RecetaEntity::class,
        RecetaEstadoUsuarioEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
@TypeConverters(RecetarioTypeConverters::class)
abstract class RecetarioDatabase : RoomDatabase() {
    abstract fun recetaDao(): RecetaDao

    companion object {
        const val NOMBRE_BD = "recetario.db"
    }
}
