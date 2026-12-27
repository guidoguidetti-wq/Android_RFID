package com.rfid.reader.encoding

import java.math.BigInteger

/** Codifica EPC SGTIN-96 (GS1 EPC Tag Data Standard). */
object Sgtin96 {
    private const val HEADER = 0x30L
    const val FILTER_POS_ITEM = 1
    private const val SERIAL_BITS = 38
    private const val TID_HEX_LENGTH = 24

    /** Bit di azienda e articolo per partition value 0..6 (prefisso azienda di 12..6 cifre) */
    private val COMPANY_BITS = intArrayOf(40, 37, 34, 30, 27, 24, 20)
    private val ITEM_BITS = intArrayOf(4, 7, 10, 14, 17, 20, 24)

    /** Motivo per cui il codice non è codificabile in SGTIN-96, oppure null se è valido. */
    fun validationError(companyPrefix: String, gtin: String): String? = when {
        !companyPrefix.matches(Regex("\\d{6,12}")) ->
            "SGTIN_AZIENDA non valido: $companyPrefix (servono da 6 a 12 cifre)"
        !gtin.matches(Regex("\\d{8}|\\d{12,14}")) -> "Codice prodotto non codificabile: non è un GTIN/EAN"
        !hasValidCheckDigit(gtin) -> "Codice prodotto non codificabile: cifra di controllo errata"
        !gtin.padStart(14, '0').startsWith(companyPrefix, 1) ->
            "Il prodotto non appartiene all'azienda $companyPrefix"
        else -> null
    }

    fun encode(companyPrefix: String, gtin: String, serial: Long, filter: Int = FILTER_POS_ITEM): String {
        validationError(companyPrefix, gtin)?.let { throw IllegalArgumentException(it) }
        require(serial in 0 until (1L shl SERIAL_BITS)) { "Seriale fuori range: $serial" }
        val gtin14 = gtin.padStart(14, '0')
        val partition = 12 - companyPrefix.length
        // Articolo = indicatore + cifre dopo il prefisso azienda, senza la cifra di controllo
        val itemReference = "" + gtin14[0] + gtin14.substring(1 + companyPrefix.length, 13)

        fun BigInteger.append(value: Long, bits: Int) = shiftLeft(bits).or(BigInteger.valueOf(value))
        return BigInteger.valueOf(HEADER)
            .append(filter.toLong(), 3)
            .append(partition.toLong(), 3)
            .append(companyPrefix.toLong(), COMPANY_BITS[partition])
            .append(itemReference.toLong(), ITEM_BITS[partition])
            .append(serial, SERIAL_BITS)
            .toString(16).uppercase().padStart(24, '0')
    }

    /** Ultimi 38 bit del TID, o null se il TID non è a 96 bit (cioè senza seriale univoco del chip). */
    fun serialFromTid(tid: String): Long? {
        if (tid.length < TID_HEX_LENGTH || !tid.matches(Regex("(?i)E[0-9A-F]+"))) return null
        return BigInteger(tid.take(TID_HEX_LENGTH), 16)
            .and(BigInteger.ONE.shiftLeft(SERIAL_BITS).subtract(BigInteger.ONE)).toLong()
    }

    private fun hasValidCheckDigit(gtin: String): Boolean {
        val digits = gtin.padStart(14, '0').map { it - '0' }
        val sum = digits.take(13).withIndex().sumOf { (i, d) -> if (i % 2 == 0) d * 3 else d }
        return (10 - sum % 10) % 10 == digits[13]
    }
}
