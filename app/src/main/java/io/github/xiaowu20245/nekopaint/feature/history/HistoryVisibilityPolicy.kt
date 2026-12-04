package io.github.xiaowu20245.nekopaint.feature.history

/**
 * 历史 temp 预览可见性。
 *
 * TEMP 筛选必须强制显示 temp 图，否则会出现“有任务卡片但没有图片”的空卡；
 * 强制值只影响当前视图，不写回全局设置。
 */
object HistoryVisibilityPolicy {

    fun effectiveShowTemp(filter: HistoryFilter, globalShowTemp: Boolean): Boolean =
        filter == HistoryFilter.TEMP || globalShowTemp

    fun isTempSwitchEnabled(filter: HistoryFilter): Boolean =
        filter != HistoryFilter.TEMP

    /**
     * 仅在存在多台主机且当前处于“全部服务器”视图时显示图片左上角主机角标；
     * 单主机或已按指定主机筛选时隐藏，减少相册网格画面遮挡。
     */
    fun shouldShowHostBadge(hostCount: Int, selectedHostId: String?): Boolean =
        hostCount > 1 && selectedHostId == null
}
