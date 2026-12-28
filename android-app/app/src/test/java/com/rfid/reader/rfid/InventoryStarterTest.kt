package com.rfid.reader.rfid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InventoryStarterTest {
    private val calls = mutableListOf<String>()

    private fun starter(failures: Int, stopFails: Boolean = false): InventoryStarter {
        var left = failures
        return InventoryStarter(
            attempts = 3,
            start = { calls += "start"; if (left-- > 0) error("Operation In Progress") },
            stop = { calls += "stop"; if (stopFails) error("nessuna lettura attiva") },
            pause = { calls += "pause" },
            onFailure = { attempt, _ -> calls += "fail$attempt" }
        )
    }

    @Test
    fun `parte al primo tentativo senza fermare il reader`() {
        assertTrue(starter(0).run())
        assertEquals(listOf("start"), calls)
    }

    @Test
    fun `se il reader e occupato lo ferma e riprova`() {
        assertTrue(starter(1).run())
        assertEquals(listOf("start", "fail1", "stop", "pause", "start"), calls)
    }

    @Test
    fun `riprova anche se lo stop fallisce`() {
        assertTrue(starter(2, stopFails = true).run())
        assertEquals(3, calls.count { it == "start" })
    }

    @Test
    fun `dopo l'ultimo tentativo segnala il mancato avvio`() {
        assertFalse(starter(9).run())
        assertEquals(3, calls.count { it == "start" })
        assertEquals("stop", calls.last())
    }
}
