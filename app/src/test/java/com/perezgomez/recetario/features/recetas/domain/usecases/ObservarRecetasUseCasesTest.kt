package com.perezgomez.recetario.features.recetas.domain.usecases

import com.perezgomez.recetario.features.auth.domain.entities.Usuario
import com.perezgomez.recetario.features.recetas.domain.entities.Ingrediente
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.util.FakeAuthRepository
import com.perezgomez.recetario.util.FakeRecetaRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ObservarRecetasUseCasesTest {

    private lateinit var recetaRepository: FakeRecetaRepository

    private val recetaPublica = Receta(
        id = "pub-1",
        titulo = "Enchiladas Verdes",
        categoria = "comida",
        tiempoMinutos = 30,
        porciones = 4,
        ingredientes = listOf(Ingrediente("Tortilla", "12", "piezas")),
        pasos = listOf("Freír tortillas y bañar en salsa verde."),
        esPropia = false,
        esFavorito = true,
    )

    private val recetaPropia = Receta(
        id = "mia-1",
        titulo = "Atole de Guayaba",
        categoria = "bebida",
        tiempoMinutos = 20,
        porciones = 4,
        ingredientes = listOf(Ingrediente("Guayaba", "6", "piezas")),
        pasos = listOf("Licuar guayabas y hervir con masa."),
        esPropia = true,
        esFavorito = false,
    )

    @Before
    fun setUp() {
        recetaRepository = FakeRecetaRepository()
        recetaRepository.sembrarCache(recetaPublica, recetaPropia)
        recetaRepository.recetas.addAll(listOf(recetaPublica, recetaPropia))
    }

    @Test
    fun observarCatalogo_devuelveTodasLasRecetasCacheadas() = runTest {
        val useCase = ObservarCatalogoRecetasUseCase(recetaRepository)
        val resultado = useCase().first()
        assertEquals(listOf("pub-1", "mia-1"), resultado.map { it.id })
    }

    @Test
    fun observarMisRecetas_sinSesionDevuelveVacio_conSesionSoloPropias() = runTest {
        val visitante = ObservarMisRecetasUseCase(recetaRepository, FakeAuthRepository(null))
        assertTrue(visitante().first().isEmpty())

        val cocinero = ObservarMisRecetasUseCase(
            recetaRepository,
            FakeAuthRepository(Usuario("u1", "Ana", "ana@test.com")),
        )
        assertEquals(listOf("mia-1"), cocinero().first().map { it.id })
    }

    @Test
    fun observarFavoritos_sinSesionDevuelveVacio_conSesionSoloFavoritos() = runTest {
        val visitante = ObservarFavoritosUseCase(recetaRepository, FakeAuthRepository(null))
        assertTrue(visitante().first().isEmpty())

        val cocinero = ObservarFavoritosUseCase(
            recetaRepository,
            FakeAuthRepository(Usuario("u1", "Ana", "ana@test.com")),
        )
        assertEquals(listOf("pub-1"), cocinero().first().map { it.id })
    }

    @Test
    fun observarDetalle_devuelveRecetaConIngredientesYPasos() = runTest {
        val useCase = ObservarDetalleRecetaUseCase(recetaRepository)
        val detalle = useCase("pub-1").first()
        assertEquals("Enchiladas Verdes", detalle?.titulo)
        assertEquals(1, detalle?.ingredientes?.size)
        assertEquals(1, detalle?.pasos?.size)
    }

    @Test
    fun alternarLike_delegaCorrectamenteDarYQuitarLike() = runTest {
        val useCase = AlternarLikeRecetaUseCase(recetaRepository)

        val like = useCase("pub-1", darLike = true).getOrThrow()
        assertTrue(like.leDiLike)
        assertEquals(1, like.likesCount)
        assertEquals(1, recetaRepository.llamadasDarLike)

        val unlike = useCase("pub-1", darLike = false).getOrThrow()
        assertEquals(false, unlike.leDiLike)
        assertEquals(0, unlike.likesCount)
        assertEquals(1, recetaRepository.llamadasQuitarLike)
    }
}
