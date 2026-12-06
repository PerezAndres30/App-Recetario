package com.perezgomez.recetario.features.auth.domain.entities

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RolUsuarioTest {

    @Test
    fun fromRaw_mapeaDosRolesDiferenciados() {
        val cocinero = RolUsuario.fromRaw("COCINERO")
        val explorador = RolUsuario.fromRaw("EXPLORADOR")
        val lector = RolUsuario.fromRaw("lector")

        assertEquals(RolUsuario.COCINERO, cocinero)
        assertTrue(cocinero.puedeGestionarRecetas)
        assertTrue(cocinero.puedeSeguirCocineros)
        assertTrue(cocinero.puedeRecibirNotificacionesSeguimiento)

        assertEquals(RolUsuario.EXPLORADOR, explorador)
        assertFalse(explorador.puedeGestionarRecetas)
        assertTrue(explorador.puedeSeguirCocineros)
        assertTrue(explorador.puedeRecibirNotificacionesSeguimiento)

        assertEquals(RolUsuario.EXPLORADOR, lector)
    }

    @Test
    fun fromRaw_nuloOVacio_conservaCocineroPorCompatibilidad() {
        assertEquals(RolUsuario.COCINERO, RolUsuario.fromRaw(null))
        assertEquals(RolUsuario.COCINERO, RolUsuario.fromRaw(""))
        assertEquals(RolUsuario.COCINERO, RolUsuario.fromRaw("   "))
    }

    @Test
    fun fromRaw_valorDesconocidoOLegacyNoConcedePermisosDeCocinero() {
        assertEquals(RolUsuario.EXPLORADOR, RolUsuario.fromRaw("VISITANTE"))
        assertEquals(RolUsuario.EXPLORADOR, RolUsuario.fromRaw("GUEST"))
        assertEquals(RolUsuario.EXPLORADOR, RolUsuario.fromRaw("ROL_DESCONOCIDO"))
        assertFalse(RolUsuario.fromRaw("ROL_DESCONOCIDO").puedeGestionarRecetas)
    }
}
