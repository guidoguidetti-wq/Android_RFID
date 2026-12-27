package com.rfid.reader.encoding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class Sgtin96Test {
    @Test fun `esempio dello standard GS1`() {
        // urn:epc:tag:sgtin-96:3.0614141.812345.6789
        assertEquals("3074257BF7194E4000001A85", Sgtin96.encode("0614141", "80614141123458", 6789, filter = 3))
    }

    @Test fun `coincide con gli EPC già generati dal sistema esistente`() {
        assertEquals("303098968904D28000000001", Sgtin96.encode("20000018", "2000001849385", 1))
        assertEquals("303098968904D28000000004", Sgtin96.encode("20000018", "2000001849385", 4))
        assertEquals("303098968904534000000001", Sgtin96.encode("20000018", "2000001844298", 1))
    }

    @Test fun `il seriale massimo non altera gli altri campi`() {
        assertEquals("303098968904D2BFFFFFFFFF", Sgtin96.encode("20000018", "2000001849385", (1L shl 38) - 1))
    }

    @Test fun `seriale dagli ultimi 38 bit del TID`() {
        assertEquals(0x1D0CF38569L, Sgtin96.serialFromTid("E28068942000401D0CF38569"))
        assertEquals(0x3FFFFFFFFFL, Sgtin96.serialFromTid("E28068942000FFFFFFFFFFFF"))
        assertNull(Sgtin96.serialFromTid("E2003412"))
        assertNull(Sgtin96.serialFromTid("000000000000000000000000"))
    }

    @Test fun `codici non codificabili`() {
        assertNull(Sgtin96.validationError("20000018", "2000001849385"))
        assertNotNull(Sgtin96.validationError("20000018", "2000001849386")) // cifra di controllo
        assertNotNull(Sgtin96.validationError("20000018", "8051234567899")) // altra azienda
        assertNotNull(Sgtin96.validationError("20000018", "F1000000001"))
        assertNotNull(Sgtin96.validationError("123", "2000001849385"))
    }
}
