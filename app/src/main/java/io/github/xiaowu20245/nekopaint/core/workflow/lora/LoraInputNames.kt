package io.github.xiaowu20245.nekopaint.core.workflow.lora

/**
 * 常见 LoRA 节点里“文件名字段”的命名规则。
 *
 * 这些字段都指向 ComfyUI 的 `loras` 目录；只用于补全下拉选项和 LoRA 编辑器识别，
 * 不代表节点一定支持增删。
 */
object LoraInputNames {

    private val nameInputs = setOf(
        "lora_name",
        "lora_01",
        "lora_02",
        "lora_03",
        "lora_04",
    )

    private val nameInputPatterns = listOf(
        Regex("^lora_name_\\d+$"),
        Regex("^lora_name\\d+$"),
        Regex("^lora_\\d+$"),
        Regex("^lora_\\d+_name$"),
    )

    fun isLoraName(inputName: String): Boolean =
        inputName in nameInputs || nameInputPatterns.any { it.matches(inputName) }

    fun isStackString(inputName: String): Boolean = inputName == "lora_str"
}
