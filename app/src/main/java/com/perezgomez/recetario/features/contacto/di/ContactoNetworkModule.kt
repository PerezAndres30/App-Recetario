package com.perezgomez.recetario.features.contacto.di

import com.perezgomez.recetario.features.contacto.data.datasources.remote.ContactoApiService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import retrofit2.Retrofit

@Module
@InstallIn(SingletonComponent::class)
object ContactoNetworkModule {

    @Provides
    @Singleton
    fun provideContactoApiService(retrofit: Retrofit): ContactoApiService {
        return retrofit.create(ContactoApiService::class.java)
    }
}
