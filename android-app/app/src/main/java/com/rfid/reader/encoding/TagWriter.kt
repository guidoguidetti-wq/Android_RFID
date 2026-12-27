package com.rfid.reader.encoding

import com.rfid.reader.network.ProductResponse

/** Operazioni sulla memoria del tag. Bloccanti: chiamare fuori dal main thread. */
interface TagMemory {
    /** TID del tag con l'EPC indicato, o null se non leggibile */
    fun readTid(epc: String): String?
    /** Sostituisce l'EPC. L'esito va sempre verificato rileggendo il tag. */
    fun writeEpc(currentEpc: String, newEpc: String)
}

/** Scrive l'EPC SGTIN-96 su un tag, verifica la scrittura e registra l'item. */
class TagWriter(private val service: EncodingService, private val memory: TagMemory) {

    /**
     * L'EPC dipende solo da prodotto e TID: ripetere l'operazione su un tag già scritto ma non
     * registrato salta la scrittura e completa la sola registrazione.
     */
    suspend fun encode(
        epc: String,
        product: ProductResponse,
        companyPrefix: String,
        location: ItemLocation
    ): EpcEntry {
        fun failed(reason: String) = EpcEntry(epc, EpcStatus.WRITE_ERROR, detail = reason)

        val tid = memory.readTid(epc) ?: return failed("TID non leggibile, avvicina il tag")
        val serial = Sgtin96.serialFromTid(tid) ?: return failed("TID senza seriale univoco ($tid)")
        val newEpc = Sgtin96.encode(companyPrefix, product.product_id, serial)

        if (!newEpc.equals(epc, ignoreCase = true)) {
            when (service.check(listOf(newEpc)).first().status) {
                EpcStatus.NEW -> Unit
                EpcStatus.EXISTING -> return failed("EPC $newEpc già registrato: tag non scritto")
                else -> return failed("Verifica EPC non riuscita: tag non scritto")
            }
            memory.writeEpc(epc, newEpc)
            if (!memory.readTid(newEpc).equals(tid, ignoreCase = true)) {
                return failed("Scrittura non confermata: premi CLEAR e rileggi il tag")
            }
        }
        val saved = service.save(listOf(newEpc), product, location, tid).first()
        return if (saved.status == EpcStatus.SAVED) saved
        else saved.copy(detail = "Tag scritto ma non registrato: ripeti l'operazione")
    }
}
