package com.perezgomez.recetario.features.follow.data.datasources.remote

import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

/** Endpoints oficiales de seguimiento de cocineros publicados en `Api_Recetario/main`. */
interface FollowApiService {

    @POST("cocineros/{autorId}/seguir")
    suspend fun seguir(@Path("autorId") autorId: String): EstadoSeguimientoDto

    @DELETE("cocineros/{autorId}/seguir")
    suspend fun dejarDeSeguir(@Path("autorId") autorId: String): EstadoSeguimientoDto

    @GET("cocineros/{autorId}/seguimiento")
    suspend fun consultarSeguimiento(@Path("autorId") autorId: String): EstadoSeguimientoDto

    @GET("seguidos")
    suspend fun listarSeguidos(): SeguidosResponseDto
}
