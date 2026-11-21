package io.github.xiaowu20245.nekopaint.core.network

import io.github.xiaowu20245.nekopaint.core.network.PromptRequestDto
import io.github.xiaowu20245.nekopaint.core.network.PromptResponseDto
import kotlinx.serialization.json.JsonElement
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

interface ComfyApi {

    @GET("system_stats")
    suspend fun systemStats(): SystemStatsDto

    @GET("object_info")
    suspend fun objectInfo(): Map<String, NodeInfoDto>

    @GET("models")
    suspend fun modelFolders(): JsonElement

    @GET("models/{folder}")
    suspend fun models(@Path("folder") folder: String): JsonElement

    @POST("prompt")
    suspend fun submitPrompt(@Body body: PromptRequestDto): Response<PromptResponseDto>

    @GET("queue")
    suspend fun queue(): QueueDto

    @GET("history")
    suspend fun history(@Query("max_items") maxItems: Int? = null): Map<String, HistoryItemDto>

    /** ComfyUI 支持按 promptId 定向查询；用于 unknown 恢复时避免分页遗漏。 */
    @GET("history/{promptId}")
    suspend fun historyItem(
        @Path("promptId") promptId: String,
    ): Response<Map<String, HistoryItemDto>>

    @POST("history")
    suspend fun updateHistory(@Body body: HistoryOperationDto): Response<Unit>

    @POST("interrupt")
    suspend fun interrupt(@Body body: InterruptRequestDto): Response<Unit>

    @POST("queue")
    suspend fun updateQueue(@Body body: QueueOperationDto): Response<Unit>

    /** ComfyUI 0.27.0 已验证：POST /free 返回 200 空体，用于卸载模型并释放显存。 */
    @POST("free")
    suspend fun freeMemory(@Body body: FreeMemoryRequestDto): Response<Unit>

    @Multipart
    @POST("upload/image")
    suspend fun uploadImage(
        @Part image: MultipartBody.Part,
        @Part("type") type: RequestBody,
        @Part("overwrite") overwrite: RequestBody,
    ): UploadImageDto
}
