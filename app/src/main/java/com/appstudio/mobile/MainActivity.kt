package com.appstudio.mobile

import android.os.Bundle
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

private val BrandBlue = Color(0xFF258DDF)
private val DeepNavy = Color(0xFF080B55)
private val PageGray = Color(0xFFF4F4F6)

private data class CanvasBlock(
    val kind: String,
    val text: String,
    val textColor: String = "#172033",
    val backgroundColor: String = "#FFFFFF",
    val fontSize: Int = 18
)

private fun colorFromHex(value: String): Color = try {
    Color(android.graphics.Color.parseColor(value))
} catch (_: Exception) { Color(0xFF172033) }

private fun String.escapeHtml(): String = replace("&", "&amp;")
    .replace("<", "&lt;").replace(">", "&gt;")
    .replace("\"", "&quot;").replace("'", "&#39;")

private fun buildHtmlFromBlocks(blocks: List<CanvasBlock>, title: String): String {
    val safeTitle = title.escapeHtml()
    val content = blocks.joinToString("\n") { block ->
        val text = block.text.escapeHtml()
        val style = "color:${block.textColor};background-color:${block.backgroundColor};font-size:${block.fontSize}px;padding:10px 14px;border-radius:10px"
        when (block.kind) {
            "عنوان" -> "<h1 style=\"$style\">$text</h1>"
            "دکمه" -> "<button type=\"button\" style=\"$style;border:0;cursor:pointer\">$text</button>"
            "تصویر" -> { val src = if (ProjectAssets.isStoredAsset(block.text)) ProjectAssets.relativePath(block.text) else block.text; if (ProjectAssets.isStoredAsset(block.text) || block.text.startsWith("data:image/")) "<img src=\"${src.escapeHtml()}\" alt=\"تصویر انتخاب‌شده\" style=\"display:block;max-width:100%;height:auto;margin:12px auto;border-radius:12px;background:${block.backgroundColor}\">" else "<div class=\"image-placeholder\" role=\"img\" aria-label=\"$text\">$text</div>" }
            else -> "<p style=\"$style;white-space:pre-wrap;overflow-wrap:anywhere\">$text</p>"
        }
    }
    return """<!doctype html>
<html lang="fa" dir="rtl">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>$safeTitle</title>
<style>
*{box-sizing:border-box}html{min-height:100%;background:#f4f6fb}
body{margin:0;padding:24px;font-family:Tahoma,Arial,sans-serif;color:#172033;line-height:1.8}
main{width:100%;max-width:760px;min-height:240px;margin:0 auto;padding:24px;background:#fff;border-radius:18px;box-shadow:0 8px 30px #15254a12}
h1{font-size:clamp(24px,5vw,36px);margin:0 0 16px}
p{font-size:16px;white-space:pre-wrap;overflow-wrap:anywhere}
button{border:0;border-radius:10px;padding:12px 20px;background:#258DDF;color:white;font-size:16px;cursor:pointer}
.image-placeholder{min-height:150px;margin:12px 0;border:2px dashed #9bbbd5;border-radius:12px;background:#f3f8fc;display:flex;flex-direction:column;align-items:center;justify-content:center;color:#47718e;font-size:32px}
.image-placeholder span{font-size:14px}
@media(max-width:480px){body{padding:10px}main{padding:16px;border-radius:12px}}
</style></head>
<body><main>$content</main></body></html>"""
}

private fun loadCanvas(context: Context): List<CanvasBlock> {
    val raw = context.getSharedPreferences("appstudio_data", Context.MODE_PRIVATE)
        .getString("visual_canvas", "[]") ?: "[]"
    return try {
        val array = JSONArray(raw)
        (0 until array.length()).map { i ->
            val item = array.getJSONObject(i)
            CanvasBlock(
                item.optString("kind"), item.optString("text"),
                item.optString("textColor", "#172033"),
                item.optString("backgroundColor", "#FFFFFF"),
                item.optInt("fontSize", 18).coerceIn(10, 48)
            )
        }
    } catch (_: Exception) { emptyList() }
}

private fun saveCanvas(context: Context, blocks: List<CanvasBlock>) {
    val array = JSONArray()
    blocks.forEach { block ->
        array.put(JSONObject().put("kind", block.kind).put("text", block.text)
                .put("textColor", block.textColor)
                .put("backgroundColor", block.backgroundColor)
                .put("fontSize", block.fontSize))
    }
    context.getSharedPreferences("appstudio_data", Context.MODE_PRIVATE)
        .edit().putString("visual_canvas", array.toString()).apply()
}

private data class ManagedFile(
    val uri: String,
    val category: String,
    val displayName: String
)

private fun loadManagedFiles(context: Context): List<ManagedFile> {
    val raw = context.getSharedPreferences("appstudio_data", Context.MODE_PRIVATE)
        .getString("managed_files", "[]") ?: "[]"
    return try {
        val array = JSONArray(raw)
        (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            ManagedFile(
                item.getString("uri"),
                item.optString("category", "سایر"),
                item.optString("displayName", "فایل بدون نام")
            )
        }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun saveManagedFiles(context: Context, files: List<ManagedFile>) {
    val array = JSONArray()
    files.forEach { file ->
        array.put(
            JSONObject()
                .put("uri", file.uri)
                .put("category", file.category)
                .put("displayName", file.displayName)
        )
    }
    context.getSharedPreferences("appstudio_data", Context.MODE_PRIVATE)
        .edit().putString("managed_files", array.toString()).apply()
}

private fun queryDisplayName(context: Context, uri: Uri): String {
    return try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) cursor.getString(index) else null
                } else null
            } ?: (uri.lastPathSegment ?: "فایل بدون نام")
    } catch (_: Exception) {
        uri.lastPathSegment ?: "فایل بدون نام"
    }
}

private fun createLauncherIconPng(context: Context, uri: Uri): ByteArray {
    val source = context.contentResolver.openInputStream(uri)?.use {
        android.graphics.BitmapFactory.decodeStream(it)
    } ?: throw IllegalStateException("خواندن تصویر آیکون ممکن نشد.")
    try {
        require(source.width <= 8192 && source.height <= 8192) { "ابعاد تصویر آیکون بیش از حد بزرگ است." }
        val side = minOf(source.width, source.height)
        val cropped = android.graphics.Bitmap.createBitmap(
            source,
            (source.width - side) / 2,
            (source.height - side) / 2,
            side,
            side
        )
        try {
            val scaled = android.graphics.Bitmap.createScaledBitmap(cropped, 512, 512, true)
            try {
                return java.io.ByteArrayOutputStream().use { output ->
                    check(scaled.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, output)) {
                        "تبدیل تصویر آیکون ناموفق بود."
                    }
                    output.toByteArray().also {
                        require(it.size <= 2 * 1024 * 1024) { "حجم آیکون خروجی بیش از ۲ مگابایت است." }
                    }
                }
            } finally {
                if (scaled !== cropped) scaled.recycle()
            }
        } finally {
            cropped.recycle()
        }
    } finally {
        source.recycle()
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Color(0xFF315FEA),
                    onPrimary = Color.White,
                    secondary = Color(0xFF13A89E),
                    background = Color(0xFFF4F6FC),
                    surface = Color.White,
                    onSurface = Color(0xFF17233C)
                )
            ) { AppStudioApp() }
        }
    }
}

@Composable
private fun AppStudioApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var selectedTab by remember { mutableStateOf("ساخت") }
    var selectedFileType by remember { mutableStateOf("عکس") }
    var files by remember { mutableStateOf(loadManagedFiles(context)) }
    var projects by remember {
        mutableStateOf(ProjectRepository.load(context).ifEmpty {
            listOf(ProjectRepository.create(context, "پروژه من"))
        })
    }
    var activeProjectId by remember { mutableStateOf(projects.firstOrNull()?.id) }
    var projectName by remember { mutableStateOf("") }
    var showProjectDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var exportAppLabel by remember { mutableStateOf("") }
    var exportPackageId by remember { mutableStateOf("com.appstudio.generated") }
    var exportVersionName by remember { mutableStateOf("1.0.0") }
    var exportVersionCode by remember { mutableStateOf("1") }
    var exportLauncherIcon by remember { mutableStateOf<ByteArray?>(null) }
    var renameProjectId by remember { mutableStateOf<String?>(null) }
    var renameValue by remember { mutableStateOf("") }
    var showPreview by remember { mutableStateOf(false) }
    var previewDevice by remember { mutableStateOf("موبایل") }
    val activeProject = projects.firstOrNull { it.id == activeProjectId }
    var canvasBlocks by remember {
        mutableStateOf(activeProject?.blocks?.map {
            CanvasBlock(it.type, it.text, it.textColor, it.backgroundColor, it.fontSize)
        } ?: loadCanvas(context))
    }
    var selectedBlock by remember { mutableIntStateOf(-1) }
    var html by remember { mutableStateOf(activeProject?.html ?: ProjectRepository.defaultHtml()) }
    var notice by remember { mutableStateOf<String?>(null) }

    fun persistWorkspace(updatedHtml: String = html, updatedBlocks: List<CanvasBlock> = canvasBlocks) {
        val current = projects.firstOrNull { it.id == activeProjectId } ?: return
        val storedBlocks = updatedBlocks.mapIndexed { index, block ->
            val oldId = current.blocks.getOrNull(index)?.id
            StudioBlock(
                oldId ?: "block-$index-" + System.currentTimeMillis(),
                block.kind, block.text, block.textColor, block.backgroundColor, block.fontSize
            )
        }
        ProjectRepository.update(context, current.copy(html = updatedHtml, blocks = storedBlocks))
        projects = ProjectRepository.load(context)
    }

    fun openProject(project: StudioProject) {
        activeProjectId = project.id
        html = project.html
        canvasBlocks = project.blocks.map {
            CanvasBlock(it.type, it.text, it.textColor, it.backgroundColor, it.fontSize)
        }
        selectedBlock = -1
        selectedTab = "ساخت"
    }

    val fileTypes = mapOf(
        "عکس" to "image/*",
        "موسیقی" to "audio/*",
        "ویدیو" to "video/*",
        "پی‌دی‌اف" to "application/pdf",
        "فونت" to "*/*"
    )
    val visualImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= 5 * 1024 * 1024) { "حجم تصویر باید کمتر از ۵ مگابایت باشد." }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                } ?: throw IllegalStateException("خواندن تصویر ممکن نشد.")
                val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                require(mime.startsWith("image/")) { "فایل انتخاب‌شده تصویر نیست." }
                val dataUri = "data:$mime;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
                val projectId = activeProjectId ?: throw IllegalStateException("پروژه فعالی انتخاب نشده است.")
                val assetRef = ProjectAssets.storeDataUri(context, projectId, dataUri)
                val replacing = selectedBlock in canvasBlocks.indices && canvasBlocks[selectedBlock].kind == "تصویر"
                val previousRef = if (replacing) canvasBlocks[selectedBlock].text else null
                val next = if (replacing) {
                    canvasBlocks.toMutableList().also { it[selectedBlock] = it[selectedBlock].copy(text = assetRef) }
                } else canvasBlocks + CanvasBlock("تصویر", assetRef)
                if (previousRef != null) ProjectAssets.deleteAsset(context, projectId, previousRef)
                canvasBlocks = next
                if (!replacing) selectedBlock = next.lastIndex
                saveCanvas(context, next)
                persistWorkspace(updatedBlocks = next)
                notice = "تصویر به طراحی اضافه شد."
            } catch (error: Exception) {
                notice = error.localizedMessage ?: "افزودن تصویر ناموفق بود."
            }
        }
    }

    val htmlExportPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                    it.write(activeProjectId?.let { id -> ProjectAssets.exportHtml(context, id, html) } ?: html)
                }
                notice = "فایل HTML با موفقیت ذخیره شد."
            } catch (error: Exception) {
                notice = "ذخیره فایل ناموفق بود: ${error.localizedMessage ?: "خطای ناشناخته"}"
            }
        }
    }

    val launcherIconPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            try {
                val mime = context.contentResolver.getType(uri) ?: ""
                require(mime.startsWith("image/")) { "فایل انتخاب‌شده تصویر نیست." }
                exportLauncherIcon = createLauncherIconPng(context, uri)
                notice = "آیکون سفارشی برای خروجی انتخاب شد."
            } catch (error: Exception) {
                notice = error.localizedMessage ?: "انتخاب آیکون ناموفق بود."
            }
        }
    }

    val projectZipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            try {
                val project = projects.firstOrNull { it.id == activeProjectId }
                    ?: throw IllegalStateException("پروژه فعالی انتخاب نشده است.")
                val current = project.copy(html = html)
                val bytes = ProjectPackageExporter.createZip(context, current, exportAppLabel, exportPackageId, exportLauncherIcon, exportVersionName, exportVersionCode.toInt())
                context.contentResolver.openOutputStream(uri)?.use { output ->
                    output.write(bytes)
                    output.flush()
                } ?: throw IllegalStateException("ذخیره فایل ممکن نشد.")
                notice = "پروژه Android Studio به‌صورت ZIP ذخیره شد. برای ساخت APK، آن را در Android Studio باز و Build APK را اجرا کنید."
            } catch (error: Exception) {
                notice = "ساخت بسته پروژه ناموفق بود: ${error.localizedMessage ?: "خطای ناشناخته"}"
            }
        }
    }

    val htmlImportPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val imported = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                if (imported != null) {
                    html = imported
                    persistWorkspace(updatedHtml = imported)
                    notice = "فایل HTML وارد پروژه شد."
                }
            } catch (error: Exception) {
                notice = "خواندن فایل ناموفق بود: ${error.localizedMessage ?: "خطای ناشناخته"}"
            }
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { selectedUri ->
            try {
                context.contentResolver.takePersistableUriPermission(
                    selectedUri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // Some document providers do not offer persistable grants.
            }
            val newFile = ManagedFile(
                uri = selectedUri.toString(),
                category = selectedFileType,
                displayName = queryDisplayName(context, selectedUri)
            )
            if (files.none { it.uri == newFile.uri }) {
                files = files + newFile
                saveManagedFiles(context, files)
            }
            notice = "فایل به فهرست منابع اضافه شد."
        }
    }

    Scaffold(
        topBar = {
            if (!showPreview) Column(
                Modifier.fillMaxWidth().background(Color.White)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            Modifier.size(42.dp).background(
                                Brush.linearGradient(listOf(Color(0xFF315FEA), Color(0xFF13A89E))),
                                RoundedCornerShape(14.dp)
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White)
                        }
                        Column {
                            Text("اپ‌استودیو", fontSize = 20.sp, color = Color(0xFF17233C), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            Text("سازنده اپلیکیشن آفلاین", fontSize = 11.sp, color = Color(0xFF8792A8))
                        }
                    }
                    Surface(
                        onClick = { notice = "ساخت APK مستقیماً روی گوشی هنوز فعال نیست؛ خروجی ZIP قابل ساخت در Android Studio است." },
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFEEF2FF)
                    ) {
                        Row(Modifier.padding(horizontal = 13.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Android, contentDescription = null, tint = Color(0xFF315FEA), modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("خروجی", color = Color(0xFF315FEA), fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("فایل‌ها", "برنامه", "ویرایشگر", "پرداخت", "تبلیغات", "ساخت").forEach { tab ->
                        val active = selectedTab == tab
                        Surface(
                            onClick = { selectedTab = tab },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) Color(0xFF315FEA) else Color.Transparent
                        ) {
                            Text(
                                tab,
                                color = if (active) Color.White else Color(0xFF69758D),
                                fontSize = 13.sp,
                                fontWeight = if (active) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 15.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        },
        bottomBar = {
            if (!showPreview) NavigationBar(containerColor = Color.White) {
                listOf("خانه", "پروژه‌ها", "تنظیمات").forEachIndexed { index, label ->
                    val icon = when (index) {
                        0 -> Icons.Default.Home
                        1 -> Icons.Default.Folder
                        else -> Icons.Default.Settings
                    }
                    NavigationBarItem(
                        selected = selectedTab == label,
                        onClick = { selectedTab = label },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label) }
                    )
                }
            }
        }
    ) { padding ->
        when (selectedTab) {
            "فایل‌ها" -> Row(
                Modifier.fillMaxSize().padding(padding).background(PageGray)
            ) {
                Column(
                    Modifier.width(104.dp).fillMaxHeight().background(Color.White)
                ) {
                    fileTypes.keys.forEach { type ->
                        val icon = when (type) {
                            "عکس" -> Icons.Default.Image
                            "موسیقی" -> Icons.Default.MusicNote
                            "ویدیو" -> Icons.Default.VideoFile
                            "پی‌دی‌اف" -> Icons.Default.PictureAsPdf
                            else -> Icons.Default.FontDownload
                        }
                        Column(
                            Modifier.fillMaxWidth().clickable { selectedFileType = type }
                                .background(if (selectedFileType == type) Color(0xFFEAF5FF) else Color.White)
                                .padding(vertical = 13.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(icon, contentDescription = type, modifier = Modifier.size(29.dp))
                            Text(type, fontSize = 13.sp)
                        }
                    }
                }
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    val visibleFiles = files.filter { it.category == selectedFileType }
                    if (visibleFiles.isEmpty()) {
                        Text("فایلی موجود نیست.", Modifier.align(Alignment.Center))
                    } else {
                        LazyColumn(Modifier.fillMaxSize().padding(10.dp)) {
                            items(visibleFiles, key = { it.uri }) { file ->
                                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                                            Text(file.displayName, fontSize = 13.sp, maxLines = 2)
                                            Text(file.category, fontSize = 11.sp, color = Color.Gray)
                                        }
                                        IconButton(onClick = {
                                            files = files.filterNot { it.uri == file.uri }
                                            saveManagedFiles(context, files)
                                            try {
                                                context.contentResolver.releasePersistableUriPermission(
                                                    Uri.parse(file.uri),
                                                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                                                )
                                            } catch (_: Exception) { }
                                        }) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "حذف فایل")
                                        }
                                    }
                                }
                            }
                        }
                    }
                    FloatingActionButton(
                        onClick = { filePicker.launch(arrayOf(fileTypes[selectedFileType] ?: "*/*")) },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp),
                        containerColor = BrandBlue
                    ) { Icon(Icons.Default.Add, contentDescription = "افزودن فایل", tint = Color.White) }
                }
            }

            "برنامه", "پروژه‌ها" -> Column(
                Modifier.fillMaxSize().padding(padding).background(Color(0xFFF4F6FC)).padding(18.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("پروژه‌های من", color = Color(0xFF17233C), fontSize = 23.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        Text("${projects.size} پروژه ذخیره‌شده روی دستگاه", color = Color(0xFF8792A8), fontSize = 12.sp)
                    }
                    Button(
                        onClick = { showProjectDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 11.dp)
                    ) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("پروژه جدید")
                    }
                }
                if (projects.isEmpty()) {
                    Card(
                        Modifier.fillMaxWidth().padding(top = 14.dp),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, tint = Color(0xFF315FEA), modifier = Modifier.size(42.dp))
                            Spacer(Modifier.height(12.dp))
                            Text("هنوز پروژه‌ای نساخته‌اید", color = Color(0xFF17233C), fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                            Text("با ساخت یک پروژه جدید، طراحی اپ خود را شروع کنید.", color = Color(0xFF8792A8), fontSize = 12.sp)
                            Spacer(Modifier.height(14.dp))
                            OutlinedButton(onClick = { showProjectDialog = true }, shape = RoundedCornerShape(12.dp)) {
                                Icon(Icons.Default.Add, null)
                                Text("ساخت اولین پروژه")
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                        contentPadding = PaddingValues(bottom = 20.dp)
                    ) {
                        items(projects, key = { it.id }) { project ->
                            Card(
                                Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                            ) {
                                ListItem(
                                    modifier = Modifier.clickable { openProject(project) },
                                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                    headlineContent = { Text(project.name, color = Color(0xFF17233C), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold) },
                                    supportingContent = {
                                        Text(
                                            if (project.id == activeProjectId) "● پروژه فعال" else "آخرین ویرایش: " + android.text.format.DateFormat.format("yyyy/MM/dd", project.updatedAt),
                                            color = if (project.id == activeProjectId) Color(0xFF13A89E) else Color(0xFF8792A8),
                                            fontSize = 11.sp
                                        )
                                    },
                                    leadingContent = {
                                        Box(
                                            Modifier.size(44.dp).background(Color(0xFFEEF2FF), RoundedCornerShape(14.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.Android, null, tint = Color(0xFF315FEA), modifier = Modifier.size(23.dp))
                                        }
                                    },
                                    trailingContent = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(onClick = {
                                                renameProjectId = project.id
                                                renameValue = project.name
                                            }) {
                                                Icon(Icons.Default.Edit, contentDescription = "تغییر نام", tint = Color(0xFF64748B))
                                            }
                                            IconButton(onClick = {
                                                ProjectRepository.delete(context, project.id)
                                                projects = ProjectRepository.load(context)
                                                if (activeProjectId == project.id) {
                                                    val next = projects.firstOrNull()
                                                    if (next != null) openProject(next)
                                                    else {
                                                        val created = ProjectRepository.create(context, "پروژه من")
                                                        projects = ProjectRepository.load(context)
                                                        openProject(created)
                                                    }
                                                }
                                            }) {
                                                Icon(Icons.Default.Delete, contentDescription = "حذف", tint = Color(0xFFDC6470))
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            "ویرایشگر" -> VisualEditorScreen(
                onSyncHtml = {
                    html = buildHtmlFromBlocks(canvasBlocks, activeProject?.name ?: "برنامه من")
                    persistWorkspace(updatedHtml = html)
                    selectedTab = "ساخت"
                    showPreview = true
                },
                blocks = canvasBlocks,
                selectedIndex = selectedBlock,
                onPickImage = { visualImagePicker.launch("image/*") },
                onMove = { index, delta ->
                    val target = index + delta
                    if (target in canvasBlocks.indices) {
                        val next = canvasBlocks.toMutableList().apply {
                            add(target, removeAt(index))
                        }
                        canvasBlocks = next
                        selectedBlock = target
                        saveCanvas(context, next)
                        persistWorkspace(updatedBlocks = next)
                    }
                },
                onSelect = { selectedBlock = it },
                onAdd = { kind, text ->
                    val next = canvasBlocks + CanvasBlock(kind, text)
                    canvasBlocks = next
                    selectedBlock = next.lastIndex
                    saveCanvas(context, next)
                    persistWorkspace(updatedBlocks = next)
                },
                onEdit = { index, text ->
                    val next = canvasBlocks.toMutableList().also { it[index] = it[index].copy(text = text) }
                    canvasBlocks = next
                    saveCanvas(context, next)
                    persistWorkspace(updatedBlocks = next)
                },
                onStyle = { index, textColor, backgroundColor, fontSize ->
                    val next = canvasBlocks.toMutableList().also {
                        it[index] = it[index].copy(textColor = textColor, backgroundColor = backgroundColor, fontSize = fontSize.coerceIn(10, 48))
                    }
                    canvasBlocks = next
                    saveCanvas(context, next)
                    persistWorkspace(updatedBlocks = next)
                },
                onDelete = { index ->
                    val removedBlock = canvasBlocks[index]
                    if (removedBlock.kind == "تصویر" && ProjectAssets.isStoredAsset(removedBlock.text)) activeProjectId?.let { ProjectAssets.deleteAsset(context, it, removedBlock.text) }
                    val next = canvasBlocks.filterIndexed { i, _ -> i != index }
                    canvasBlocks = next
                    selectedBlock = -1
                    saveCanvas(context, next)
                    persistWorkspace(updatedBlocks = next)
                },
                modifier = Modifier.fillMaxSize().padding(padding)
            )

            "ساخت" -> {
                if (showPreview) {
                    Column(
                        Modifier.fillMaxSize().padding(padding).background(Color.White)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().background(PageGray).padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { showPreview = false }) {
                                Icon(Icons.Default.ArrowBack, contentDescription = "بازگشت به ویرایشگر")
                            }
                            Text("پیش‌نمایش", modifier = Modifier.weight(1f), fontSize = 16.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                listOf("موبایل", "تبلت", "دسکتاپ").forEach { device ->
                                    TextButton(
                                        onClick = { previewDevice = device },
                                        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            device,
                                            color = if (previewDevice == device) BrandBlue else Color.Gray,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                            IconButton(onClick = { showPreview = false }) {
                                Icon(Icons.Default.Code, contentDescription = "ویرایش HTML")
                            }
                        }
                        BoxWithConstraints(
                            modifier = Modifier.fillMaxSize().background(Color(0xFFE5E9F0)),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            val targetWidth = when (previewDevice) {
                                "تبلت" -> 768.dp
                                "دسکتاپ" -> 1024.dp
                                else -> 390.dp
                            }
                            key(activeProjectId, previewDevice) {
                                AndroidView(
                                    modifier = Modifier
                                        .width(minOf(targetWidth, maxWidth))
                                        .fillMaxHeight(),
                                factory = { viewContext ->
                                    WebView(viewContext).apply {
                                        webViewClient = WebViewClient()
                                        settings.javaScriptEnabled = true
                                        settings.domStorageEnabled = true
                                        settings.useWideViewPort = true
                                        settings.loadWithOverviewMode = false
                                        settings.builtInZoomControls = true
                                        settings.displayZoomControls = false
                                        settings.allowFileAccess = true
                                        settings.allowContentAccess = false
                                        settings.allowFileAccessFromFileURLs = false
                                        settings.allowUniversalAccessFromFileURLs = false
                                        isVerticalScrollBarEnabled = true
                                        isHorizontalScrollBarEnabled = true
                                    }
                                },
                                update = { webView ->
                                    val content = html
                                    if (webView.tag != content) {
                                        webView.tag = content
                                        webView.loadDataWithBaseURL(
                                            activeProjectId?.let { id -> ProjectAssets.previewBaseUrl(context, id) } ?: "https://appstudio.local/",
                                            content,
                                            "text/html",
                                            "UTF-8",
                                            null
                                        )
                                    }
                                }
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        Modifier.fillMaxSize().padding(padding).background(PageGray).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Card {
                            Column(Modifier.padding(16.dp)) {
                                Text("ویرایشگر HTML", fontSize = 20.sp)
                                OutlinedTextField(
                                    value = html,
                                    onValueChange = {
                                        html = it
                                        persistWorkspace(updatedHtml = it)
                                    },
                                    modifier = Modifier.fillMaxWidth().height(220.dp),
                                    label = { Text("کد HTML") }
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(onClick = { showPreview = true }) { Text("پیش‌نمایش") }
                                    OutlinedButton(onClick = { htmlExportPicker.launch("index.html") }) {
                                        Text("خروجی HTML")
                                    }
                                    OutlinedButton(onClick = {
                                        htmlImportPicker.launch(arrayOf("text/html", "text/plain", "application/xhtml+xml"))
                                    }) { Text("ورود HTML") }
                                    OutlinedButton(onClick = {
                                        exportAppLabel = activeProject?.name ?: "برنامه من"
                                        exportPackageId = "com.appstudio.generated"
                                        exportVersionName = "1.0.0"
                                        exportVersionCode = "1"
                                        exportLauncherIcon = null
                                        showExportDialog = true
                                    }) { Text("پروژه Android (ZIP)") }
                                }
                            }
                        }
                        Card {
                            Text(
                                "خروجی ZIP شامل پروژه Android Studio، پوسته WebView و صفحه HTML آفلاین است؛ برای تولید APK باید در Android Studio Build شود.",
                                Modifier.padding(16.dp)
                            )
                        }
                    }
                }
            }

            "خانه" -> Column(
                Modifier.fillMaxSize().padding(padding).background(Color(0xFFF4F6FC))
                    .verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    Modifier.fillMaxWidth().background(
                        Brush.linearGradient(listOf(Color(0xFF243FBA), Color(0xFF4779F5), Color(0xFF16A69B))),
                        RoundedCornerShape(26.dp)
                    ).padding(22.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("وقت ساختن چیزهای تازه‌ست ✨", color = Color.White, fontSize = 21.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        Text("ایده‌ات را به یک اپلیکیشن تبدیل کن؛ از طراحی صفحه تا پیش‌نمایش و خروجی اندروید.", color = Color(0xFFE7EEFF), fontSize = 13.sp, lineHeight = 21.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                onClick = { showProjectDialog = true },
                                color = Color.White,
                                shape = RoundedCornerShape(13.dp)
                            ) {
                                Row(Modifier.padding(horizontal = 15.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Add, contentDescription = null, tint = Color(0xFF315FEA), modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("شروع پروژه جدید", color = Color(0xFF315FEA), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HomeStatCard("پروژه‌ها", projects.size.toString(), Icons.Default.Folder, Modifier.weight(1f))
                    HomeStatCard("فایل‌ها", files.size.toString(), Icons.Default.PermMedia, Modifier.weight(1f))
                }
                Text("ابزارهای سریع", color = Color(0xFF17233C), fontSize = 17.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                HomeAction("مدیریت پروژه‌ها", "همه پروژه‌ها، نام‌ها و وضعیت ویرایش", Icons.Default.Apps) {
                    selectedTab = "پروژه‌ها"
                }
                HomeAction("مدیریت فایل‌ها", "عکس، موسیقی، ویدیو، PDF و فونت", Icons.Default.FolderOpen) {
                    selectedTab = "فایل‌ها"
                }
                HomeAction("ویرایشگر بصری", "ساخت صفحه با متن، تصویر و دکمه", Icons.Default.Widgets) {
                    selectedTab = "ویرایشگر"
                }
                HomeAction("کدنویسی و پیش‌نمایش", "ویرایش HTML و مشاهده نتیجه", Icons.Default.Code) {
                    selectedTab = "ساخت"
                }
            }

            else -> Column(
                Modifier.fillMaxSize().padding(padding).background(PageGray).padding(20.dp)
            ) {
                Text(selectedTab, fontSize = 24.sp)
                Text("این بخش در نسخه‌های بعدی تکمیل می‌شود.")
            }
        }
    }

    if (showProjectDialog) {
        AlertDialog(
            onDismissRequest = { showProjectDialog = false },
            title = { Text("ایجاد پروژه جدید") },
            text = {
                OutlinedTextField(
                    value = projectName,
                    onValueChange = { projectName = it },
                    label = { Text("نام پروژه") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (projectName.isNotBlank()) {
                        val created = ProjectRepository.create(context, projectName.trim())
                        projects = ProjectRepository.load(context)
                        openProject(created)
                        projectName = ""
                        showProjectDialog = false
                    }
                }) { Text("ایجاد") }
            },
            dismissButton = {
                TextButton(onClick = { showProjectDialog = false }) { Text("انصراف") }
            }
        )
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("تنظیمات خروجی اندروید") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = exportAppLabel,
                        onValueChange = { exportAppLabel = it },
                        label = { Text("نام نمایشی برنامه") },
                        supportingText = { Text("حداکثر ۴۰ نویسه") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = exportPackageId,
                        onValueChange = { exportPackageId = it },
                        label = { Text("شناسه بسته (Package ID)") },
                        supportingText = { Text("مانند com.example.myapp؛ فقط حروف لاتین، عدد و زیرخط") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = exportVersionName,
                        onValueChange = { exportVersionName = it },
                        label = { Text("نام نسخه (Version Name)") },
                        supportingText = { Text("مثلاً 1.0.0 یا 2.1-beta") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = exportVersionCode,
                        onValueChange = { exportVersionCode = it.filter(Char::isDigit).take(9) },
                        label = { Text("کد نسخه (Version Code)") },
                        supportingText = { Text("عدد مثبت؛ در هر انتشار جدید افزایش یابد.") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(onClick = { launcherIconPicker.launch("image/*") }) {
                            Icon(Icons.Default.Image, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (exportLauncherIcon == null) "انتخاب آیکون" else "تغییر آیکون")
                        }
                        if (exportLauncherIcon != null) {
                            TextButton(onClick = { exportLauncherIcon = null }) { Text("بازگشت به پیش‌فرض") }
                        }
                    }
                    Text(
                        if (exportLauncherIcon == null) "آیکون پیش‌فرض AppStudio استفاده می‌شود."
                        else "آیکون سفارشی انتخاب شده و به PNG مربعی ۵۱۲ پیکسل تبدیل می‌شود.",
                        fontSize = 12.sp,
                        color = Color.Gray
                    )
                    if (!ProjectPackageExporter.isValidPackageId(exportPackageId.trim())) {
                        Text("شناسه بسته معتبر نیست؛ باید حداقل دو بخش داشته باشد.", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                    if (!ProjectPackageExporter.isValidVersionName(exportVersionName)) {
                        Text("نام نسخه فقط شامل حروف لاتین، عدد، نقطه، خط تیره و + باشد (حداکثر ۳۲ نویسه).", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                    if (exportVersionCode.toIntOrNull()?.let { it > 0 } != true) {
                        Text("کد نسخه باید عدد صحیح مثبت باشد.", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = exportAppLabel.isNotBlank() && ProjectPackageExporter.isValidPackageId(exportPackageId.trim()) && ProjectPackageExporter.isValidVersionName(exportVersionName) && exportVersionCode.toIntOrNull()?.let { it > 0 } == true,
                    onClick = {
                        val fileName = ProjectPackageExporter.safeFileName(exportAppLabel) + ".zip"
                        showExportDialog = false
                        projectZipPicker.launch(fileName)
                    }
                ) { Text("ساخت فایل ZIP") }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) { Text("انصراف") }
            }
        )
    }

    renameProjectId?.let { id ->
        AlertDialog(
            onDismissRequest = { renameProjectId = null },
            title = { Text("تغییر نام پروژه") },
            text = {
                OutlinedTextField(
                    value = renameValue,
                    onValueChange = { renameValue = it },
                    label = { Text("نام جدید") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val current = projects.firstOrNull { it.id == id }
                    if (current != null && renameValue.isNotBlank()) {
                        ProjectRepository.update(context, current.copy(name = renameValue.trim()))
                        projects = ProjectRepository.load(context)
                    }
                    renameProjectId = null
                }) { Text("ذخیره") }
            },
            dismissButton = {
                TextButton(onClick = { renameProjectId = null }) { Text("انصراف") }
            }
        )
    }

    notice?.let { text ->
        AlertDialog(
            onDismissRequest = { notice = null },
            confirmButton = { TextButton(onClick = { notice = null }) { Text("باشه") } },
            text = { Text(text) }
        )
    }
}

@Composable
private fun HomeStatCard(title: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).background(Color(0xFFEEF2FF), RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = Color(0xFF315FEA))
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(value, fontSize = 21.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = Color(0xFF17233C))
                Text(title, fontSize = 12.sp, color = Color(0xFF8792A8))
            }
        }
    }
}

@Composable
private fun HomeAction(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).background(Color(0xFFEFF4FF), RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = Color(0xFF315FEA), modifier = Modifier.size(23.dp))
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, fontSize = 15.sp, color = Color(0xFF17233C), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                Text(subtitle, color = Color(0xFF8792A8), fontSize = 12.sp)
            }
            Icon(Icons.Default.ChevronLeft, contentDescription = null, tint = Color(0xFFAAB3C4))
        }
    }
}


@Composable
private fun VisualEditorScreen(
    onSyncHtml: () -> Unit,
    blocks: List<CanvasBlock>,
    selectedIndex: Int,
    onPickImage: () -> Unit,
    onMove: (Int, Int) -> Unit,
    onSelect: (Int) -> Unit,
    onAdd: (String, String) -> Unit,
    onEdit: (Int, String) -> Unit,
    onStyle: (Int, String, String, Int) -> Unit,
    onDelete: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier.background(PageGray).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("ویرایشگر بصری", fontSize = 22.sp, color = DeepNavy)
        Text("اجزای صفحه را اضافه و انتخاب کنید؛ تغییرات به‌صورت محلی ذخیره می‌شوند.", fontSize = 12.sp, color = Color.Gray)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { onAdd("عنوان", "عنوان جدید") }) { Text("+ متن") }
            OutlinedButton(onClick = { onAdd("دکمه", "دکمه جدید") }) { Text("+ دکمه") }
            OutlinedButton(onClick = onPickImage) { Text("+ تصویر از گالری") }
        }
        Button(onClick = onSyncHtml, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Code, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("تبدیل طراحی به HTML و مشاهده پیش‌نمایش")
        }
        Card(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("پیش‌نمایش صفحه", color = Color.Gray, fontSize = 12.sp)
                if (blocks.isEmpty()) {
                    Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                        Text("از نوار بالا یک جزء اضافه کنید.", color = Color.Gray)
                    }
                }
                blocks.forEachIndexed { index, block ->
                    val selected = selectedIndex == index
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { onSelect(index) },
                        border = if (selected) androidx.compose.foundation.BorderStroke(2.dp, BrandBlue) else null,
                        colors = CardDefaults.cardColors(
                            containerColor = if (selected) Color(0xFFEAF5FF) else Color(0xFFF7F8FA)
                        )
                    ) {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            when (block.kind) {
                                "دکمه" -> Button(
                                    onClick = { onSelect(index) },
                                    colors = ButtonDefaults.buttonColors(containerColor = colorFromHex(block.backgroundColor), contentColor = colorFromHex(block.textColor))
                                ) { Text(block.text, fontSize = block.fontSize.sp) }
                                "تصویر" -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.Image, null, tint = BrandBlue, modifier = Modifier.size(38.dp))
                                    Text(if (block.text.startsWith("data:image/") || ProjectAssets.isStoredAsset(block.text)) "تصویر انتخاب‌شده" else block.text, color = colorFromHex(block.textColor), fontSize = block.fontSize.sp, modifier = Modifier.background(colorFromHex(block.backgroundColor), RoundedCornerShape(8.dp)).padding(8.dp))
                                }
                                else -> Text(block.text, fontSize = block.fontSize.sp, color = colorFromHex(block.textColor), modifier = Modifier.background(colorFromHex(block.backgroundColor), RoundedCornerShape(8.dp)).padding(8.dp))
                            }
                        }
                    }
                }
            }
        }
        if (selectedIndex in blocks.indices) {
            var editedText by remember(selectedIndex, blocks[selectedIndex].text) {
                mutableStateOf(blocks[selectedIndex].text)
            }
            Card {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("تنظیم جزء انتخاب‌شده: ${blocks[selectedIndex].kind}")
                    val palette = listOf("#172033", "#FFFFFF", "#258DDF", "#E53935", "#2E7D32", "#7B1FA2", "#FFB300")
                    Text("رنگ متن")
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        palette.forEach { hex ->
                            Box(Modifier.size(30.dp).background(colorFromHex(hex), RoundedCornerShape(8.dp)).clickable {
                                onStyle(selectedIndex, hex, blocks[selectedIndex].backgroundColor, blocks[selectedIndex].fontSize)
                            }, contentAlignment = Alignment.Center) {
                                if (blocks[selectedIndex].textColor == hex) Icon(Icons.Default.Check, null, tint = if (hex == "#FFFFFF" || hex == "#FFB300") Color.Black else Color.White, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                    Text("رنگ پس‌زمینه")
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        palette.forEach { hex ->
                            Box(Modifier.size(30.dp).background(colorFromHex(hex), RoundedCornerShape(8.dp)).clickable {
                                onStyle(selectedIndex, blocks[selectedIndex].textColor, hex, blocks[selectedIndex].fontSize)
                            }, contentAlignment = Alignment.Center) {
                                if (blocks[selectedIndex].backgroundColor == hex) Icon(Icons.Default.Check, null, tint = if (hex == "#FFFFFF" || hex == "#FFB300") Color.Black else Color.White, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                    if (blocks[selectedIndex].kind != "تصویر") {
                        Text("اندازه متن: ${blocks[selectedIndex].fontSize}")
                        Slider(value = blocks[selectedIndex].fontSize.toFloat(), onValueChange = { size ->
                            onStyle(selectedIndex, blocks[selectedIndex].textColor, blocks[selectedIndex].backgroundColor, size.toInt())
                        }, valueRange = 10f..48f)
                    }
                    if (blocks[selectedIndex].kind == "تصویر" && (blocks[selectedIndex].text.startsWith("data:image/") || ProjectAssets.isStoredAsset(blocks[selectedIndex].text))) {
                        Text("تصویر داخل پروژه ذخیره شده است.", color = Color.Gray, fontSize = 13.sp)
                        OutlinedButton(onClick = onPickImage) { Text("جایگزینی تصویر") }
                    } else {
                        OutlinedTextField(
                            value = editedText,
                            onValueChange = {
                                editedText = it
                                onEdit(selectedIndex, it)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("متن یا عنوان") },
                            singleLine = true
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(onClick = { onMove(selectedIndex, -1) }, enabled = selectedIndex > 0) {
                                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "انتقال به بالا")
                            }
                            IconButton(onClick = { onMove(selectedIndex, 1) }, enabled = selectedIndex < blocks.lastIndex) {
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "انتقال به پایین")
                            }
                        }
                        TextButton(onClick = { onDelete(selectedIndex) }) {
                            Icon(Icons.Default.DeleteOutline, null)
                            Text("حذف جزء")
                        }
                    }
                }
            }
        }
    }
}
