package com.rfid.reader.rfid

/** Avvia la lettura riprovando: il reader rifiuta l'avvio se un'operazione precedente è ancora in corso. */
class InventoryStarter(
    private val attempts: Int,
    private val start: () -> Unit,
    private val stop: () -> Unit,
    private val pause: () -> Unit,
    private val onFailure: (attempt: Int, error: Exception) -> Unit
) {
    /** @return true se la lettura è partita */
    fun run(): Boolean {
        for (attempt in 1..attempts) {
            try {
                start()
                return true
            } catch (e: Exception) {
                onFailure(attempt, e)
            }
            // Chiude l'operazione rimasta attiva sul reader; se non ce n'è una, l'errore non conta
            try { stop() } catch (_: Exception) {}
            if (attempt < attempts) pause()
        }
        return false
    }
}
