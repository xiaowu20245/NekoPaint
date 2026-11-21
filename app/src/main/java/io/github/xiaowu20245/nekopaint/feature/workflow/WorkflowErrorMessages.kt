package io.github.xiaowu20245.nekopaint.feature.workflow

import io.github.xiaowu20245.nekopaint.core.common.NekoMessage
import io.github.xiaowu20245.nekopaint.core.common.NekoMessageKey
import io.github.xiaowu20245.nekopaint.core.common.toNekoMessage

internal fun Throwable.toWorkflowMessage(fallback: NekoMessageKey): NekoMessage {
    val typed = toNekoMessage(NekoMessageKey.GENERIC_ERROR)
    return if (typed.key != NekoMessageKey.GENERIC_ERROR) {
        typed
    } else {
        NekoMessage(fallback, listOf(message ?: javaClass.simpleName))
    }
}
