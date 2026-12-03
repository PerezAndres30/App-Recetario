package com.perezgomez.recetario.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.perezgomez.recetario.features.recetas.data.datasources.local.RecetaDao
import com.perezgomez.recetario.features.recetas.data.datasources.local.RecetaEntity
import com.perezgomez.recetario.features.recetas.data.datasources.local.RecetaEstadoUsuarioEntity

@Database(
    entities = [
        RecetaEntity::class,
        RecetaEstadoUsuarioEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
@TypeConverters(RecetarioTypeConverters::class)
abstract class RecetarioDatabase : RoomDatabase() {
    abstract fun recetaDao(): RecetaDao

    companion object {
        const val NOMBRE_BD = "recetario.db"

        /** Migración conservadora v1 -> v2: agrega metadatos opcionales de autor sin perder la caché existente. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE recetas ADD COLUMN autorId TEXT")
                db.execSQL("ALTER TABLE recetas ADD COLUMN autorNombre TEXT")
            }
        }
    }
}
