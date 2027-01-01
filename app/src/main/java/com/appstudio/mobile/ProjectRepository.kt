package com.appstudio.mobile

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Local, per-project storage. Each project owns its HTML document and visual blocks,
 * so switching projects never overwrites another project's work.
 */
data class StudioAppSettings(
    val darkMode: Boolean = false,
    val fontScale: Float = 1f,
    val appSoundEnabled: Boolean = true,
    val backgroundMusicRef: String = "",
    val backgroundMusicEnabled: Boolean = false,
    val backgroundMusicLoop: Boolean = true,
    val backgroundMusicVolume: Float = 0.7f,
    val showSettingsButton: Boolean = true,
    val backgroundImageRef: String = "",
    val backgroundImageFit: String = "cover",
    val buttonShape: String = "rounded",
    val buttonEffect: String = "raised",
    val buttonRadius: Int = 14,
    val buttonDepth: Int = 6,
    val buttonShadowIntensity: Float = 0.35f,
    val buttonLightAngle: Int = 135,
    val buttonGradientEnabled: Boolean = true,
    val buttonBorderWidth: Int = 1,
    val buttonAnimationEnabled: Boolean = true,
    val reduceVisualEffects: Boolean = false,
    val buttonFillColor: String = "#3267E8",
    val buttonTextColor: String = "#FFFFFF",
    val buttonBorderColor: String = "#7894C8"
)

data class StudioProject(
    val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val html: String,
    val blocks: List<StudioBlock>,
    val appSettings: StudioAppSettings = StudioAppSettings()
)

data class StudioBlock(
    val id: String,
    val type: String,
    val text: String,
    val textColor: String = "#172033",
    val backgroundColor: String = "#FFFFFF",
    val fontSize: Int = 18,
    val buttonAction: String = "none",
    val buttonTarget: String = "",
    val menuGroup: String = "",
    val buttonConfirmation: String = "",
    val buttonActions: List<ButtonActionStep> = emptyList(),
    val buttonBorderColor: String = "#7894C8",
    val buttonShape: String = "rounded",
    val buttonEffect: String = "raised",
    val buttonRadius: Int = 12,
    val xDp: Int = 12,
    val yDp: Int = -1,
    val widthDp: Int = 220,
    val heightDp: Int = 54,
    val locked: Boolean = false,
    val groupId: String = "",
    val layerName: String = "",
    val visible: Boolean = true,
    val groupName: String = "",
    val groupColor: String = ""
)

private fun parseProjectBranch(json: JSONObject, depth: Int): ButtonBranchAction {
    if (depth >= 2) return ButtonBranchAction(json.optString("action", "alert"), json.optString("target", ""))
    fun children(key: String) = json.optJSONArray(key)?.let { array ->
        (0 until array.length()).mapNotNull { i -> array.optJSONObject(i)?.let { parseProjectBranch(it, depth + 1) } }
    } ?: emptyList()
    return ButtonBranchAction(
        action = json.optString("action", "alert"), target = json.optString("target", ""),
        condition = json.optString("condition", "always"), conditionMessage = json.optString("conditionMessage", ""),
        conditionValue = json.optString("conditionValue", ""), conditionFalseAction = json.optString("conditionFalseAction", "none"),
        conditionFalseTarget = json.optString("conditionFalseTarget", ""),
        conditionTrueActions = children("conditionTrueActions"), conditionFalseActions = children("conditionFalseActions")
    )
}
private fun projectBranchJson(branch: ButtonBranchAction, depth: Int = 0): JSONObject {
    val json = JSONObject().put("action", branch.action).put("target", branch.target)
    if (depth < 2) json.put("condition", branch.condition).put("conditionMessage", branch.conditionMessage)
        .put("conditionValue", branch.conditionValue).put("conditionFalseAction", branch.conditionFalseAction)
        .put("conditionFalseTarget", branch.conditionFalseTarget)
        .put("conditionTrueActions", JSONArray().apply { branch.conditionTrueActions.forEach { put(projectBranchJson(it, depth + 1)) } })
        .put("conditionFalseActions", JSONArray().apply { branch.conditionFalseActions.forEach { put(projectBranchJson(it, depth + 1)) } })
    return json
}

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
                        buttonBorderColor = block.optString("buttonBorderColor", "#7894C8").takeIf { it.matches(Regex("^#[0-9A-Fa-f]{6}$")) } ?: "#7894C8",
                        buttonShape = block.optString("buttonShape", "rounded").takeIf { it in setOf("rounded", "square", "pill", "circle") } ?: "rounded",
                        buttonEffect = block.optString("buttonEffect", "raised").takeIf { it in setOf("flat", "raised", "neumorphic", "glossy") } ?: "raised",
                        buttonRadius = block.optInt("buttonRadius", 12).coerceIn(0, 48),
                        xDp = block.optInt("xDp", 12).coerceIn(0, 400),
                        yDp = block.optInt("yDp", -1).coerceIn(-1, 1200),
                        widthDp = block.optInt("widthDp", 220).coerceIn(80, 600),
                        heightDp = block.optInt("heightDp", 54).coerceIn(36, 600),
                        locked = block.optBoolean("locked", false),
                        groupId = block.optString("groupId", ""),
                        layerName = block.optString("layerName", ""),
                        visible = block.optBoolean("visible", true),
                        groupName = block.optString("groupName", ""),
                        groupColor = block.optString("groupColor", ""),
                        fontSize = block.optInt("fontSize", 18).coerceIn(10, 48),
                        buttonAction = block.optString("buttonAction", "none"),
                        buttonTarget = block.optString("buttonTarget", ""),
                        menuGroup = block.optString("menuGroup", ""),
                        buttonConfirmation = block.optString("buttonConfirmation", ""),
                        buttonActions = block.optJSONArray("buttonActions")?.let { steps ->
                            (0 until steps.length()).mapNotNull { stepIndex ->
                                steps.optJSONObject(stepIndex)?.let { step -> ButtonActionStep(
                                    step.optString("action", "alert"),
                                    step.optString("target", ""),
                                    step.optString("condition", "always"),
                                    step.optString("conditionMessage", ""),
                                    step.optString("conditionValue", ""),
                                    step.optString("conditionFalseAction", "none"),
                                    step.optString("conditionFalseTarget", ""),
                                    step.optJSONArray("conditionTrueActions")?.let { actions ->
                                        (0 until actions.length()).mapNotNull { i -> actions.optJSONObject(i)?.let { parseProjectBranch(it, 0) } }
                                    } ?: emptyList(),
                                    step.optJSONArray("conditionFalseActions")?.let { actions ->
                                        (0 until actions.length()).mapNotNull { i -> actions.optJSONObject(i)?.let { parseProjectBranch(it, 0) } }
                                    } ?: emptyList()
                                ) }
                            }
                        } ?: emptyList()
                    )
                }
                StudioProject(
                    id = item.optString("id", UUID.randomUUID().toString()),
                    name = item.optString("name", "پروژه بدون نام"),
                    createdAt = item.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = item.optLong("updatedAt", System.currentTimeMillis()),
                    html = item.optString("html", defaultHtml()),
                    blocks = blocks,
                    appSettings = item.optJSONObject("appSettings")?.let { settings ->
                        StudioAppSettings(
                            darkMode = settings.optBoolean("darkMode", false),
                            fontScale = settings.optDouble("fontScale", 1.0).toFloat().coerceIn(0.8f, 1.4f),
                            appSoundEnabled = settings.optBoolean("appSoundEnabled", true),
                            backgroundMusicRef = settings.optString("backgroundMusicRef", ""),
                            backgroundMusicEnabled = settings.optBoolean("backgroundMusicEnabled", false),
                            backgroundMusicLoop = settings.optBoolean("backgroundMusicLoop", true),
                            backgroundMusicVolume = settings.optDouble("backgroundMusicVolume", 0.7).toFloat().coerceIn(0f, 1f),
                            showSettingsButton = settings.optBoolean("showSettingsButton", true),
                            backgroundImageRef = settings.optString("backgroundImageRef", ""),
                            backgroundImageFit = settings.optString("backgroundImageFit", "cover").takeIf { it in setOf("cover", "contain", "fill", "none") } ?: "cover",
                            buttonShape = settings.optString("buttonShape", "rounded").takeIf { it in setOf("rectangle", "rounded", "pill", "circle") } ?: "rounded",
                            buttonEffect = settings.optString("buttonEffect", "raised").takeIf { it in setOf("flat", "raised", "neumorphic", "glossy") } ?: "raised",
                            buttonRadius = settings.optInt("buttonRadius", 14).coerceIn(0, 48),
                            buttonDepth = settings.optInt("buttonDepth", 6).coerceIn(0, 16),
                            buttonShadowIntensity = settings.optDouble("buttonShadowIntensity", 0.35).toFloat().coerceIn(0f, 1f),
                            buttonLightAngle = settings.optInt("buttonLightAngle", 135).coerceIn(0, 360),
                            buttonGradientEnabled = settings.optBoolean("buttonGradientEnabled", true),
                            buttonBorderWidth = settings.optInt("buttonBorderWidth", 1).coerceIn(0, 8),
                            buttonAnimationEnabled = settings.optBoolean("buttonAnimationEnabled", true),
                            reduceVisualEffects = settings.optBoolean("reduceVisualEffects", false),
                            buttonFillColor = settings.optString("buttonFillColor", "#3267E8").takeIf { it.matches(Regex("^#[0-9A-Fa-f]{6}$")) } ?: "#3267E8",
                            buttonTextColor = settings.optString("buttonTextColor", "#FFFFFF").takeIf { it.matches(Regex("^#[0-9A-Fa-f]{6}$")) } ?: "#FFFFFF",
                            buttonBorderColor = settings.optString("buttonBorderColor", "#7894C8").takeIf { it.matches(Regex("^#[0-9A-Fa-f]{6}$")) } ?: "#7894C8"
                        )
                    } ?: StudioAppSettings()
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
                        .put("buttonBorderColor", block.buttonBorderColor)
                        .put("xDp", block.xDp).put("yDp", block.yDp)
                        .put("widthDp", block.widthDp).put("heightDp", block.heightDp)
                        .put("locked", block.locked)
                        .put("groupId", block.groupId)
                        .put("layerName", block.layerName)
                        .put("visible", block.visible)
                        .put("groupName", block.groupName)
                        .put("groupColor", block.groupColor)
                        .put("buttonShape", block.buttonShape)
                        .put("buttonEffect", block.buttonEffect)
                        .put("buttonRadius", block.buttonRadius)
                        .put("fontSize", block.fontSize)
                        .put("buttonAction", block.buttonAction)
                        .put("buttonTarget", block.buttonTarget)
                        .put("menuGroup", block.menuGroup)
                        .put("buttonConfirmation", block.buttonConfirmation)
                        .put("buttonActions", JSONArray().apply {
                            block.buttonActions.forEach { step ->
                                put(JSONObject().put("action", step.action).put("target", step.target)
                                    .put("condition", step.condition).put("conditionMessage", step.conditionMessage)
                                    .put("conditionValue", step.conditionValue)
                                    .put("conditionFalseAction", step.conditionFalseAction)
                                    .put("conditionFalseTarget", step.conditionFalseTarget)
                                    .put("conditionTrueActions", JSONArray().apply { step.conditionTrueActions.forEach { put(projectBranchJson(it)) } })
                                    .put("conditionFalseActions", JSONArray().apply { step.conditionFalseActions.forEach { put(projectBranchJson(it)) } }))
                            }
                        })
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
                    .put("appSettings", JSONObject()
                        .put("darkMode", project.appSettings.darkMode)
                        .put("fontScale", project.appSettings.fontScale.toDouble())
                        .put("appSoundEnabled", project.appSettings.appSoundEnabled)
                        .put("backgroundMusicRef", project.appSettings.backgroundMusicRef)
                        .put("backgroundMusicEnabled", project.appSettings.backgroundMusicEnabled)
                        .put("backgroundMusicLoop", project.appSettings.backgroundMusicLoop)
                        .put("backgroundMusicVolume", project.appSettings.backgroundMusicVolume.toDouble())
                        .put("showSettingsButton", project.appSettings.showSettingsButton)
                        .put("backgroundImageRef", project.appSettings.backgroundImageRef)
                        .put("backgroundImageFit", project.appSettings.backgroundImageFit)
                        .put("buttonShape", project.appSettings.buttonShape)
                        .put("buttonEffect", project.appSettings.buttonEffect)
                        .put("buttonRadius", project.appSettings.buttonRadius)
                        .put("buttonDepth", project.appSettings.buttonDepth)
                        .put("buttonShadowIntensity", project.appSettings.buttonShadowIntensity.toDouble())
                        .put("buttonLightAngle", project.appSettings.buttonLightAngle)
                        .put("buttonGradientEnabled", project.appSettings.buttonGradientEnabled)
                        .put("buttonBorderWidth", project.appSettings.buttonBorderWidth)
                        .put("buttonAnimationEnabled", project.appSettings.buttonAnimationEnabled)
                        .put("reduceVisualEffects", project.appSettings.reduceVisualEffects)
                        .put("buttonFillColor", project.appSettings.buttonFillColor)
                        .put("buttonTextColor", project.appSettings.buttonTextColor)
                        .put("buttonBorderColor", project.appSettings.buttonBorderColor))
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
            .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;")
        return """<!doctype html>
<html lang="fa" dir="rtl">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="theme-color" content="#315FEA">
<title>$safeTitle</title>
<style>
:root{font-family:Tahoma,Arial,sans-serif;color:#172033;background:#f3f6fc;font-synthesis:none}
*{box-sizing:border-box}
body{margin:0;min-height:100vh;line-height:1.8}
header{padding:28px 20px;background:linear-gradient(135deg,#172554,#315FEA);color:#fff}
header,.container{width:100%}
.topbar{max-width:980px;margin:auto;display:flex;align-items:center;justify-content:space-between;gap:16px}
.brand{font-size:20px;font-weight:800}
nav{display:flex;gap:8px;flex-wrap:wrap}
nav a{color:#eaf0ff;text-decoration:none;padding:6px 10px;border-radius:8px}
nav a:hover,nav a:focus{background:#ffffff22}
.hero{max-width:980px;margin:30px auto 0;padding:20px 0 26px}
.hero h1{font-size:clamp(28px,5vw,46px);line-height:1.35;margin:0 0 10px}
.hero p{max-width:650px;color:#e0e7ff;margin:0}
.container{max-width:980px;margin:26px auto;padding:0 18px}
.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(220px,1fr));gap:14px}
.card{background:#fff;border:1px solid #e5eaf3;border-radius:16px;padding:20px;box-shadow:0 8px 28px #1725540a}
.card h2{font-size:18px;margin:0 0 8px}
.card p{color:#64748b;margin:0}
.button{display:inline-flex;align-items:center;justify-content:center;border:0;border-radius:10px;padding:11px 18px;background:#315FEA;color:white;font:inherit;font-weight:700;cursor:pointer;text-decoration:none}
.button:focus-visible,input:focus-visible{outline:3px solid #93c5fd;outline-offset:2px}
.counter{font-size:34px;font-weight:800;margin:8px 0;color:#315FEA}
input{width:100%;margin:8px 0 12px;padding:12px;border:1px solid #cbd5e1;border-radius:10px;font:inherit}
footer{text-align:center;color:#64748b;padding:28px 16px;font-size:13px}
@media(max-width:560px){header{padding:20px 16px}.topbar{align-items:flex-start;flex-direction:column}.hero{margin-top:18px;padding:12px 0}.container{margin-top:16px;padding:0 12px}.card{padding:16px}}
</style>
</head>
<body>
<header>
  <div class="topbar">
    <div class="brand">$safeTitle</div>
    <nav aria-label="ناوبری اصلی">
      <a href="#home">خانه</a>
      <a href="#features">بخش‌ها</a>
      <a href="#contact">تماس</a>
    </nav>
  </div>
  <section class="hero" id="home">
    <h1>به $safeTitle خوش آمدید</h1>
    <p>این نقطه شروع پروژه شماست. متن‌ها، رنگ‌ها، بخش‌ها و رفتار صفحه را ویرایش کنید و نتیجه را در پیش‌نمایش ببینید.</p>
  </section>
</header>
<main class="container">
  <section class="grid" id="features" aria-label="امکانات">
    <article class="card">
      <h2>طراحی واکنش‌گرا</h2>
      <p>چیدمان صفحه با اندازه‌های مختلف نمایشگر سازگار می‌شود.</p>
    </article>
    <article class="card">
      <h2>قابل شخصی‌سازی</h2>
      <p>این کارت‌ها نمونه‌ای برای افزودن محتوا و اجزای دلخواه شما هستند.</p>
    </article>
    <article class="card">
      <h2>تعامل JavaScript</h2>
      <p>دکمه زیر یک نمونه عملکرد تعاملی در صفحه است.</p>
      <div class="counter" id="counter" aria-live="polite">0</div>
      <button class="button" id="counterButton" type="button">افزایش شمارنده</button>
    </article>
  </section>
  <section class="card" id="contact" style="margin-top:14px">
    <h2>فرم نمونه</h2>
    <p>نام خود را وارد کنید تا پیام خوش‌آمدگویی نمایش داده شود.</p>
    <label for="visitorName">نام شما</label>
    <input id="visitorName" type="text" autocomplete="name" placeholder="نام را بنویسید">
    <p id="greeting" aria-live="polite">منتظر نام شما هستیم.</p>
  </section>
</main>
<footer>ساخته‌شده با اندروید من · این متن و همه بخش‌ها قابل ویرایش هستند.</footer>
<script>
(() => {
  let count = 0;
  const counter = document.getElementById('counter');
  document.getElementById('counterButton').addEventListener('click', () => {
    count += 1;
    counter.textContent = String(count);
  });
  document.getElementById('visitorName').addEventListener('input', event => {
    const name = event.target.value.trim();
    document.getElementById('greeting').textContent =
      name ? 'سلام، ' + name + '؛ به برنامه خوش آمدید.' : 'منتظر نام شما هستیم.';
  });
})();
</script>
</body>
</html>"""
    }
}
