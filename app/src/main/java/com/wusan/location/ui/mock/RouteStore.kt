package com.wusan.location.ui.mock

import android.content.Context
import com.alibaba.fastjson2.JSON
import com.wusan.location.ext.jsonHistoricalRoutes
import com.wusan.location.ext.selectRoute
import com.wusan.location.ext.sharedPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import java.io.IOException

/** Uses the existing preference schema, so map editing and route playback remain compatible. */
internal object RouteStore {
    private const val DRAFT_KEY = "routeDrawingDraft"
    private val draftDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val draftScope = CoroutineScope(SupervisorJob() + draftDispatcher)

    suspend fun readDraft(context: Context): List<Pair<Double, Double>> = withContext(draftDispatcher) {
        val json = context.sharedPrefs.getString(DRAFT_KEY, null) ?: return@withContext emptyList()
        RouteFileCodec.decode(json.byteInputStream(Charsets.UTF_8)).single().route
    }

    fun writeDraft(context: Context, points: List<Pair<Double, Double>>) = draftScope.async {
        val editor = context.sharedPrefs.edit()
        if (points.isEmpty()) {
            editor.remove(DRAFT_KEY)
        } else {
            editor.putString(DRAFT_KEY, JSON.toJSONString(HistoricalRoute("draft", points)))
        }
        if (!editor.commit()) throw IOException("路线草稿保存失败")
    }

    suspend fun saveDraftAsRoute(context: Context, route: HistoricalRoute): RouteFileCodec.MergeResult =
        withContext(draftDispatcher) { mergeRoutes(context, listOf(route), clearDraft = true) }

    @Synchronized
    fun read(context: Context, initialize: Boolean = false): List<HistoricalRoute> {
        val json = context.jsonHistoricalRoutes
        if (json.isEmpty()) {
            if (!initialize) return emptyList()
            val defaults = listOf(HistoricalRoute("默认路线",
                listOf(39.908822 to 116.397465, 39.907951 to 116.397500)))
            save(context, defaults)
            return defaults
        }
        try {
            // An empty saved array is intentional; do not recreate the default route.
            if (json.trim() == "[]") return emptyList()
            return RouteFileCodec.decode(json.byteInputStream(Charsets.UTF_8))
        } catch (e: Exception) {
            throw IOException("已保存的路线无法读取，未修改原数据", e)
        }
    }

    @Synchronized
    fun import(context: Context, incoming: List<HistoricalRoute>): RouteFileCodec.MergeResult =
        mergeRoutes(context, incoming, clearDraft = false)

    @Synchronized
    private fun mergeRoutes(
        context: Context,
        incoming: List<HistoricalRoute>,
        clearDraft: Boolean
    ): RouteFileCodec.MergeResult {
        val merged = RouteFileCodec.merge(read(context), incoming)
        if (merged.added > 0 || clearDraft) save(context, merged.routes, clearDraft = clearDraft)
        return merged
    }

    @Synchronized
    fun delete(context: Context, route: HistoricalRoute): List<HistoricalRoute> {
        val routes = read(context).toMutableList()
        if (routes.remove(route)) {
            val removedSelection = route.takeUnless { it in routes }
            save(context, routes, previousSelection = removedSelection)
        }
        return routes
    }

    @Synchronized
    fun rename(context: Context, route: HistoricalRoute, name: String): List<HistoricalRoute> {
        val routes = read(context).toMutableList()
        val index = routes.indexOf(route)
        require(index >= 0) { "这条路线已更改，请重新选择" }
        val normalizedName = RouteFileCodec.normalizeName(name)
        if (normalizedName == route.name) return routes
        require(routes.none { it.name == normalizedName }) { "已有同名路线，请换一个名称" }

        val renamed = route.copy(name = normalizedName)
        routes[index] = renamed
        save(context, routes, previousSelection = route, newSelection = renamed)
        return routes
    }

    private fun save(
        context: Context,
        routes: List<HistoricalRoute>,
        previousSelection: HistoricalRoute? = null,
        newSelection: HistoricalRoute? = null,
        clearDraft: Boolean = false
    ) {
        val editor = context.sharedPrefs.edit().putString("routes", JSON.toJSONString(routes))
        if (clearDraft) editor.remove(DRAFT_KEY)
        if (previousSelection != null && context.selectRoute == previousSelection) {
            if (newSelection == null) {
                editor.remove("selectedRoute")
            } else {
                editor.putString("selectedRoute", JSON.toJSONString(newSelection))
            }
        }
        if (!editor.commit()) {
            throw IOException("路线保存失败，请检查存储空间")
        }
    }
}
