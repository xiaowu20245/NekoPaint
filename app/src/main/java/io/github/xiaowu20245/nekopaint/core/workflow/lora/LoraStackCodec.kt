package io.github.xiaowu20245.nekopaint.core.workflow.lora

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/**
 * WeiLin LoRA 堆的序列化格式：
 * `[{"lora":"Anima\\x.safetensors","name":"x.safetensors","weight":1.0,"text_encoder_weight":1.0}]`
 *
 * 兼容对象形式 `{"lora":[...],"temp_lora":[...]}`，但写回时统一为数组。
 * 解析失败返回 null，由界面回退到原始文本，避免静默丢数据。
 */
object LoraStackCodec {

    data class Item(
        val file: String,
        val name: String,
        val modelStrength: Double,
        val clipStrength: Double,
        val hidden: Boolean,
        val extra: Map<String, JsonElement>,
    )

    fun parse(raw: String): List<Item>? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val root = runCatching { Json.parseToJsonElement(trimmed) }.getOrNull() ?: return null
        val array = when (root) {
            is JsonArray -> root
            is JsonObject -> root["lora"] as? JsonArray ?: return null
            else -> return null
        }
        return array.map { element ->
            val item = element as? JsonObject ?: return null
            val file = item.stringValue("lora")
                ?: item.stringValue("name")
                ?: return null
            if (file.isBlank()) return null
            Item(
                file = file,
                name = item.stringValue("name") ?: file,
                modelStrength = item.doubleValue("weight") ?: 1.0,
                clipStrength = item.doubleValue("text_encoder_weight") ?: 1.0,
                hidden = item.booleanValue("hidden") ?: false,
                extra = item,
            )
        }
    }

    fun encode(items: List<Item>): String = buildJsonArray {
        items.forEach { item ->
            add(
                buildJsonObject {
                    item.extra.forEach { (key, value) -> put(key, value) }
                    put("lora", JsonPrimitive(item.file))
                    put("name", JsonPrimitive(item.name))
                    put("weight", JsonPrimitive(item.modelStrength.takeIf { it.isFinite() } ?: 1.0))
                    put("text_encoder_weight", JsonPrimitive(item.clipStrength.takeIf { it.isFinite() } ?: 1.0))
                    put("hidden", JsonPrimitive(item.hidden))
                },
            )
        }
    }.toString()

    fun isValid(raw: String): Boolean = parse(raw) != null

    fun newItem(file: String): Item = Item(
        file = file,
        name = file,
        modelStrength = 1.0,
        clipStrength = 1.0,
        hidden = false,
        extra = emptyMap(),
    )

    private fun JsonObject.stringValue(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.doubleValue(key: String): Double? =
        (this[key] as? JsonPrimitive)?.let { primitive ->
            (primitive.doubleOrNull ?: primitive.contentOrNull?.toDoubleOrNull())
                ?.takeIf { it.isFinite() }
        }

    private fun JsonObject.booleanValue(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull
}
