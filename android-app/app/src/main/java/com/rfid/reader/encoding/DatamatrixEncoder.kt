package com.rfid.reader.encoding

import com.rfid.reader.network.ProductResponse
import com.rfid.reader.rfid.ScannedCode

/** Registra un item identificato dal contenuto del datamatrix, associandolo al prodotto. */
class DatamatrixEncoder(private val service: EncodingService) {

    sealed class Result {
        /** Codice non utilizzabile: nessuna chiamata al backend */
        data class Rejected(val reason: String) : Result()
        data class Saved(val itemId: String) : Result()
        /** Già presente in items: non viene modificato */
        data class AlreadyRegistered(val itemId: String, val productId: String?) : Result()
        data class Failed(val itemId: String, val reason: String) : Result()
    }

    suspend fun register(code: ScannedCode, product: ProductResponse, location: ItemLocation): Result {
        if (!code.isDatamatrix)
            return Result.Rejected("Il codice letto non è un datamatrix. Per cambiare prodotto premi CLEAR.")
        val itemId = itemId(code.text)
        if (itemId.isEmpty()) return Result.Rejected("Datamatrix vuoto o non leggibile.")
        if (itemId.length > MAX_ITEM_ID)
            return Result.Rejected("Datamatrix troppo lungo: ${itemId.length} caratteri, massimo $MAX_ITEM_ID.")

        val existing = service.check(listOf(itemId)).first()
        return when (existing.status) {
            EpcStatus.NEW ->
                if (service.save(listOf(itemId), product, location).first().status == EpcStatus.SAVED) Result.Saved(itemId)
                else Result.Failed(itemId, "Registrazione non riuscita. Rileggi il datamatrix.")
            EpcStatus.EXISTING -> Result.AlreadyRegistered(itemId, existing.productId)
            else -> Result.Failed(itemId, "Verifica non riuscita: item non registrato. Rileggi il datamatrix.")
        }
    }

    companion object {
        /** items.item_id è varchar(100) */
        const val MAX_ITEM_ID = 100

        /** Contenuto senza caratteri di controllo (es. il separatore GS dei datamatrix GS1). */
        fun itemId(text: String): String = text.filterNot { it.isISOControl() }.trim()
    }
}
