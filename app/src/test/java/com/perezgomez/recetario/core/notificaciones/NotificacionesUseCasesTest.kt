package com.perezgomez.recetario.core.notificaciones

import com.perezgomez.recetario.core.notificaciones.domain.LikeNuevo
import com.perezgomez.recetario.core.notificaciones.domain.NotificacionesPrefs
import com.perezgomez.recetario.core.notificaciones.domain.NotificadorSistema
import com.perezgomez.recetario.core.notificaciones.domain.RecomendarRecetaUseCase
import com.perezgomez.recetario.core.notificaciones.domain.RevisarLikesNuevosUseCase
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import com.perezgomez.recetario.util.FakeAuthRepository
import com.perezgomez.recetario.util.FakeRecetaRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FakeNotificador : NotificadorSistema {
    val likes = mutableListOf<List<LikeNuevo>>()
    val recomendaciones = mutableListOf<Receta>()
    val nuevasRecetasPush = mutableListOf<Triple<String?, String, String>>()
    val likesPush = mutableListOf<Triple<String?, String, String>>()
    override fun avisarLikes(nuevos: List<LikeNuevo>) { likes.add(nuevos) }
    override fun avisarRecomendacion(receta: Receta) { recomendaciones.add(receta) }
    override fun avisarNuevaReceta(recetaId: String?, titulo: String, cuerpo: String) {
        nuevasRecetasPush.add(Triple(recetaId, titulo, cuerpo))
    }
    override fun avisarPushLike(recetaId: String?, titulo: String, cuerpo: String) {
        likesPush.add(Triple(recetaId, titulo, cuerpo))
    }
}

private class FakePrefs : NotificacionesPrefs {
    val likes = mutableMapOf<String, Map<String, Int>>()
    val reco = mutableMapOf<String, Set<String>>()
    val pushRecientes = mutableMapOf<String, Long>()
    override fun likesConocidos(userId: String) = likes[userId]
    override fun guardarLikesConocidos(userId: String, likes: Map<String, Int>) { this.likes[userId] = likes }
    override fun recomendadas(userId: String) = reco[userId].orEmpty()
    override fun guardarRecomendadas(userId: String, ids: Set<String>) { reco[userId] = ids }
    override fun yaNotificadoPushReciente(clave: String, ventanaMs: Long, ahoraMs: Long): Boolean {
        val ultimo = pushRecientes[clave] ?: return false
        return (ahoraMs - ultimo) in 0L..ventanaMs
    }
    override fun registrarPushReciente(clave: String, ahoraMs: Long) { pushRecientes[clave] = ahoraMs }
}

private fun receta(
    id: String,
    categoria: String = "comida",
    likes: Int = 0,
    propia: Boolean = false,
    favorito: Boolean = false,
    leDiLike: Boolean = false,
) = Receta(
    id = id, titulo = "Receta $id", categoria = categoria, tiempoMinutos = 10, porciones = 1,
    ingredientes = emptyList(), pasos = emptyList(),
    esPropia = propia, likesCount = likes, esFavorito = favorito, leDiLike = leDiLike,
)

class RevisarLikesNuevosUseCaseTest {
    private lateinit var repo: FakeRecetaRepository
    private lateinit var prefs: FakePrefs
    private lateinit var notificador: FakeNotificador

    private fun caso(auth: FakeAuthRepository = FakeAuthRepository()) =
        RevisarLikesNuevosUseCase(repo, auth, prefs, notificador)

    @Before
    fun setUp() {
        repo = FakeRecetaRepository()
        prefs = FakePrefs()
        notificador = FakeNotificador()
    }

    @Test
    fun primeraRevision_soloGuardaLineaBase_yNoAvisa() = runTest {
        repo.recetas += receta("a", likes = 5, propia = true)

        val r = caso()().getOrThrow()

        assertEquals(0, r)
        assertTrue(notificador.likes.isEmpty())
        assertEquals(mapOf("a" to 5), prefs.likes["user-1"])
    }

    @Test
    fun masLikes_avisaConLaDiferenciaYElTotal() = runTest {
        prefs.likes["user-1"] = mapOf("a" to 2)
        repo.recetas += receta("a", likes = 5, propia = true)

        caso()()

        assertEquals(listOf(listOf(LikeNuevo("a", "Receta a", nuevos = 3, total = 5))), notificador.likes)
        assertEquals(mapOf("a" to 5), prefs.likes["user-1"])
    }

    @Test
    fun mismosLikes_noAvisa() = runTest {
        prefs.likes["user-1"] = mapOf("a" to 2)
        repo.recetas += receta("a", likes = 2, propia = true)

        caso()()

        assertTrue(notificador.likes.isEmpty())
    }

    @Test
    fun menosLikes_noAvisa_pero_actualizaLaLineaBase() = runTest {
        prefs.likes["user-1"] = mapOf("a" to 4)
        repo.recetas += receta("a", likes = 3, propia = true)

        caso()()

        assertTrue(notificador.likes.isEmpty())
        assertEquals(mapOf("a" to 3), prefs.likes["user-1"])
    }

    @Test
    fun recetaNuevaConLikes_avisaTodosSusLikes() = runTest {
        prefs.likes["user-1"] = mapOf("a" to 1)
        repo.recetas += receta("a", likes = 1, propia = true)
        repo.recetas += receta("b", likes = 2, propia = true)

        caso()()

        assertEquals(1, notificador.likes.size)
        assertEquals(listOf(LikeNuevo("b", "Receta b", 2, 2)), notificador.likes[0])
    }

    @Test
    fun recetasAjenas_seIgnoran() = runTest {
        prefs.likes["user-1"] = mapOf("a" to 0)
        repo.recetas += receta("a", likes = 9, propia = false)

        caso()()

        assertTrue(notificador.likes.isEmpty())
    }

    @Test
    fun sinSesion_noConsultaLaApi() = runTest {
        val r = caso(FakeAuthRepository(null))().getOrThrow()

        assertEquals(0, r)
        assertEquals(0, repo.llamadasListar)
    }

    @Test
    fun siFallaLaRed_noCambiaLaLineaBase() = runTest {
        prefs.likes["user-1"] = mapOf("a" to 1)
        repo.recetas += receta("a", likes = 9, propia = true)
        repo.deberiaFallar = true

        val r = caso()()

        assertTrue(r.isFailure)
        assertEquals(mapOf("a" to 1), prefs.likes["user-1"])
        assertTrue(notificador.likes.isEmpty())
    }

    @Test
    fun cadaUsuarioTieneSuPropiaLineaBase() = runTest {
        prefs.likes["otro-usuario"] = mapOf("a" to 0)
        repo.recetas += receta("a", likes = 7, propia = true)

        caso()()

        // user-1 nunca había sido revisado: solo línea base, aunque otro usuario tenga datos.
        assertTrue(notificador.likes.isEmpty())
    }
}

class RecomendarRecetaUseCaseTest {
    private lateinit var repo: FakeRecetaRepository
    private lateinit var prefs: FakePrefs
    private lateinit var notificador: FakeNotificador

    private fun caso(auth: FakeAuthRepository = FakeAuthRepository()) =
        RecomendarRecetaUseCase(repo, auth, prefs, notificador)

    @Before
    fun setUp() {
        repo = FakeRecetaRepository()
        prefs = FakePrefs()
        notificador = FakeNotificador()
    }

    @Test
    fun recomiendaDeLaCategoriaConMasFavoritos_conMasLikes() = runTest {
        repo.recetas += receta("f1", "postre", favorito = true)
        repo.recetas += receta("f2", "postre", favorito = true)
        repo.recetas += receta("f3", "cena", favorito = true)
        repo.recetas += receta("p1", "postre", likes = 3)
        repo.recetas += receta("p2", "postre", likes = 8)
        repo.recetas += receta("c1", "cena", likes = 50)

        val enviada = caso()().getOrThrow()

        assertTrue(enviada)
        assertEquals("p2", notificador.recomendaciones.single().id)
        assertEquals(setOf("p2"), prefs.reco["user-1"])
    }

    @Test
    fun tambienCuentanLasRecetasConLike() = runTest {
        repo.recetas += receta("l1", "bebida", leDiLike = true)
        repo.recetas += receta("b1", "bebida", likes = 1)

        caso()()

        assertEquals("b1", notificador.recomendaciones.single().id)
    }

    @Test
    fun noRecomiendaRecetasPropiasNiYaFavoritasNiYaRecomendadas() = runTest {
        repo.recetas += receta("f1", "postre", favorito = true)
        repo.recetas += receta("mia", "postre", propia = true, likes = 99)
        repo.recetas += receta("ya", "postre", likes = 50)
        repo.recetas += receta("ok", "postre", likes = 1)
        prefs.reco["user-1"] = setOf("ya")

        caso()()

        assertEquals("ok", notificador.recomendaciones.single().id)
    }

    @Test
    fun siLaCategoriaNoTieneCandidatas_pasaALaSiguiente() = runTest {
        repo.recetas += receta("f1", "postre", favorito = true)
        repo.recetas += receta("f2", "postre", favorito = true)
        repo.recetas += receta("f3", "cena", favorito = true)
        repo.recetas += receta("c1", "cena", likes = 2)

        caso()()

        assertEquals("c1", notificador.recomendaciones.single().id)
    }

    @Test
    fun sinGustos_noRecomienda() = runTest {
        repo.recetas += receta("x", "postre", likes = 5)

        val enviada = caso()().getOrThrow()

        assertEquals(false, enviada)
        assertTrue(notificador.recomendaciones.isEmpty())
    }

    @Test
    fun cuandoYaSeRecomendoTodo_empiezaOtraVuelta() = runTest {
        repo.recetas += receta("f1", "postre", favorito = true)
        repo.recetas += receta("p1", "postre", likes = 1)
        prefs.reco["user-1"] = setOf("p1")

        caso()()

        assertEquals("p1", notificador.recomendaciones.single().id)
        assertEquals(setOf("p1"), prefs.reco["user-1"])
    }

    @Test
    fun sinSesion_noHaceNada() = runTest {
        val enviada = caso(FakeAuthRepository(null))().getOrThrow()

        assertEquals(false, enviada)
        assertEquals(0, repo.llamadasListar)
    }

    @Test
    fun siFallaElCatalogo_devuelveError() = runTest {
        repo.deberiaFallar = true
        assertTrue(caso()().isFailure)
    }

    @Test
    fun elegirRecomendacion_desempataCategoriasPorNombre() {
        val gustos = listOf(receta("g1", "cena"), receta("g2", "bebida"))
        val catalogo = listOf(receta("a", "cena", likes = 1), receta("b", "bebida", likes = 1))

        val r = RecomendarRecetaUseCase.elegirRecomendacion(gustos, catalogo, emptySet())

        assertNotNull(r)
        assertEquals("b", r!!.id) // "bebida" < "cena"
        assertNull(RecomendarRecetaUseCase.elegirRecomendacion(emptyList(), catalogo, emptySet()))
    }
}
