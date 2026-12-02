package com.perezgomez.recetario

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.perezgomez.recetario.core.database.RecetarioDatabase
import com.perezgomez.recetario.features.recetas.data.datasources.local.RecetaDao
import com.perezgomez.recetario.features.recetas.data.datasources.local.toDomain
import com.perezgomez.recetario.features.recetas.data.datasources.local.toDomainList
import com.perezgomez.recetario.features.recetas.data.datasources.local.toEntity
import com.perezgomez.recetario.features.recetas.data.datasources.local.toEstadoUsuarioEntity
import com.perezgomez.recetario.features.recetas.domain.entities.Ingrediente
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Pruebas instrumentadas reales contra SQLite (Room en memoria en el emulador Android):
 * validan persistencia completa de ingredientes/cantidades/pasos, aislamiento privado
 * por actor, actualizaciones confirmadas y eliminación en cascada.
 */
@RunWith(AndroidJUnit4::class)
class RecetarioDatabaseRoomTest {

    private lateinit var database: RecetarioDatabase
    private lateinit var dao: RecetaDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            RecetarioDatabase::class.java,
        )
            .allowMainThreadQueries()
            .build()
        dao = database.recetaDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun recetaEjemplo(
        id: String,
        titulo: String,
        esPropia: Boolean = false,
        esFavorito: Boolean = false,
        leDiLike: Boolean = false,
        likesCount: Int = 3,
        actualizadaEn: String = "2026-12-01T12:00:00Z",
    ) = Receta(
        id = id,
        titulo = titulo,
        descripcion = "Descripción editorial de $titulo",
        categoria = "comida",
        tiempoMinutos = 45,
        porciones = 4,
        ingredientes = listOf(
            Ingrediente("Masa de maíz", "500", "g"),
            Ingrediente("Quesillo deshebrado", "200", "g"),
            Ingrediente("Epazote fresco", "1", "rama"),
        ),
        pasos = listOf(
            "Amasar la masa con agua tibia y una pizca de sal.",
            "Formar las quesadillas y rellenar con quesillo y epazote.",
            "Cocinar en comal caliente hasta dorar ligeramente.",
        ),
        creadaEn = "2026-11-30T09:00:00Z",
        actualizadaEn = actualizadaEn,
        esPropia = esPropia,
        esFavorito = esFavorito,
        leDiLike = leDiLike,
        likesCount = likesCount,
        imagenUrl = "https://res.cloudinary.com/demo/image/upload/v1/$id.jpg",
    )

    @Test
    fun test01_persistenciaCompletaDeIngredientesCantidadesYPasos() = runBlocking {
        val original = recetaEjemplo("r-1", "Quesadillas de Comal", esPropia = true, esFavorito = true)
        dao.reemplazarCatalogo(
            actorKey = "USER#ana",
            recetas = listOf(original.toEntity(enCatalogoPublico = true)),
            estados = listOf(original.toEstadoUsuarioEntity(actorKey = "USER#ana")),
        )

        val detalle = dao.observarPorId("r-1", "USER#ana").first()?.toDomain()
        assertNotNull(detalle)
        assertEquals("Quesadillas de Comal", detalle!!.titulo)
        assertEquals(3, detalle.ingredientes.size)
        assertEquals(Ingrediente("Masa de maíz", "500", "g"), detalle.ingredientes[0])
        assertEquals(Ingrediente("Quesillo deshebrado", "200", "g"), detalle.ingredientes[1])
        assertEquals(Ingrediente("Epazote fresco", "1", "rama"), detalle.ingredientes[2])
        assertEquals(3, detalle.pasos.size)
        assertEquals("Cocinar en comal caliente hasta dorar ligeramente.", detalle.pasos[2])
    }

    @Test
    fun test02_separacionPrivadaPorUsuario_sinFugaEntreCuentasYVisitante() = runBlocking {
        val recetaAna = recetaEjemplo(
            id = "r-ana",
            titulo = "Pozole Rojo de Ana",
            esPropia = true,
            esFavorito = true,
            leDiLike = true,
            likesCount = 11,
        )
        dao.reemplazarCatalogo(
            actorKey = "USER#ana",
            recetas = listOf(recetaAna.toEntity(enCatalogoPublico = true)),
            estados = listOf(recetaAna.toEstadoUsuarioEntity(actorKey = "USER#ana")),
        )

        // Ana ve su receta en Explorar, Mis recetas y Favoritos
        assertEquals(listOf("r-ana"), dao.observarMisRecetas("USER#ana").first().toDomainList().map { it.id })
        assertEquals(listOf("r-ana"), dao.observarFavoritos("USER#ana").first().toDomainList().map { it.id })

        // Luis ve el catálogo público pero NO ve propiedad, favorito ni like de Ana
        val catalogoLuis = dao.observarCatalogo("USER#luis").first().toDomainList()
        assertEquals(1, catalogoLuis.size)
        assertEquals(11, catalogoLuis[0].likesCount)
        assertFalse(catalogoLuis[0].esPropia)
        assertFalse(catalogoLuis[0].esFavorito)
        assertFalse(catalogoLuis[0].leDiLike)
        assertTrue(dao.observarMisRecetas("USER#luis").first().isEmpty())
        assertTrue(dao.observarFavoritos("USER#luis").first().isEmpty())

        // Visitante (ANON) tampoco hereda ningún estado privado
        val catalogoVisitante = dao.observarCatalogo("ANON").first().toDomainList()
        assertEquals(1, catalogoVisitante.size)
        assertFalse(catalogoVisitante[0].esPropia)
        assertFalse(catalogoVisitante[0].esFavorito)
        assertFalse(catalogoVisitante[0].leDiLike)
        assertTrue(dao.observarFavoritos("ANON").first().isEmpty())
    }

    @Test
    fun test03_actualizacionConfirmadaDeLikeFavoritoYEliminacionEnCascada() = runBlocking {
        val r = recetaEjemplo("r-social", "Tamales Oaxaqueños", esPropia = true, esFavorito = false, leDiLike = false, likesCount = 4)
        dao.guardarRecetaIndividual(
            receta = r.toEntity(enCatalogoPublico = true),
            estado = r.toEstadoUsuarioEntity(actorKey = "USER#ana"),
        )

        dao.actualizarLike("r-social", "USER#ana", likesCount = 5, leDiLike = true)
        dao.actualizarFavorito("r-social", "USER#ana", esFavorito = true)

        val actualizada = dao.observarPorId("r-social", "USER#ana").first()!!.toDomain()
        assertEquals(5, actualizada.likesCount)
        assertTrue(actualizada.leDiLike)
        assertTrue(actualizada.esFavorito)
        assertEquals(listOf("r-social"), dao.observarFavoritos("USER#ana").first().toDomainList().map { it.id })

        // Al eliminar la receta, ON DELETE CASCADE elimina también su estado privado
        dao.eliminarReceta("r-social")
        assertNull(dao.observarPorId("r-social", "USER#ana").first())
        assertNull(dao.obtenerEstadoUsuario("USER#ana", "r-social"))
        assertTrue(dao.observarFavoritos("USER#ana").first().isEmpty())
    }

    @Test
    fun test04_reemplazoDeCatalogoEliminaRecetasRemovidasDelServidor() = runBlocking {
        val r1 = recetaEjemplo("r-1", "Receta Uno", actualizadaEn = "2026-12-01T10:00:00Z")
        val r2 = recetaEjemplo("r-2", "Receta Dos", actualizadaEn = "2026-12-01T12:00:00Z")
        dao.reemplazarCatalogo(
            actorKey = "ANON",
            recetas = listOf(r1.toEntity(true), r2.toEntity(true)),
            estados = listOf(r1.toEstadoUsuarioEntity("ANON"), r2.toEstadoUsuarioEntity("ANON")),
        )
        assertEquals(listOf("r-2", "r-1"), dao.observarCatalogo("ANON").first().toDomainList().map { it.id })

        // El servidor ya solo devuelve r-2
        dao.reemplazarCatalogo(
            actorKey = "ANON",
            recetas = listOf(r2.toEntity(true)),
            estados = listOf(r2.toEstadoUsuarioEntity("ANON")),
        )
        assertEquals(listOf("r-2"), dao.observarCatalogo("ANON").first().toDomainList().map { it.id })
        assertNull(dao.obtenerPorId("r-1", "ANON"))
    }
}
