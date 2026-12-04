package io.github.xiaowu20245.nekopaint.data.repository

import io.github.xiaowu20245.nekopaint.core.model.workflow.WorkflowTemplate
import java.io.File

/**
 * 模板目录的内存读盘缓存：文件大小与修改时间未变化时直接命中，
 * 避免切回工作流列表或刷新兼容性时重复读盘、JSON 解码和计算 SHA-256。
 */
internal class WorkflowTemplateProfileCache {

    private data class FileSignature(
        val profileLastModified: Long,
        val profileLength: Long,
        val apiExists: Boolean,
        val apiLastModified: Long,
        val apiLength: Long,
    ) {
        companion object {
            fun capture(dir: File): FileSignature? {
                val profileFile = File(dir, "profile.json")
                if (!profileFile.exists()) return null
                val apiFile = File(dir, "api.json")
                return FileSignature(
                    profileLastModified = profileFile.lastModified(),
                    profileLength = profileFile.length(),
                    apiExists = apiFile.exists(),
                    apiLastModified = if (apiFile.exists()) apiFile.lastModified() else -1L,
                    apiLength = if (apiFile.exists()) apiFile.length() else -1L,
                )
            }
        }
    }

    private data class CachedEntry(
        val signature: FileSignature,
        val template: WorkflowTemplate,
    )

    private val entries = mutableMapOf<String, CachedEntry>()

    @Synchronized
    fun getOrLoad(
        dir: File,
        loader: () -> WorkflowTemplate?,
    ): WorkflowTemplate? {
        val signature = FileSignature.capture(dir)
        if (signature == null) {
            entries.remove(dir.name)
            return null
        }
        val cached = entries[dir.name]
        if (cached != null && cached.signature == signature) {
            return cached.template
        }
        val loaded = loader()
        if (loaded == null) {
            entries.remove(dir.name)
            return null
        }
        // 以加载完成后的文件签名为准，确保与返回的模板快照严格对齐。
        val postSignature = FileSignature.capture(dir) ?: signature
        entries[dir.name] = CachedEntry(postSignature, loaded)
        return loaded
    }

    @Synchronized
    fun invalidate(templateId: String) {
        entries.remove(templateId)
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }
}
