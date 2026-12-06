package com.perezgomez.recetario.core.notificaciones.di

import com.perezgomez.recetario.core.notificaciones.data.fcm.DispositivoFcmApiService
import com.perezgomez.recetario.core.notificaciones.data.fcm.FirebaseTokenProvider
import com.perezgomez.recetario.core.notificaciones.data.fcm.RemoteDispositivoFcmRepository
import com.perezgomez.recetario.core.notificaciones.data.fcm.SharedPrefsFcmTokenStorage
import com.perezgomez.recetario.core.notificaciones.domain.fcm.DispositivoFcmRepository
import com.perezgomez.recetario.core.notificaciones.domain.fcm.FcmTokenProvider
import com.perezgomez.recetario.core.notificaciones.domain.fcm.FcmTokenStorage
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import retrofit2.Retrofit

@Module
@InstallIn(SingletonComponent::class)
object FcmNetworkModule {

    @Provides
    @Singleton
    fun provideDispositivoFcmApiService(retrofit: Retrofit): DispositivoFcmApiService =
        retrofit.create(DispositivoFcmApiService::class.java)
}

@Module
@InstallIn(SingletonComponent::class)
abstract class FcmModule {

    @Binds
    @Singleton
    abstract fun bindFcmTokenProvider(impl: FirebaseTokenProvider): FcmTokenProvider

    @Binds
    @Singleton
    abstract fun bindFcmTokenStorage(impl: SharedPrefsFcmTokenStorage): FcmTokenStorage

    @Binds
    @Singleton
    abstract fun bindDispositivoFcmRepository(impl: RemoteDispositivoFcmRepository): DispositivoFcmRepository
}
