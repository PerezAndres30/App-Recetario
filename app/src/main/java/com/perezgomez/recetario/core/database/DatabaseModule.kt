package com.perezgomez.recetario.core.database

import android.content.Context
import androidx.room.Room
import com.perezgomez.recetario.features.follow.data.datasources.local.SeguimientoDao
import com.perezgomez.recetario.features.recetas.data.datasources.local.RecetaDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideRecetarioDatabase(
        @ApplicationContext context: Context,
    ): RecetarioDatabase = Room.databaseBuilder(
        context,
        RecetarioDatabase::class.java,
        RecetarioDatabase.NOMBRE_BD,
    )
        .addMigrations(RecetarioDatabase.MIGRATION_1_2, RecetarioDatabase.MIGRATION_2_3)
        .fallbackToDestructiveMigration()
        .build()

    @Provides
    @Singleton
    fun provideRecetaDao(database: RecetarioDatabase): RecetaDao = database.recetaDao()

    @Provides
    @Singleton
    fun provideSeguimientoDao(database: RecetarioDatabase): SeguimientoDao = database.seguimientoDao()
}
