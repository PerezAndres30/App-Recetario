package com.perezgomez.recetario.features.recetas.data.datasources.local

import com.perezgomez.recetario.features.recetas.domain.entities.Ingrediente
import com.perezgomez.recetario.features.recetas.domain.entities.Receta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecetaLocalMapperTest {

    @Test
    fun receta_aEntidadesYDeVueltaADominio_conservaTodosLosCampos() {
        val receta = Receta(
            id = "rec-42",
            titulo = "Chiles en Nogada",
            descripcion = "Platillo tradicional poblano con granada.",
            categoria = "comida",
            tiempoMinutos = 75,
            porciones = 6,
            ingredientes = listOf(
                Ingrediente("Chile poblano", "6", "piezas"),
                Ingrediente("Nuez de castilla", "200", "g"),
            ),
            pasos = listOf(
                "Asar y pelar los chiles poblanos.",
                "Preparar el picadillo con fruta de temporada.",
                "Licuar la nogada y bañar los chiles.",
            ),
            favorita = true,
            creadaEn = "2026-11-20T10:00:00Z",
            actualizadaEn = "2026-11-29T12:30:00Z",
            esPropia = true,
            imagenUrl = "https://res.cloudinary.com/demo/image/upload/v1/recetario/rec-42.jpg",
            imagenPublicId = "recetario/rec-42",
            likesCount = 18,
            leDiLike = true,
            esFavorito = true,
        )

        val entity = receta.toEntity(enCatalogoPublico = true, actualizadoLocalEn = 123456L)
        val estado = receta.toEstadoUsuarioEntity(actorKey = "USER#u1")
        val row = RecetaConEstadoRow(
            receta = entity,
            esPropia = estado.esPropia,
            esFavorito = estado.esFavorito,
            leDiLike = estado.leDiLike,
            favorita = estado.favorita,
        )

        val reconstruida = row.toDomain()

        assertEquals(receta, reconstruida)
        assertEquals(123456L, entity.actualizadoLocalEn)
        assertTrue(entity.enCatalogoPublico)
        assertEquals("USER#u1", estado.actorKey)
        assertTrue(estado.enMisRecetas)
        assertTrue(estado.enFavoritos)
    }

    @Test
    fun rowSinEstadoDeUsuario_asumeFlagsPrivadosEnFalse() {
        val entity = RecetaEntity(
            id = "rec-99",
            titulo = "Agua de Horchata",
            descripcion = "Refrescante con canela.",
            categoria = "bebida",
            tiempoMinutos = 15,
            porciones = 4,
            ingredientes = listOf(IngredienteLocal("Arroz", "1", "taza")),
            pasos = listOf("Remojar y licuar con canela."),
            creadaEn = "2026-11-25T09:00:00Z",
            actualizadaEn = "2026-11-25T09:00:00Z",
            imagenUrl = null,
            imagenPublicId = null,
            likesCount = 4,
            enCatalogoPublico = true,
            actualizadoLocalEn = 999L,
        )

        val dominio = RecetaConEstadoRow(
            receta = entity,
            esPropia = null,
            esFavorito = null,
            leDiLike = null,
            favorita = null,
        ).toDomain()

        assertFalse(dominio.esPropia)
        assertFalse(dominio.esFavorito)
        assertFalse(dominio.leDiLike)
        assertFalse(dominio.favorita)
        assertEquals(4, dominio.likesCount)
    }
}
