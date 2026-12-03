package com.perezgomez.recetario.features.follow.data.repositories

import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.util.FakeSessionStorage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SimulatedFollowRepositoryTest {

    @Test
    fun modoDemo_permiteSeguirYDejarDeSeguir_marcandoEsSimuladoTrueYAislandoPorUsuario() = runTest {
        val session = FakeSessionStorage(
            tokenActual = "jwt-ana",
            usuarioActual = Usuario("u-ana", "Ana", "ana@test.com"),
        )
        val repo = SimulatedFollowRepository(sessionStorage = session, habilitadoParaDemo = true)

        assertFalse(repo.observarEstadoSeguimiento("chef-sofia").first().siguiendo)

        val seguir = repo.seguir("chef-sofia").getOrThrow()
        assertTrue(seguir.siguiendo)
        assertTrue(seguir.esSimulado)
        assertTrue(repo.observarEstadoSeguimiento("chef-sofia").first().siguiendo)

        // Otro usuario autenticado NO hereda los seguimientos de Ana
        session.guardarSesion("jwt-luis", Usuario("u-luis", "Luis", "luis@test.com"))
        assertFalse(repo.observarEstadoSeguimiento("chef-sofia").first().siguiendo)

        // Ana vuelve y deja de seguir
        session.guardarSesion("jwt-ana", Usuario("u-ana", "Ana", "ana@test.com"))
        assertTrue(repo.observarEstadoSeguimiento("chef-sofia").first().siguiendo)
        val dejar = repo.dejarDeSeguir("chef-sofia").getOrThrow()
        assertFalse(dejar.siguiendo)
        assertTrue(dejar.esSimulado)
        assertFalse(repo.observarEstadoSeguimiento("chef-sofia").first().siguiendo)
    }

    @Test
    fun modoProduccionDeshabilitado_bloqueaOperacionesFicticias() = runTest {
        val session = FakeSessionStorage(
            tokenActual = "jwt-ana",
            usuarioActual = Usuario("u-ana", "Ana", "ana@test.com"),
        )
        val repoProduccion = SimulatedFollowRepository(sessionStorage = session, habilitadoParaDemo = false)

        val resultado = repoProduccion.seguir("chef-sofia")
        assertTrue(resultado.isFailure)
        assertEquals(
            "El seguimiento de cocineros aún no está disponible en el servidor.",
            resultado.exceptionOrNull()?.message,
        )
        assertFalse(repoProduccion.observarEstadoSeguimiento("chef-sofia").first().siguiendo)
    }

    @Test
    fun impideAutoseguimientoYAccesoSinSesion() = runTest {
        val session = FakeSessionStorage(
            tokenActual = "jwt-ana",
            usuarioActual = Usuario("u-ana", "Ana", "ana@test.com"),
        )
        val repo = SimulatedFollowRepository(sessionStorage = session, habilitadoParaDemo = true)

        assertTrue(repo.seguir("u-ana").isFailure)

        session.limpiar()
        assertTrue(repo.seguir("chef-sofia").isFailure)
        assertFalse(repo.observarEstadoSeguimiento("chef-sofia").first().siguiendo)
    }
}
