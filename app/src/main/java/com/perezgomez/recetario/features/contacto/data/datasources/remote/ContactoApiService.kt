package com.perezgomez.recetario.features.contacto.data.datasources.remote

import retrofit2.http.Body
import retrofit2.http.POST

interface ContactoApiService {
    @POST("contact")
    suspend fun enviarMensaje(
        @Body body: ContactoRequestDto,
    ): ContactoResponseDto
}
