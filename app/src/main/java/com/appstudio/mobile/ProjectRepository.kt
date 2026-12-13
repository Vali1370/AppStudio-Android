package com.appstudio.mobile

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Local, per-project storage. Each project owns its HTML document and visual blocks,
 * so switching projects never overwrites another project's work.
 */
data class StudioProject(
    val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val html: String,
    val blocks: List<StudioBlock>
)

data class StudioBlock(
    val id: String,
    val type: String,
    val text: String,
    val textColor: String = "#172033",
    val backgroundColor: String = "#FFFFFF",
    val fontSize: Int = 18
)

object ProjectRepository {
    private const val PREFS = "appstudio_projects"
    private const val KEY_PROJECTS = "projects_v1"

    fun load(context: Context): List<StudioProject> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_PROJECTS, "[]") ?: "[]"
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val blocksJson = item.optJSONArray("blocks") ?: JSONArray()
                val blocks = (0 until blocksJson.length()).mapNotNull { blockIndex ->
                    val block = blocksJson.optJSONObject(blockIndex) ?: return@mapNotNull null
                    StudioBlock(
                        id = block.optString("id", UUID.randomUUID().toString()),
                        type = block.optString("type", "text"),
                        text = block.optString("text", ""),
                        textColor = block.optString("textColor", "#172033"),
                        backgroundColor = block.optString("backgroundColor", "#FFFFFF"),
                        fontSize = block.optInt("fontSize", 18).coerceIn(10, 48)
                    )
                }
                StudioProject(
                    id = item.optString("id", UUID.randomUUID().toString()),
                    name = item.optString("name", "پروژه بدون نام"),
                    createdAt = item.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = item.optLong("updatedAt", System.currentTimeMillis()),
                    html = item.optString("html", defaultHtml()),
                    blocks = blocks
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun save(context: Context, projects: List<StudioProject>) {
        val array = JSONArray()
        projects.forEach { project ->
            val blocks = JSONArray()
            project.blocks.forEach { block ->
                blocks.put(
                    JSONObject()
                        .put("id", block.id)
                        .put("type", block.type)
                        .put("text", block.text)
                        .put("textColor", block.textColor)
                        .put("backgroundColor", block.backgroundColor)
                        .put("fontSize", block.fontSize)
                )
            }
            array.put(
                JSONObject()
                    .put("id", project.id)
                    .put("name", project.name)
                    .put("createdAt", project.createdAt)
                    .put("updatedAt", project.updatedAt)
                    .put("html", project.html)
                    .put("blocks", blocks)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_PROJECTS, array.toString()).apply()
    }

    fun create(context: Context, name: String): StudioProject {
        val now = System.currentTimeMillis()
        val project = StudioProject(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            createdAt = now,
            updatedAt = now,
            html = defaultHtml(name.trim()),
            blocks = emptyList()
        )
        save(context, load(context) + project)
        return project
    }

    fun update(context: Context, updated: StudioProject) {
        val current = load(context)
        val replacement = updated.copy(updatedAt = System.currentTimeMillis())
        val next = if (current.any { it.id == replacement.id }) {
            current.map { if (it.id == replacement.id) replacement else it }
        } else {
            current + replacement
        }
        save(context, next)
    }

    fun delete(context: Context, id: String) {
        save(context, load(context).filterNot { it.id == id })
        ProjectAssets.deleteProject(context, id)
    }

    fun defaultHtml(title: String = "برنامه من"): String {
        val safeTitle = title.replace("&", "&amp;").replace("<", "&lt;")
            .replace(">", "&gt;").replace("\"", "&quot;")
        return """<!doctype html>
<html lang="fa" dir="rtl">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>$safeTitle</title>
<style>
*{box-sizing:border-box}body{font-family:sans-serif;margin:0;padding:24px;background:#f4f6fb;color:#172033}
main{max-width:720px;margin:32px auto;background:white;padding:24px;border-radius:18px;box-shadow:0 8px 30px #15254a12}
button{border:0;border-radius:10px;padding:12px 18px;background:#258DDF;color:white;font-size:16px}
</style></head>
<body><main><h1>$safeTitle</h1><p>اولین صفحه خود را در AppStudio بسازید.</p><button type="button">شروع</button></main></body></html>"""
    }
}
