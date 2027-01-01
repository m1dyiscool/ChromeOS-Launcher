package dev.magic.launcher.core.data

import android.content.Context
import dev.magic.launcher.core.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

fun AppKey.id() = "$packageName/$activity"

class LayoutRepository(context: Context) {
    private val prefs = context.getSharedPreferences("layout", Context.MODE_PRIVATE)
    val items = MutableStateFlow(runCatching { Json.decodeFromString<List<WorkspaceItem>>(prefs.getString("items", "[]")!!) }.getOrDefault(emptyList()))

    fun save(list: List<WorkspaceItem>) {
        items.value = list
        prefs.edit().putString("items", Json.encodeToString(list)).apply()
    }

    fun free(list: List<WorkspaceItem>, item: WorkspaceItem, grid: GridConfig) =
        item.column >= 0 && item.row >= 0 && item.column + item.spanX <= grid.columns && item.row + item.spanY <= grid.rows &&
            list.none { it.id != item.id && it.page == item.page && item.column < it.column + it.spanX && it.column < item.column + item.spanX &&
                item.row < it.row + it.spanY && it.row < item.row + item.spanY }

    fun place(list: List<WorkspaceItem>, item: WorkspaceItem, fromPage: Int, grid: GridConfig): WorkspaceItem {
        var page = fromPage
        while (true) {
            for (row in 0 until grid.rows) for (column in 0 until grid.columns) {
                val candidate = item.copy(page = page, column = column, row = row)
                if (free(list, candidate, grid)) return candidate
            }
            page++
        }
    }

    /** Moves apps and folders aside while the home screen hides them, and brings them back later. */
    fun showApps(show: Boolean) {
        val stash = runCatching { Json.decodeFromString<List<WorkspaceItem>>(prefs.getString("stash", "[]")!!) }.getOrDefault(emptyList())
        val (apps, others) = items.value.partition { it.app != null || it.folder != null }
        if (!show && apps.isNotEmpty()) {
            prefs.edit().putString("stash", Json.encodeToString(apps)).apply()
            save(others)
        } else if (show && stash.isNotEmpty()) {
            prefs.edit().remove("stash").apply()
            save(stash + others.filter { other -> stash.none { it.id == other.id } })
        }
    }

    /** Drops uninstalled apps and appends new ones; dock apps stay off the workspace. */
    fun sync(installed: List<AppKey>, dock: List<AppKey>, grid: GridConfig) {
        if (installed.isEmpty()) return
        var list = items.value.mapNotNull { item ->
            val folder = item.folder
            if (folder != null) item.copy(folder = folder.copy(apps = folder.apps.filter { it in installed })).takeIf { it.folder!!.apps.isNotEmpty() }
            else item.takeIf { it.app == null || (it.app in installed && it.app !in dock) }
        }
        val present = list.flatMap { it.folder?.apps ?: listOfNotNull(it.app) }.toSet()
        installed.filter { it !in present && it !in dock }.forEach {
            list = list + place(list, WorkspaceItem(it.id(), ItemType.APP, 0, 0, 0, app = it), 0, grid)
        }
        // Items left outside a shrunken grid move to the next free spot.
        list.map { it.id }.forEach { id ->
            val it = list.first { item -> item.id == id }
            val rest = list.filter { other -> other.id != id }
            if (free(rest, it, grid)) return@forEach
            val fitted = it.copy(spanX = minOf(it.spanX, grid.columns), spanY = minOf(it.spanY, grid.rows))
            list = rest + place(rest, fitted, it.page, grid)
        }
        if (list != items.value) save(list)
    }
}
