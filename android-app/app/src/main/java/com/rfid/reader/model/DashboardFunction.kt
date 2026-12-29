package com.rfid.reader.model

/**
 * Pulsanti della Dashboard. [label] deve coincidere con `functions.fun_label` (fun_platform = 'mobile'):
 * una nuova funzione va aggiunta anche a MOBILE_FUNCTIONS di Desktop_RFID (src/lib/menuFunctions.ts).
 */
enum class DashboardFunction(val label: String, val icon: String) {
    LOCATE_TAG("Locate Tag", "📍"),
    TAG_INFO("Tag Info", "🔍"),
    INVENTORY("Inventario", "☑"),
    SETTINGS("Settings", "⚙"),
    LETTURE("Letture", "🔄"),
    SHIPPING("Shipping", "🚚"),
    ENCODING_SCAN("Encoding Scan", "🏷"),
    ENCODING_WRITE("Encoding Write", "✍"),
    ENCODING_BARCODE("Encoding BarCode/BarCode", "🔳");

    companion object {
        /** Funzioni da mostrare: tutte se [enabled] è null (utente senza funzioni mobile configurate). */
        fun visible(enabled: Collection<String>?): List<DashboardFunction> {
            if (enabled == null) return values().toList()
            return values().filter { f -> enabled.any { it.trim().equals(f.label, ignoreCase = true) } }
        }
    }
}
