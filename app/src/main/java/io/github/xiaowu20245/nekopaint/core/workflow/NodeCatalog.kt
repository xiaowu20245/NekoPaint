package io.github.xiaowu20245.nekopaint.core.workflow

import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterConstraints
import io.github.xiaowu20245.nekopaint.core.model.workflow.ParameterType
import io.github.xiaowu20245.nekopaint.core.network.NodeInfoDto
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

data class InputSchema(
    val type: ParameterType,
    val constraints: ParameterConstraints = ParameterConstraints(),
    val defaultText: String? = null,
)

class NodeCatalog(
    internal val nodes: Map<String, NodeInfoDto>,
) {

    fun contains(classType: String): Boolean = classType in nodes

    fun requiredInputNames(classType: String): Set<String> =
        nodes[classType]?.input?.required?.keys.orEmpty()

    fun inputSchema(classType: String, inputName: String): InputSchema? {
        val node = nodes[classType] ?: return null
        val raw = node.input?.required?.get(inputName)
            ?: node.input?.optional?.get(inputName)
            ?: return null
        return parseSchema(raw)
    }

    fun missingTypes(classTypes: Collection<String>): List<String> =
        classTypes.filterNot { it in nodes }.distinct().sorted()

    /** 读取 `/object_info` 节点的 RETURN_TYPES，用于识别 VIDEO / AUDIO / MESH 等非生图工作流。 */
    fun outputTypes(classType: String): Set<String> =
        nodes[classType]
            ?.output
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.uppercase() }
            ?.filter { it.isNotEmpty() }
            ?.toSet()
            .orEmpty()

    /** 读取节点必填/可选输入中声明的类型名（非枚举数组）。 */
    fun inputTypes(classType: String): Set<String> {
        val input = nodes[classType]?.input ?: return emptySet()
        return (input.required.values + input.optional.values)
            .mapNotNull { element ->
                val array = element as? JsonArray ?: return@mapNotNull null
                (array.getOrNull(0) as? JsonPrimitive)?.contentOrNull?.trim()?.uppercase()
            }
            .filter { it.isNotEmpty() }
            .toSet()
    }

    private fun parseSchema(raw: JsonElement): InputSchema {
        val array = raw as? JsonArray ?: return InputSchema(ParameterType.UNKNOWN)
        val typeElement = array.getOrNull(0) ?: return InputSchema(ParameterType.UNKNOWN)
        val options = array.getOrNull(1) as? JsonObject

        // 普通枚举是 ["a","b"]；0.27 的模型列表是 {"value":["a","b"],"Count":2}。
        val optionsList = when (typeElement) {
            is JsonArray -> typeElement.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            is JsonObject -> (typeElement["value"] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                .orEmpty()

            else -> emptyList()
        }

        val typeName = (typeElement as? JsonPrimitive)?.contentOrNull
        val type = when {
            optionsList.isNotEmpty() -> ParameterType.ENUM
            typeName == "INT" -> ParameterType.INT
            typeName == "FLOAT" -> ParameterType.FLOAT
            typeName == "BOOLEAN" -> ParameterType.BOOLEAN
            typeName == "STRING" -> ParameterType.MULTILINE_TEXT
            typeName == "IMAGE" || typeName == "MASK" -> ParameterType.IMAGE
            else -> ParameterType.UNKNOWN
        }

        val defaultText = options?.get("default")?.toDisplayText()
        val rawMin = options?.get("min")?.asDoubleOrNull()
        val rawMax = options?.get("max")?.asDoubleOrNull()
        val (min, max) = if (rawMin != null && rawMax != null && rawMin > rawMax) {
            null to null
        } else {
            rawMin to rawMax
        }
        val step = options?.get("step")?.asDoubleOrNull()?.takeIf { it > 0.0 }

        return InputSchema(
            type = type,
            constraints = ParameterConstraints(
                min = min,
                max = max,
                step = step,
                options = optionsList,
            ),
            defaultText = defaultText,
        )
    }
}

private fun JsonElement.asDoubleOrNull(): Double? = when (this) {
    is JsonPrimitive -> doubleOrNull?.takeIf { it.isFinite() }
    else -> null
}

private fun JsonElement.toDisplayText(): String? = when (this) {
    is JsonPrimitive -> when {
        booleanOrNull != null -> booleanOrNull.toString()
        isString -> contentOrNull
        else -> contentOrNull
    }

    else -> toString()
}
