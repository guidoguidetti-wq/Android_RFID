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
import java.io.IOException
import java.lang.reflect.Proxy

class EncodingServiceTest {
    private val unused = Proxy.newProxyInstance(
        ApiService::class.java.classLoader, arrayOf(ApiService::class.java)
    ) { _, method, _ -> error("chiamata inattesa: ${method.name}") } as ApiService

    private inner class FakeApi : ApiService by unused {
        val items = mutableMapOf<String, String?>("OLD" to "P1", "NOPROD" to "", "ORPHAN" to "PX")
        val requests = mutableListOf<UpsertItemRequest>()
        val products = mapOf("P1" to "Maglia", "P2" to "Pantalone")

        private fun item(epc: String) =
            Response.success(ItemResponse(epc, null, null, null, null, null, items[epc], null))
        private fun <T> error(code: Int): Response<T> = Response.error(code, "".toResponseBody())

        override suspend fun getItemByEpc(epc: String): Response<ItemResponse> = when {
            epc == "NET" -> throw IOException("rete")
            epc == "E500" -> error(500)
            items.containsKey(epc) -> item(epc)
            else -> error(404)
        }

        override suspend fun getProductById(id: String): Response<ProductResponse> = when {
            id == "E500" -> error(500)
            id in products -> Response.success(product(id, products[id]))
            else -> error(404)
        }

        override suspend fun upsertItem(request: UpsertItemRequest): Response<ItemResponse> {
            if (request.epc == "FAIL") return error(500)
            items[request.epc] = request.productId
            requests += request
            return item(request.epc)
        }
    }

    private fun product(id: String, description: String?) =
        ProductResponse(id, null, null, null, null, null, description)

    private val api = FakeApi()
    private val service = EncodingService(api)

    @Test fun `epc registrato riporta codice e descrizione del prodotto`() = runBlocking {
        assertEquals(listOf(EpcEntry("OLD", EpcStatus.EXISTING, "P1", "Maglia")), service.check(listOf("OLD")))
    }

    @Test fun `epc registrato senza prodotto o con prodotto inesistente`() = runBlocking {
        assertEquals(
            listOf(EpcEntry("NOPROD", EpcStatus.EXISTING), EpcEntry("ORPHAN", EpcStatus.EXISTING, "PX")),
            service.check(listOf("NOPROD", "ORPHAN"))
        )
    }

    @Test fun `solo il 404 indica un epc nuovo, gli errori no`() = runBlocking {
        assertEquals(
            listOf(EpcStatus.NEW, EpcStatus.CHECK_ERROR, EpcStatus.CHECK_ERROR),
            service.check(listOf("A", "E500", "NET")).map { it.status }
        )
    }

    @Test fun `il salvataggio riporta l'esito di ogni epc anche oltre il limite di parallelismo`() = runBlocking {
        val epcs = (1..12).map { "N$it" } + "FAIL"
        val result = service.save(epcs, product("P2", "Pantalone"), ItemLocation("WHS", "STK"))
        assertEquals(epcs, result.map { it.epc })
        assertEquals(12, result.count { it.status == EpcStatus.SAVED && it.productId == "P2" })
        assertEquals(EpcStatus.SAVE_ERROR, result.last().status)
        assertEquals("P2", api.items["N12"])
    }

    @Test fun `luogo e zona solo se indicati`() = runBlocking {
        service.save(listOf("NEW"), product("P2", null), ItemLocation("WHS", "STK"))
        service.save(listOf("OLD"), product("P2", null), null)
        assertEquals(
            listOf(UpsertItemRequest("NEW", "P2", "WHS", "STK"), UpsertItemRequest("OLD", "P2", null, null)),
            api.requests
        )
    }

    @Test fun `ricerca prodotto distingue non trovato da errore`() = runBlocking {
        assertTrue(service.findProduct("P1") is ProductLookup.Found)
        assertEquals(ProductLookup.NotFound, service.findProduct("BOH"))
        assertTrue(service.findProduct("E500") is ProductLookup.Failed)
    }
}
