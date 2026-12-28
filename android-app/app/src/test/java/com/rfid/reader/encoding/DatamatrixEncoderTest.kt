package com.rfid.reader.encoding

import com.rfid.reader.encoding.DatamatrixEncoder.Result
import com.rfid.reader.network.ApiService
import com.rfid.reader.network.ItemResponse
import com.rfid.reader.network.ProductResponse
import com.rfid.reader.network.UpsertItemRequest
import com.rfid.reader.rfid.ScannedCode
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.lang.reflect.Proxy

class DatamatrixEncoderTest {
    private val unused = Proxy.newProxyInstance(
        ApiService::class.java.classLoader, arrayOf(ApiService::class.java)
    ) { _, method, _ -> error("chiamata inattesa: ${method.name}") } as ApiService

    private inner class FakeApi : ApiService by unused {
        val requests = mutableListOf<UpsertItemRequest>()
        var checkCode = 404
        var saveFails = false
        private fun item(id: String, product: String) =
            Response.success(ItemResponse(id, null, null, null, null, null, product, null))
        override suspend fun getItemByEpc(epc: String): Response<ItemResponse> =
            if (epc == "OLD") item(epc, "P2") else Response.error(checkCode, "".toResponseBody())
        override suspend fun getProductById(id: String): Response<ProductResponse> = Response.success(product)
        override suspend fun upsertItem(request: UpsertItemRequest): Response<ItemResponse> {
            requests += request
            return if (saveFails) Response.error(500, "".toResponseBody()) else item(request.epc, request.productId)
        }
    }

    private val product = ProductResponse("P1", null, null, null, null, null, "Maglia")
    private val location = ItemLocation("DEFAULT", "ENCODE-MOBILE")
    private val api = FakeApi()
    private val encoder = DatamatrixEncoder(EncodingService(api))

    private fun register(text: String, type: Int = ScannedCode.TYPE_DATA_MATRIX) =
        runBlocking { encoder.register(ScannedCode(text, type), product, location) }

    @Test
    fun `un datamatrix nuovo crea l'item sul prodotto con luogo e zona`() {
        assertEquals(Result.Saved("SER-001"), register("SER-001"))
        assertEquals(listOf(UpsertItemRequest("SER-001", "P1", "DEFAULT", "ENCODE-MOBILE")), api.requests)
    }

    @Test
    fun `nel datamatrix GS1 i separatori vengono rimossi`() {
        assertEquals(Result.Saved("010805412300001221ABC10L1"),
            register("010805412300001221ABC\u001D10L1", ScannedCode.TYPE_GS1_DATAMATRIX))
    }

    @Test
    fun `un barcode prodotto non viene registrato come item`() {
        assertTrue(register("8054123000012", ScannedCode.TYPE_EAN_13) is Result.Rejected)
        assertTrue(api.requests.isEmpty())
    }

    @Test
    fun `codici vuoti o oltre il limite del database sono rifiutati`() {
        assertTrue(register("\u001D ") is Result.Rejected)
        assertTrue(register("X".repeat(101)) is Result.Rejected)
        assertTrue(register("X".repeat(100)) is Result.Saved)
        assertEquals(1, api.requests.size)
    }

    @Test
    fun `un item esistente non viene modificato`() {
        assertEquals(Result.AlreadyRegistered("OLD", "P2"), register("OLD"))
        assertTrue(api.requests.isEmpty())
    }

    @Test
    fun `se la verifica fallisce non registra`() {
        api.checkCode = 500
        assertTrue(register("SER-001") is Result.Failed)
        assertTrue(api.requests.isEmpty())
    }

    @Test
    fun `un errore di salvataggio viene segnalato`() {
        api.saveFails = true
        assertTrue(register("SER-001") is Result.Failed)
    }
}
