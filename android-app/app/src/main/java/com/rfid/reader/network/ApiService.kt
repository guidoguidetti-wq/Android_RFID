package com.rfid.reader.network

import com.google.gson.annotations.SerializedName
import retrofit2.Response
import retrofit2.http.*

// Request Models
data class ScanRequest(
    val epc: String,
    val tid: String? = null,
    val placeId: String? = null,
    val zoneId: String? = null,
    val productId: String? = null,
    val rssi: Int? = null,
    val readsCount: Int = 1,
    val antenna: Int? = null,
    val user: String? = null,
    val reader: String? = null,
    val unexpected: Boolean = false,
    val notes: String? = null
)

data class BatchScanRequest(
    val tags: List<TagData>,
    val placeId: String? = null,
    val zoneId: String? = null,
    val user: String? = null,
    val reader: String? = null
)

data class TagData(
    val epc: String,
    val tid: String? = null,
    val productId: String? = null,
    val rssi: Int? = null,
    val readsCount: Int = 1,
    val antenna: Int? = null,
    val unexpected: Boolean = false
)

// Response Models
data class ItemResponse(
    val item_id: String,
    val tid: String?,
    val date_creation: String?,
    val date_lastseen: String?,
    val place_last: String?,
    val zone_last: String?,
    val item_product_id: String?,
    val nfc_uid: String?
)

data class MovementResponse(
    val mov_id: Int,
    val mov_epc: String,
    val mov_dest_place: String?,
    val mov_dest_zone: String?,
    val mov_timestamp: String?,
    val mov_unexpected: Boolean,
    val mov_readscount: Int?,
    val mov_rssiavg: String?,
    val mov_user: String?,
    val mov_reader: String?,
    val mov_antenna: Int?,
    val place_name: String?,
    val zone_name: String?
)

data class ScanResponse(
    val success: Boolean,
    val item: ItemResponse,
    val movement: MovementResponse
)

data class PlaceResponse(
    val place_id: String,
    val place_name: String?,
    val place_type: String?
)

data class ZoneResponse(
    val zone_id: String,
    val zone_name: String?,
    val zone_type: String?
)

data class ProductResponse(
    val product_id: String,
    val fld01: String?,
    val fld02: String?,
    val fld03: String?,
    val fld04: String?,
    val fld05: String?,
    val fldd01: String?
)

data class ProductLabelResponse(
    @SerializedName("field_name") val field_name: String,
    @SerializedName("label_text") val label_text: String?,
    @SerializedName("label_id") val label_id: Int? = null
)

// Auth Models
data class LoginRequest(
    val username: String,
    val password: String
)

data class LoginResponse(
    val success: Boolean,
    val user: UserResponse
)

data class UserResponse(
    val user_id: String,
    val user_name: String?,
    val user_role: String?,
    val usr_def_place: String,
    val usr_def_zone: String?,
    val place_details: PlaceDetails?,
    /** Funzioni mobile abilitate (functions.fun_label); null se l'utente non ne ha di configurate. */
    val mobile_functions: List<String>? = null
)

data class PlaceDetails(
    val place_id: String?,
    val place_name: String?,
    val place_type: String?
)

// Inventory Models
data class InventoryResponse(
    val inv_id: Int,
    val inv_name: String,
    val inv_note: String?,
    val inv_state: String,
    val inv_place_id: String,
    val inv_start_date: String,
    val items_count: Int,
    val inv_chk_id: Int? = 0,  // Per determinare modalità Checklist
    val inv_last: Boolean? = false,  // Per determinare modalità Stock
    val inv_type: Int? = null  // 1=From Place/Zones, 2=From Checklist(SKU), 3=From Checklist(EPC), 4=No Check
)

data class InventoryDetailResponse(
    val inv_id: Int,
    val inv_name: String,
    val inv_note: String?,
    val inv_state: String,
    val inv_place_id: String,
    val place_name: String?,
    val inv_start_date: String,
    val items_count: Int
)

data class InventoryItemResponse(
    val invitem_id: Int,
    val inventory_id: Int,
    val item_epc: String,
    val scan_timestamp: String,
    val epc: String?,
    val place_last: String?,
    val zone_last: String?,
    val item_product_id: String?
)

data class ScanToInventoryRequest(
    val epc: String,
    val mode: String? = null,
    val placeId: String? = null,
    val zoneId: String? = null,
    val productFilters: Map<String, String>? = null,
    val status: String? = null  // "expected" o "unexpected"
)

data class BatchScanToInventoryRequest(
    val epcs: List<String>,
    val mode: String? = null,
    val placeId: String? = null,
    val zoneId: String? = null,
    val productFilters: Map<String, String>? = null
)

data class BatchScanToInventoryResponse(
    val success: Boolean,
    val processedCount: Int,
    val counters: InventoryCounters?
)

data class InventoryCounters(
    val expectedCount: Int,
    val unexpectedCount: Int,
    val lostCount: Int,
    val ignoredCount: Int = 0
)

data class ScanToInventoryResponse(
    val success: Boolean,
    val item: InventoryItemResponse?,
    val totalCount: Int,
    val isNew: Boolean,
    val epc: String?,
    val productId: String?,
    val status: String?,
    val counters: InventoryCounters?
)

// Inventory Expectations Models (per logica Expected/Unexpected/Lost)
data class ChecklistProductInfo(
    val ckp_product_id: String,
    val ckp_qta: Int
)

data class InventoryExpectationsResponse(
    val mode: String,                           // "normal", "checklist", "last_place"
    val totalExpected: Int,
    val expectedItems: List<String>,            // Per last-place mode: lista di EPCs
    val checklistProducts: List<ChecklistProductInfo>  // Per checklist mode
)

data class InventoryItemDetail(
    val epc: String,
    val product_id: String?,
    val fld01: String?,
    val fld02: String?,
    val fld03: String?,
    val fldd01: String?,
    val inv_expected: Boolean? = null,
    val inv_unexpected: Boolean? = null,
    val inv_lost: Boolean? = null,
    val place_last: String? = null,
    val zone_last: String? = null,
    val movCount: Int = 0
)

data class InventoryCountersResponse(
    val total_count: Int,       // Totale di tutti i tag in inventory_items
    val expected_count: Int,
    val unexpected_count: Int,
    val lost_count: Int
)

data class InventoryEpcItem(
    val int_epc: String,
    val inv_lost: Boolean
)

data class ItemHistoryResponse(
    val mov_id: Int,
    val mov_epc: String,
    val mov_timestamp: String,
    val mov_dest_place: String?,
    val mov_dest_zone: String?,
    val place_name: String?,
    val zone_name: String?,
    val reference_desc: String?,
    val mov_user: String?,
    val mov_ref: String?,
    val mov_notes: String?
)

data class CreateInventoryRequest(
    val name: String,
    val note: String?,
    val placeId: String,
    val invChkId: Int = 0,           // ID checklist (0 se non da checklist)
    val invZones: String? = null,    // Zone separate da virgola - DEPRECATED
    val invDetPlace: String? = null, // Place per detected items
    val invDetZone: String? = null,  // Zone per detected items
    val invMisPlace: String? = null, // Place per missed items
    val invMisZone: String? = null,  // Zone per missed items
    val invLast: Boolean = false,    // true se inventario da giacenza RFID
    val invLastPlace: String? = null, // Place per inventario da giacenza
    val invLastZones: String? = null  // Zone per inventario da giacenza (separate da virgola)
)

// Checklist from Scan Models
data class ChecklistScanItem(val epc: String, val product_id: String?)
data class CreateChecklistFromScanRequest(val chk_code: String, val chk_notes: String?, val chk_zone: String?, val items: List<ChecklistScanItem>)
data class CreateChecklistFromScanResponse(val success: Boolean, val chk_id: Int?, val items_count: Int?, val products_count: Int?)

data class MovementCountItem(val epc: String, val count: Int)

// Encoding: associa un EPC a un prodotto in Items
// (placeId/zoneId null = il backend non modifica la posizione di un item esistente)
data class UpsertItemRequest(
    val epc: String,
    val productId: String,
    val placeId: String? = null,
    val zoneId: String? = null,
    val tid: String? = null
)

data class SgtinConfigResponse(val company_prefix: String?, val company_prefix_length: Int?)

// Transfer Models
data class TransferRequest(val place_id: String, val zone_id: String, val epcs: List<String>, val mov_ref: String? = null, val mov_user: String? = null)
data class TransferResponse(val success: Boolean, val transferred_count: Int?)

// Letture Models
data class LettureInitRequest(val userId: String, val checklistMode: String, val checklistCode: String? = null)
data class LettureInitResponse(val success: Boolean, val mode: String, val totalExpected: Int, val chkId: Int?)
data class LettureCountersResponse(val total_count: Int, val expected_count: Int, val unexpected_count: Int, val lost_count: Int)
data class LettureBatchScanRequest(
    val userId: String,
    val epcs: List<String>,
    val checklistMode: String,
    val chkId: Int? = null,
    val mode: String? = null,
    val placeId: String? = null,
    val zoneId: String? = null,
    val shipping: Boolean = false
)
data class LettureBatchScanResponse(val success: Boolean, val processedCount: Int, val counters: InventoryCounters?)
/** mode: "epc", "sku" oppure null se la checklist è vuota */
data class ShippingChecklistResponse(val chk_id: Int, val chk_code: String, val mode: String?, val total_expected: Int)

data class LettureCommitRequest(
    val userId: String,
    val registraTransferimento: Boolean,
    val destPlaceId: String? = null,
    val destZoneId: String? = null,
    val riferimento: String? = null,
    val note: String? = null,
    val readerName: String? = null,
    val registraSoloExpected: Boolean = true
)
data class LettureCommitResponse(val success: Boolean, val processedCount: Int, val message: String? = null)

data class LettureItemResponse(
    val epc: String,
    val inv_expected: Boolean?,
    val inv_unexpected: Boolean?,
    val inv_lost: Boolean?,
    val product_id: String?,
    val fld01: String?,
    val fld02: String?,
    val fld03: String?,
    val fldd01: String?,
    /** wor_attr1 del work order (solo Shipping) */
    val attr1: String? = null
)

// Log Models
data class AppLogRequest(val userId: String, val logText: String)

// Checklist Models
data class ChecklistResponse(
    val chk_id: Int,
    val chk_code: String?,
    val chk_place: String?,
    val chk_zone: String?,
    val chk_notes: String?,
    val chk_creationdate: String?
)

data class CreateInventoryResponse(
    val success: Boolean,
    val inventory: InventoryResponse?,
    val error: String?
)

data class ClearInventoryResponse(
    val success: Boolean,
    val message: String,
    val itemsRemoved: Int
)

data class CloseInventoryResponse(
    val success: Boolean,
    val inventory: InventoryResponse?
)

data class DeleteInventoryResponse(
    val success: Boolean,
    val message: String
)

interface ApiService {
    // Log Endpoint
    @POST("api/log")
    suspend fun postLog(@Body request: AppLogRequest): Response<Map<String, Any>>

    // Auth Endpoints
    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequest): Response<LoginResponse>

    @POST("api/auth/register")
    suspend fun register(@Body request: Map<String, String>): Response<Map<String, Any>>

    @GET("api/auth/validate/{username}")
    suspend fun validateUser(@Path("username") username: String): Response<Map<String, Any>>

    // Inventories Endpoints
    @GET("api/inventories/open/{placeId}")
    suspend fun getOpenInventories(@Path("placeId") placeId: String): Response<List<InventoryResponse>>

    @GET("api/inventories/{invId}")
    suspend fun getInventoryById(@Path("invId") invId: Int): Response<InventoryDetailResponse>

    @GET("api/inventories/{invId}/items")
    suspend fun getInventoryItems(@Path("invId") invId: Int): Response<List<InventoryItemResponse>>

    @GET("api/inventories/{invId}/items-details")
    suspend fun getInventoryItemsDetails(@Path("invId") invId: Int): Response<List<InventoryItemDetail>>

    @GET("api/inventories/{invId}/count")
    suspend fun getInventoryItemsCount(@Path("invId") invId: Int): Response<Map<String, Int>>

    @GET("api/inventories/{invId}/stats")
    suspend fun getInventoryStats(@Path("invId") invId: Int): Response<Map<String, Any>>

    @GET("api/inventories/{invId}/counters")
    suspend fun getInventoryCounters(@Path("invId") invId: Int): Response<InventoryCountersResponse>

    @GET("api/inventories/{invId}/epcs")
    suspend fun getInventoryEpcs(@Path("invId") invId: Int): Response<List<InventoryEpcItem>>

    @GET("api/inventories/{invId}/expectations")
    suspend fun getInventoryExpectations(@Path("invId") invId: Int): Response<InventoryExpectationsResponse>

    @POST("api/inventories/{invId}/scan")
    suspend fun addScanToInventory(
        @Path("invId") invId: Int,
        @Body request: ScanToInventoryRequest
    ): Response<ScanToInventoryResponse>

    @POST("api/inventories/{invId}/batch-scan")
    suspend fun addBatchScanToInventory(
        @Path("invId") invId: Int,
        @Body request: BatchScanToInventoryRequest
    ): Response<BatchScanToInventoryResponse>

    @POST("api/inventories")
    suspend fun createInventory(@Body request: CreateInventoryRequest): CreateInventoryResponse

    @PUT("api/inventories/{invId}/state")
    suspend fun updateInventoryState(
        @Path("invId") invId: Int,
        @Body request: Map<String, String>
    ): Response<Map<String, Any>>

    @DELETE("api/inventories/{invId}/items")
    suspend fun clearInventory(@Path("invId") invId: Int): ClearInventoryResponse

    @PUT("api/inventories/{invId}/close")
    suspend fun closeInventory(@Path("invId") invId: Int): CloseInventoryResponse

    @DELETE("api/inventories/{invId}")
    suspend fun deleteInventory(@Path("invId") invId: Int): DeleteInventoryResponse

    // Checklist Endpoints
    @GET("api/checklist")
    suspend fun getChecklists(@Query("type") type: String? = null): Response<List<ChecklistResponse>>

    @GET("api/checklist/{id}")
    suspend fun getChecklistById(@Path("id") id: Int): Response<ChecklistResponse>

    @POST("api/checklist/create-from-scan")
    suspend fun createChecklistFromScan(@Body body: CreateChecklistFromScanRequest): Response<CreateChecklistFromScanResponse>

    // Transfer Endpoint
    @POST("api/rfid/transfer")
    suspend fun transferTags(@Body body: TransferRequest): Response<TransferResponse>

    // Letture Endpoints
    @POST("api/letture/init")
    suspend fun initLettureSession(@Body request: LettureInitRequest): Response<LettureInitResponse>

    @GET("api/letture/shipping-checklist")
    suspend fun getShippingChecklist(@Query("code") code: String): Response<ShippingChecklistResponse>

    @GET("api/letture/counters")
    suspend fun getLettureCounters(@Query("userId") userId: String): Response<LettureCountersResponse>

    @GET("api/letture/items")
    suspend fun getLettureItems(
        @Query("userId") userId: String,
        @Query("woNumber") woNumber: String? = null
    ): Response<List<LettureItemResponse>>

    @POST("api/letture/batch-scan")
    suspend fun lettureBatchScan(@Body request: LettureBatchScanRequest): Response<LettureBatchScanResponse>

    @DELETE("api/letture/clear")
    suspend fun clearLettureSession(
        @Query("userId") userId: String,
        @Query("checklistMode") checklistMode: String? = null,
        @Query("chkId") chkId: Int? = null
    ): Response<Map<String, Any>>

    @POST("api/letture/commit")
    suspend fun commitLettureSession(@Body request: LettureCommitRequest): Response<LettureCommitResponse>

    // RFID Endpoints
    @POST("api/rfid/scan")
    suspend fun recordScan(@Body request: ScanRequest): Response<ScanResponse>

    @POST("api/rfid/batch-scan")
    suspend fun recordBatchScan(@Body request: BatchScanRequest): Response<Map<String, Any>>

    @GET("api/rfid/movements")
    suspend fun getRecentMovements(
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0
    ): Response<List<MovementResponse>>

    @GET("api/rfid/movements/{epc}")
    suspend fun getMovementsByEpc(
        @Path("epc") epc: String,
        @Query("limit") limit: Int = 100
    ): Response<List<MovementResponse>>

    @GET("api/rfid/movements/unexpected")
    suspend fun getUnexpectedMovements(
        @Query("limit") limit: Int = 50
    ): Response<List<MovementResponse>>

    // Items Endpoints
    @GET("api/items")
    suspend fun getAllItems(
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0
    ): Response<List<ItemResponse>>

    @GET("api/items/{epc}")
    suspend fun getItemByEpc(@Path("epc") epc: String): Response<ItemResponse>

    @GET("api/encoding/sgtin")
    suspend fun getSgtinConfig(@Query("username") username: String): Response<SgtinConfigResponse>

    @POST("api/items")
    suspend fun upsertItem(@Body request: UpsertItemRequest): Response<ItemResponse>

    @GET("api/items/{epc}/history")
    suspend fun getItemHistory(@Path("epc") epc: String): Response<List<ItemHistoryResponse>>

    @POST("api/items/movements/count-batch")
    suspend fun getMovementCountBatch(@Body body: Map<String, List<String>>): Response<List<MovementCountItem>>

    @GET("api/items/place/{placeId}")
    suspend fun getItemsByPlace(@Path("placeId") placeId: String): Response<List<ItemResponse>>

    @GET("api/items/zone/{zoneId}")
    suspend fun getItemsByZone(@Path("zoneId") zoneId: String): Response<List<ItemResponse>>

    @GET("api/items/product/{productId}")
    suspend fun getItemsByProduct(@Path("productId") productId: String): Response<List<ItemResponse>>

    // Places Endpoints
    @GET("api/places")
    suspend fun getAllPlaces(): Response<List<PlaceResponse>>

    @GET("api/places/{id}")
    suspend fun getPlaceById(@Path("id") id: String): Response<PlaceResponse>

    // Zones Endpoints
    @GET("api/zones")
    suspend fun getAllZones(): Response<List<ZoneResponse>>

    @GET("api/zones/{id}")
    suspend fun getZoneById(@Path("id") id: String): Response<ZoneResponse>

    // Products Endpoints
    @GET("api/products")
    suspend fun getAllProducts(): Response<List<ProductResponse>>

    @GET("api/products/labels")
    suspend fun getProductLabels(): Response<List<ProductLabelResponse>>

    @GET("api/products/{id}")
    suspend fun getProductById(@Path("id") id: String): Response<ProductResponse>
}
