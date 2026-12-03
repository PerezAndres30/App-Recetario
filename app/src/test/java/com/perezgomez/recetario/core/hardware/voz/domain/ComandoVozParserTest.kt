package com.perezgomez.recetario.core.hardware.voz.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ComandoVozParserTest {

    @Test
    fun parsear_continuarYVariantes_retornaContinuar() {
        assertEquals(ComandoVoz.CONTINUAR, ComandoVozParser.parsear("Continuar"))
        assertEquals(ComandoVoz.CONTINUAR, ComandoVozParser.parsear("  siguiente paso "))
        assertEquals(ComandoVoz.CONTINUAR, ComandoVozParser.parsear("¡Avanzar!"))
    }

    @Test
    fun parsear_repetirYVariantes_retornaRepetir() {
        assertEquals(ComandoVoz.REPETIR, ComandoVozParser.parsear("Repetir"))
        assertEquals(ComandoVoz.REPETIR, ComandoVozParser.parsear("repite por favor"))
        assertEquals(ComandoVoz.REPETIR, ComandoVozParser.parsear("otra vez"))
    }

    @Test
    fun parsear_textoNoReconocidoOVacio_retornaNull() {
        assertNull(ComandoVozParser.parsear(""))
        assertNull(ComandoVozParser.parsear("   "))
        assertNull(ComandoVozParser.parsear("pausar musica"))
    }
}
