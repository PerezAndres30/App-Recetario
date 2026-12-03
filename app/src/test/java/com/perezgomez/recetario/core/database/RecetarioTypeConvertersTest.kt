package com.perezgomez.recetario.core.database

import com.perezgomez.recetario.features.recetas.data.datasources.local.IngredienteLocal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecetarioTypeConvertersTest {

    private val converters = RecetarioTypeConverters()

    @Test
    fun ingredientes_roundTrip_conservaNombreCantidadYUnidadEnOrden() {
        val originales = listOf(
            IngredienteLocal(nombre = "Harina de trigo", cantidad = "250", unidad = "g"),
            IngredienteLocal(nombre = "Leche entera", cantidad = "1/2", unidad = "taza"),
            IngredienteLocal(nombre = "Sal", cantidad = "al gusto", unidad = ""),
        )

        val serializado = converters.fromIngredientesList(originales)
        val restaurados = converters.toIngredientesList(serializado)

        assertEquals(originales, restaurados)
    }

    @Test
    fun pasos_roundTrip_conservaInstruccionesCompletasYOrden() {
        val pasos = listOf(
            "Precalentar el horno a 180 °C.",
            "Mezclar la harina, huevos y leche hasta integrar sin grumos.",
            "Hornear durante 35 minutos y dejar enfriar.",
        )

        val serializado = converters.fromPasosList(pasos)
        val restaurados = converters.toPasosList(serializado)

        assertEquals(pasos, restaurados)
    }

    @Test
    fun textosVaciosOCorruptos_devuelvenListaVaciaSinExcepcion() {
        assertTrue(converters.toIngredientesList("").isEmpty())
        assertTrue(converters.toIngredientesList("json-invalido").isEmpty())
        assertTrue(converters.toPasosList("").isEmpty())
        assertTrue(converters.toPasosList("{corrupto").isEmpty())
    }
}
