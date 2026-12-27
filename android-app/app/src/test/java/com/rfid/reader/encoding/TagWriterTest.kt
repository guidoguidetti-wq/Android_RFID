package com.rfid.reader.encoding

import com.rfid.reader.network.ApiService
import com.rfid.reader.network.ItemResponse
import com.rfid.reader.network.ProductResponse
import com.rfid.reader.network.UpsertItemRequest
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.lang.reflect.Proxy

class TagWriterTest {
    private val factoryEpc = "E28068940000401D0CF38569"
    private val tid = "E28068942000401D0CF38569"
    private val product = ProductResponse("2000001849385", null, null, null, null, null, "ABITO")
    private val target = Sgtin96.encode("20000018", product.product_id, 0x1D0CF38569L)

    private val unused = Proxy.newProxyInstance(
        ApiService::class.java.classLoader, arrayOf(ApiService::class.java)
    ) { _, method, _ -> error("chiamata inattesa: ${method.name}") } as ApiService

    private inner class FakeApi : ApiService by unused {
        val items = mutableMapOf<String, UpsertItemRequest>()
        var checkCode = 404
        var saveFails = false
        private fun item(r: UpsertItemRequest) =
            Response.success(ItemResponse(r.epc, r.tid, null, null, null, null, r.productId, null))
        override suspend fun getItemByEpc(epc: String): Response<ItemResponse> =
            items[epc]?.let { item(it) } ?: Response.error(checkCode, "".toResponseBody())
        override suspend fun getProductById(id: String): Response<ProductResponse> = Response.success(product)
        override suspend fun upsertItem(request: UpsertItemRequest): Response<ItemResponse> {
            if (saveFails) return Response.error(500, "".toResponseBody())
            items[request.epc] = request
            return item(request)
        }
    }

    private inner class FakeTag(var epc: String, val chip: String?) : TagMemory {
        var writes = 0
        var writeWorks = true
        override fun readTid(epc: String) = if (epc == this.epc) chip else null
        override fun writeEpc(currentEpc: String, newEpc: String) {
            writes++
            if (writeWorks && currentEpc == epc) epc = newEpc
        }
    }

    private val api = FakeApi()
    private fun encode(tag: FakeTag, epc: String = tag.epc) = runBlocking {
        TagWriter(EncodingService(api), tag).encode(epc, product, "20000018", ItemLocation("DEFAULT", "ENCODING"))
    }

    @Test fun `scrive, verifica e registra con TID, luogo e zona`() {
        val tag = FakeTag(factoryEpc, tid)
        assertEquals(EpcStatus.SAVED, encode(tag).status)
        assertEquals(target, tag.epc)
        assertEquals(UpsertItemRequest(target, product.product_id, "DEFAULT", "ENCODING", tid), api.items[target])
    }

    @Test fun `scrittura non riuscita non registra nulla`() {
        val tag = FakeTag(factoryEpc, tid).apply { writeWorks = false }
        val result = encode(tag)
        assertEquals(EpcStatus.WRITE_ERROR, result.status)
        assertEquals(factoryEpc, result.epc)
        assertTrue(api.items.isEmpty())
    }

    @Test fun `non scrive se il TID manca, l'EPC esiste o la verifica fallisce`() {
        val noTid = FakeTag(factoryEpc, null)
        assertEquals(EpcStatus.WRITE_ERROR, encode(noTid).status)
        val tag = FakeTag(factoryEpc, tid)
        api.checkCode = 500
        assertEquals(EpcStatus.WRITE_ERROR, encode(tag).status)
        api.checkCode = 404
        api.items[target] = UpsertItemRequest(target, product.product_id)
        assertEquals(EpcStatus.WRITE_ERROR, encode(tag).status)
        assertEquals(0, tag.writes + noTid.writes)
    }

    @Test fun `se la registrazione fallisce il nuovo tentativo non riscrive il tag`() {
        val tag = FakeTag(factoryEpc, tid)
        api.saveFails = true
        val first = encode(tag)
        assertEquals(EpcStatus.SAVE_ERROR, first.status)
        assertEquals(target, first.epc)
        api.saveFails = false
        assertEquals(EpcStatus.SAVED, encode(tag, first.epc).status)
        assertEquals(1, tag.writes)
    }
}
