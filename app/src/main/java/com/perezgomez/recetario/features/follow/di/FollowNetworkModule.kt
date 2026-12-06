package com.perezgomez.recetario.features.follow.di

import com.perezgomez.recetario.features.follow.data.datasources.remote.FollowApiService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import retrofit2.Retrofit

@Module
@InstallIn(SingletonComponent::class)
object FollowNetworkModule {

    @Provides
    @Singleton
    fun provideFollowApiService(retrofit: Retrofit): FollowApiService =
        retrofit.create(FollowApiService::class.java)
}
