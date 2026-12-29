package com.rfid.reader.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class AttributeColorsTest {
    @Test
    fun `valori diversi hanno colori diversi e i vuoti non ne hanno`() {
        val colors = AttributeColors.assign(listOf("ROSSO", null, "BLU", " ", "ROSSO", "BLU / ROSSO"))
        assertEquals(setOf("ROSSO", "BLU", "BLU / ROSSO"), colors.keys)
        assertEquals(3, colors.values.toSet().size)
    }

    @Test
    fun `il colore non dipende dall'ordine di lettura`() {
        assertEquals(AttributeColors.assign(listOf("A", "B", "C")), AttributeColors.assign(listOf("C", "A", "B")))
    }

    @Test
    fun `oltre la tavolozza i colori si ripetono`() {
        val values = (10..10 + AttributeColors.size).map { "V$it" }
        val colors = AttributeColors.assign(values)
        assertEquals(colors[values.first()], colors[values.last()])
    }
}
