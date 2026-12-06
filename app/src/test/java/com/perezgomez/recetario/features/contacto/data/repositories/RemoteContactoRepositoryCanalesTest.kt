package com.perezgomez.recetario.features.contacto.data.repositories

import com.perezgomez.recetario.core.network.ApiCaller
import com.perezgomez.recetario.features.contacto.data.datasources.remote.ContactoApiService
import com.perezgomez.recetario.features.contacto.domain.entities.AccionIntentContacto
import com.perezgomez.recetario.features.contacto.domain.entities.CanalContactoDirecto
import com.perezgomez.recetario.features.contacto.domain.usecases.PrepararAccionContactoDirectoUseCase
import java.lang.reflect.Proxy
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class RemoteContactoRepositoryCanalesTest {

    // Los canales no usan la red: basta una implementación vacía del servicio.
    private val apiSinUso = Proxy.newProxyInstance(
        ContactoApiService::class.java.classLoader,
        arrayOf(ContactoApiService::class.java),
    ) { _, _, _ -> error("No debe llamarse a la red al leer los canales") } as ContactoApiService

    private val repo = RemoteContactoRepository(apiSinUso, ApiCaller(Json))
    private val prepararAccion = PrepararAccionContactoDirectoUseCase(repo)

    @Test
    fun canalesOficiales_estanConfigurados() {
        val canales = repo.obtenerCanalesContacto()
        assertEquals("alexperez071130@gmail.com", canales.correoSoporte)
        assertEquals("+529625996018", canales.telefonoSoporte)
        assertEquals("+529681176457", canales.whatsappSoporte)
    }

    @Test
    fun cadaCanal_construyeSuAccion() {
        val correo = prepararAccion(CanalContactoDirecto.CORREO).getOrThrow() as AccionIntentContacto.Correo
        assertEquals("alexperez071130@gmail.com", correo.destinatario)
        val tel = prepararAccion(CanalContactoDirecto.TELEFONO).getOrThrow() as AccionIntentContacto.Telefono
        assertEquals("+529625996018", tel.numero)
        val wa = prepararAccion(CanalContactoDirecto.WHATSAPP).getOrThrow() as AccionIntentContacto.WhatsApp
        assertEquals("529681176457", wa.numeroE164SinMas)
    }
}
