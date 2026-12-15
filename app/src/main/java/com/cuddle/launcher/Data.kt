package com.cuddle.launcher

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import org.json.JSONArray
import org.json.JSONObject

data class AppInfo(
    val key: String,
    val label: String,
    val pkg: String,
    val cls: String,
    val icon: Drawable,
)

data class Sticker(
    val id: Long,
    val type: Int,
    var x: Float,
    var y: Float,
    var sizeDp: Int,
    val target: String,
    val isUrl: Boolean,
    val label: String,
)

object AppRepo {
    fun load(ctx: Context): List<AppInfo> {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != ctx.packageName }
            .map { ri ->
                val ai = ri.activityInfo
                AppInfo("${ai.packageName}/${ai.name}", ri.loadLabel(pm).toString(), ai.packageName, ai.name, ri.loadIcon(pm))
            }
            .distinctBy { it.key }
            .sortedBy { it.label.lowercase() }
    }
}

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("cuddle", Context.MODE_PRIVATE)

    var themeIndex: Int
        get() = sp.getInt("theme", 0)
        set(v) = sp.edit().putInt("theme", v).apply()
    var columns: Int
        get() = sp.getInt("columns", 4)
        set(v) = sp.edit().putInt("columns", v).apply()
    /** 0 small, 1 medium, 2 large */
    var iconSize: Int
        get() = sp.getInt("iconSize", 1)
        set(v) = sp.edit().putInt("iconSize", v).apply()
    var showLabels: Boolean
        get() = sp.getBoolean("labels", true)
        set(v) = sp.edit().putBoolean("labels", v).apply()
    var initialized: Boolean
        get() = sp.getBoolean("init", false)
        set(v) = sp.edit().putBoolean("init", v).apply()
    var askedDefault: Boolean
        get() = sp.getBoolean("askedDefault", false)
        set(v) = sp.edit().putBoolean("askedDefault", v).apply()
    var contactsDeclined: Boolean
        get() = sp.getBoolean("contactsDeclined", false)
        set(v) = sp.edit().putBoolean("contactsDeclined", v).apply()

    var homeApps: List<String>
        get() = split(sp.getString("home", "") ?: "")
        set(v) = sp.edit().putString("home", v.joinToString("|")).apply()
    var dockApps: List<String>
        get() = split(sp.getString("dock", "") ?: "")
        set(v) = sp.edit().putString("dock", v.joinToString("|")).apply()

    var stickers: List<Sticker>
        get() = try {
            val arr = JSONArray(sp.getString("stickers", "[]") ?: "[]")
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Sticker(
                    o.getLong("id"), o.getInt("type"),
                    o.getDouble("x").toFloat(), o.getDouble("y").toFloat(),
                    o.optInt("size", 88), o.getString("target"),
                    o.getBoolean("url"), o.optString("label", "")
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
        set(list) {
            val arr = JSONArray()
            list.forEach {
                arr.put(
                    JSONObject()
                        .put("id", it.id)
                        .put("type", it.type)
                        .put("x", it.x.toDouble())
                        .put("y", it.y.toDouble())
                        .put("size", it.sizeDp)
                        .put("target", it.target)
                        .put("url", it.isUrl)
                        .put("label", it.label)
                )
            }
            sp.edit().putString("stickers", arr.toString()).apply()
        }

    private fun split(s: String) = s.split("|").filter { it.isNotEmpty() }
}
