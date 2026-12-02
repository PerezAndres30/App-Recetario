package com.perezgomez.recetario.features.follow.domain.usecases

import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.features.follow.domain.entities.EstadoSeguimiento
import com.perezgomez.recetario.features.follow.domain.repositories.FollowRepository
import com.perezgomez.recetario.util.FakeAuthRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FollowUseCasesTest {

    private lateinit var followRepository: StubFollowRepository
    private lateinit var authCocinero: FakeAuthRepository
    private lateinit var authVisitante: FakeAuthRepository

    @Before
    fun setUp() {
        followRepository = StubFollowRepository()
        authCocinero = FakeAuthRepository(Usuario("user-1", "Chef Carlos", "carlos@test.com"))
        authVisitante = FakeAuthRepository(null)
    }

    @Test
    fun seguirYDejarDeSeguir_cocineroAOtroAutor_actualizaFlujoReactivo() = runTest {
        val observar = ObservarEstadoSeguimientoUseCase(followRepository, authCocinero)
        val seguir = SeguirCocineroUseCase(followRepository, authCocinero)
        val dejarDeSeguir = DejarDeSeguirCocineroUseCase(followRepository, authCocinero)

        assertFalse(observar("chef-2").first().siguiendo)

        val resSeguir = seguir("chef-2", esRecetaPropia = false).getOrThrow()
        assertTrue(resSeguir.siguiendo)
        assertTrue(observar("chef-2").first().siguiendo)

        val resDejar = dejarDeSeguir("chef-2", esRecetaPropia = false).getOrThrow()
        assertFalse(resDejar.siguiendo)
        assertFalse(observar("chef-2").first().siguiendo)
    }

    @Test
    fun prevencionAutoseguimiento_porIdOPorEsRecetaPropia_bloqueaOperacion() = runTest {
        val seguir = SeguirCocineroUseCase(followRepository, authCocinero)
        val dejarDeSeguir = DejarDeSeguirCocineroUseCase(followRepository, authCocinero)

        val porMismoId = seguir("user-1", esRecetaPropia = false)
        assertTrue(porMismoId.isFailure)
        assertEquals("No puedes seguirte a ti mismo.", porMismoId.exceptionOrNull()?.message)

        val porBanderaPropia = seguir("chef-2", esRecetaPropia = true)
        assertTrue(porBanderaPropia.isFailure)
        assertEquals("No puedes seguirte a ti mismo.", porBanderaPropia.exceptionOrNull()?.message)

        val dejarPropio = dejarDeSeguir("user-1", esRecetaPropia = true)
        assertTrue(dejarPropio.isFailure)
        assertEquals(0, followRepository.llamadasSeguir)
        assertEquals(0, followRepository.llamadasDejarDeSeguir)
    }

    @Test
    fun restriccionVisitante_bloqueaSeguirYDejarDeSeguirYEmiteFalse() = runTest {
        val observar = ObservarEstadoSeguimientoUseCase(followRepository, authVisitante)
        val seguir = SeguirCocineroUseCase(followRepository, authVisitante)
        val dejarDeSeguir = DejarDeSeguirCocineroUseCase(followRepository, authVisitante)

        assertFalse(observar("chef-2").first().siguiendo)

        val resSeguir = seguir("chef-2")
        assertTrue(resSeguir.isFailure)
        assertEquals("Inicia sesión para seguir a otros cocineros.", resSeguir.exceptionOrNull()?.message)

        val resDejar = dejarDeSeguir("chef-2")
        assertTrue(resDejar.isFailure)
        assertEquals(0, followRepository.llamadasSeguir)
        assertEquals(0, followRepository.llamadasDejarDeSeguir)
    }

    @Test
    fun autorEnBlanco_retornaErrorSinInvocarRepositorio() = runTest {
        val seguir = SeguirCocineroUseCase(followRepository, authCocinero)
        val res = seguir("")
        assertTrue(res.isFailure)
        assertEquals(0, followRepository.llamadasSeguir)
    }

    private class StubFollowRepository : FollowRepository {
        private val seguidos = MutableStateFlow<Set<String>>(emptySet())
        var llamadasSeguir = 0
        var llamadasDejarDeSeguir = 0

        override fun observarEstadoSeguimiento(cocineroId: String): Flow<EstadoSeguimiento> =
            seguidos.map { EstadoSeguimiento(cocineroId = cocineroId, siguiendo = cocineroId in it, esSimulado = true) }

        override suspend fun seguir(cocineroId: String): Result<EstadoSeguimiento> {
            llamadasSeguir++
            seguidos.value = seguidos.value + cocineroId
            return Result.success(EstadoSeguimiento(cocineroId, siguiendo = true, esSimulado = true))
        }

        override suspend fun dejarDeSeguir(cocineroId: String): Result<EstadoSeguimiento> {
            llamadasDejarDeSeguir++
            seguidos.value = seguidos.value - cocineroId
            return Result.success(EstadoSeguimiento(cocineroId, siguiendo = false, esSimulado = true))
        }
    }
}
