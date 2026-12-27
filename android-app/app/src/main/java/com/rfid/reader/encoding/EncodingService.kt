package com.rfid.reader.encoding

import com.rfid.reader.network.ApiService
import com.rfid.reader.network.ProductResponse
import com.rfid.reader.network.UpsertItemRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

enum class EpcStatus {
    PENDING,      // letto, non ancora verificato
    NEW,          // non presente in Items
    EXISTING,     // già presente in Items
    CHECK_ERROR,  // verifica non riuscita: non va mai trattato come nuovo
    SAVED,        // registrato in questa sessione
    SAVE_ERROR,
    WRITE_ERROR   // scrittura del tag non eseguita o non confermata
}

data class EpcEntry(
    val epc: String,
    val status: EpcStatus = EpcStatus.PENDING,
    val productId: String? = null,
    val productDescription: String? = null,
    val detail: String? = null
)

/** Luogo e zona assegnati ai nuovi item */
data class ItemLocation(val placeId: String, val zoneId: String)

sealed class ProductLookup {
    data class Found(val product: ProductResponse) : ProductLookup()
    object NotFound : ProductLookup()
    data class Failed(val reason: String) : ProductLookup()
}

/** Verifica e registrazione degli EPC in Items, senza dipendenze da UI e lettore. */
class EncodingService(private val api: ApiService) {
    private val descriptions = mutableMapOf<String, String?>()

    suspend fun findProduct(code: String): ProductLookup = try {
        val response = api.getProductById(code)
        val product = response.body()
        when {
            response.isSuccessful && product != null -> ProductLookup.Found(product)
            response.code() == 404 -> ProductLookup.NotFound
            else -> ProductLookup.Failed("errore server ${response.code()}")
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ProductLookup.Failed(e.message ?: "errore di rete")
    }

    suspend fun check(epcs: Collection<String>): List<EpcEntry> {
        val entries = inParallel(epcs) { checkOne(it) }
        val missing = entries.mapNotNull { it.productId }.distinct().filter { it !in descriptions }
        inParallel(missing) { id -> id to findProduct(id) }.forEach { (id, lookup) ->
            when (lookup) {
                is ProductLookup.Found -> descriptions[id] = lookup.product.fldd01
                ProductLookup.NotFound -> descriptions[id] = null
                is ProductLookup.Failed -> Unit // riprova alla prossima verifica
            }
        }
        return entries.map { it.copy(productDescription = descriptions[it.productId]) }
    }

    private suspend fun checkOne(epc: String): EpcEntry = try {
        val response = api.getItemByEpc(epc)
        val item = response.body()
        when {
            response.isSuccessful && item != null ->
                EpcEntry(epc, EpcStatus.EXISTING, item.item_product_id?.takeIf { it.isNotBlank() })
            response.code() == 404 -> EpcEntry(epc, EpcStatus.NEW)
            else -> EpcEntry(epc, EpcStatus.CHECK_ERROR)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        EpcEntry(epc, EpcStatus.CHECK_ERROR)
    }

    /**
     * Associa gli EPC al prodotto; ogni EPC riporta il proprio esito (SAVED o SAVE_ERROR).
     * @param location posizione da assegnare; null = lascia invariata quella dell'item esistente
     * @param tid TID del chip, se noto (solo per il salvataggio di un singolo EPC)
     */
    suspend fun save(
        epcs: Collection<String>,
        product: ProductResponse,
        location: ItemLocation?,
        tid: String? = null
    ): List<EpcEntry> =
        inParallel(epcs) { epc ->
            val saved = try {
                val response = api.upsertItem(UpsertItemRequest(epc, product.product_id, location?.placeId, location?.zoneId, tid))
                response.isSuccessful && response.body()?.item_product_id == product.product_id
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            if (saved) EpcEntry(epc, EpcStatus.SAVED, product.product_id, product.fldd01)
            else EpcEntry(epc, EpcStatus.SAVE_ERROR)
        }

    private suspend fun <T, R> inParallel(items: Collection<T>, block: suspend (T) -> R): List<R> =
        items.chunked(MAX_PARALLEL).flatMap { chunk ->
            coroutineScope { chunk.map { async { block(it) } }.awaitAll() }
        }

    private companion object {
        const val MAX_PARALLEL = 5
    }
}
