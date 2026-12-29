package com.rfid.reader.utils

/** Colori per distinguere i valori di un attributo: a ogni valore diverso un colore, sempre in ordine alfabetico. */
object AttributeColors {
    private val PALETTE = listOf(
        0xFF1565C0, 0xFFC62828, 0xFF2E7D32, 0xFF6A1B9A, 0xFFD84315,
        0xFF00838F, 0xFFAD1457, 0xFF4E342E, 0xFF283593, 0xFF827717
    ).map { it.toInt() }

    val size: Int get() = PALETTE.size

    /** Oltre [size] valori diversi i colori si ripetono. */
    fun assign(values: Iterable<String?>): Map<String, Int> =
        values.filterNotNull().filter { it.isNotBlank() }.distinct().sorted()
            .mapIndexed { index, value -> value to PALETTE[index % PALETTE.size] }.toMap()
}
