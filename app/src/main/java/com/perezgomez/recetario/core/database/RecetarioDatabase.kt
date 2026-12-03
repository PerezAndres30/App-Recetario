package com.perezgomez.recetario.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.perezgomez.recetario.features.follow.data.datasources.local.SeguimientoDao
import com.perezgomez.recetario.features.follow.data.datasources.local.SeguimientoEntity
import com.perezgomez.recetario.features.recetas.data.datasources.local.RecetaDao
import com.perezgomez.recetario.features.recetas.data.datasources.local.RecetaEntity
import com.perezgomez.recetario.features.recetas.data.datasources.local.RecetaEstadoUsuarioEntity

@Database(
    entities = [
        RecetaEntity::class,
        RecetaEstadoUsuarioEntity::class,
        SeguimientoEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
@TypeConverters(RecetarioTypeConverters::class)
abstract class RecetarioDatabase : RoomDatabase() {
    abstract fun recetaDao(): RecetaDao
    abstract fun seguimientoDao(): SeguimientoDao

    companion object {
        const val NOMBRE_BD = "recetario.db"

        /** Migración conservadora v1 -> v2: agrega metadatos opcionales de autor sin perder la caché existente. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE recetas ADD COLUMN autorId TEXT")
                db.execSQL("ALTER TABLE recetas ADD COLUMN autorNombre TEXT")
            }
        }

        /** Migración conservadora v2 -> v3: agrega siguiendoAutor por usuario y tabla seguimientos_usuario. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE receta_estado_usuario ADD COLUMN siguiendoAutor INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `seguimientos_usuario` (
                        `actorKey` TEXT NOT NULL,
                        `autorId` TEXT NOT NULL,
                        `autorNombre` TEXT,
                        `siguiendoDesde` TEXT NOT NULL,
                        `seguidores` INTEGER,
                        `actualizadoLocalEn` INTEGER NOT NULL,
                        PRIMARY KEY(`actorKey`, `autorId`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_seguimientos_usuario_actorKey` ON `seguimientos_usuario` (`actorKey`)",
                )
            }
        }
    }
}
