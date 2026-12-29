package com.rfid.reader.model

import org.junit.Assert.assertEquals
import org.junit.Test

class DashboardFunctionTest {
    @Test
    fun `senza funzioni configurate mostra tutto`() {
        assertEquals(DashboardFunction.values().toList(), DashboardFunction.visible(null))
    }

    @Test
    fun `tutte disabilitate non mostra nulla`() {
        assertEquals(emptyList<DashboardFunction>(), DashboardFunction.visible(emptyList()))
    }

    @Test
    fun `mostra solo le abilitate ignorando maiuscole ed etichette sconosciute`() {
        assertEquals(
            listOf(DashboardFunction.TAG_INFO, DashboardFunction.ENCODING_SCAN),
            DashboardFunction.visible(listOf("ENCODING scan", "tag info", "Futura"))
        )
    }

    @Test
    fun `le etichette coincidono con quelle inserite in functions`() {
        assertEquals(
            setOf("Locate Tag", "Tag Info", "Inventario", "Letture", "Shipping", "Encoding Scan", "Encoding Write",
                "Encoding BarCode/BarCode", "Settings"),
            DashboardFunction.values().map { it.label }.toSet()
        )
    }
}
