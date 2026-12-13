package com.appstudio.mobile

import android.os.Bundle
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

private val BrandBlue = Color(0xFF258DDF)
private val DeepNavy = Color(0xFF080B55)
private val PageGray = Color(0xFFF4F4F6)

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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { AppStudioApp() } }
    }
}

@Composable
private fun AppStudioApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val preferences = remember(context) {
        context.getSharedPreferences("appstudio_data", Context.MODE_PRIVATE)
    }
    var selectedTab by remember { mutableStateOf("ساخت") }
    var selectedFileType by remember { mutableStateOf("عکس") }
    var files by remember { mutableStateOf(loadManagedFiles(context)) }
    var projects by remember {
        mutableStateOf(preferences.getStringSet("projects", emptySet()).orEmpty().toList())
    }
    var projectName by remember { mutableStateOf("") }
    var showProjectDialog by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }
    var html by remember {
        mutableStateOf("<!doctype html><html lang='fa' dir='rtl'><meta charset='utf-8'><body><h1>برنامه من</h1><p>اولین صفحه من در AppStudio</p></body></html>")
    }
    var notice by remember { mutableStateOf<String?>(null) }

    val fileTypes = mapOf(
        "عکس" to "image/*",
        "موسیقی" to "audio/*",
        "ویدیو" to "video/*",
        "پی‌دی‌اف" to "application/pdf",
        "فونت" to "*/*"
    )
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
            Column(Modifier.fillMaxWidth().background(Color(0xFFF6F0F8))) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("اپ استودیو", fontSize = 23.sp)
                    Text("Build", color = Color.White, modifier = Modifier
                        .background(BrandBlue, RoundedCornerShape(10.dp))
                        .clickable { notice = "ساخت APK پروژه‌های کاربران هنوز به موتور Build متصل نشده است." }
                        .padding(horizontal = 16.dp, vertical = 9.dp))
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    listOf("فایل‌ها", "برنامه", "پرداخت", "تبلیغات", "ساخت").forEach { tab ->
                        Text(
                            tab,
                            color = if (selectedTab == tab) BrandBlue else Color.DarkGray,
                            modifier = Modifier.clickable { selectedTab = tab }
                                .padding(horizontal = 17.dp, vertical = 15.dp)
                        )
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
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
                Modifier.fillMaxSize().padding(padding).background(DeepNavy).padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("پروژه‌های من", color = Color.White, fontSize = 22.sp, modifier = Modifier.weight(1f))
                    Button(onClick = { showProjectDialog = true }) { Icon(Icons.Default.Add, null); Text("جدید") }
                }
                if (projects.isEmpty()) {
                    Card(Modifier.fillMaxWidth().padding(top = 14.dp)) {
                        Text("هنوز پروژه‌ای نساخته‌اید.", Modifier.padding(24.dp))
                    }
                } else {
                    LazyColumn {
                        items(projects) { name ->
                            Card(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                                ListItem(
                                    headlineContent = { Text(name) },
                                    leadingContent = { Icon(Icons.Default.Android, null, tint = BrandBlue) },
                                    trailingContent = {
                                        IconButton(onClick = { projects = projects - name }) {
                                            Icon(Icons.Default.Delete, contentDescription = "حذف")
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            "ساخت" -> Column(
                Modifier.fillMaxSize().padding(padding).background(PageGray).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card {
                    Column(Modifier.padding(16.dp)) {
                        Text("ویرایشگر HTML", fontSize = 20.sp)
                        OutlinedTextField(
                            value = html,
                            onValueChange = { html = it },
                            modifier = Modifier.fillMaxWidth().height(220.dp),
                            label = { Text("کد HTML") }
                        )
                        Button(onClick = { showPreview = !showPreview }) {
                            Text(if (showPreview) "بازگشت به ویرایشگر" else "پیش‌نمایش سریع")
                        }
                    }
                }
                if (showPreview) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { context ->
                            WebView(context).apply {
                                webViewClient = WebViewClient()
                                settings.javaScriptEnabled = false
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                            }
                        },
                        update = { it.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null) }
                    )
                } else {
                    Card {
                        Text(
                            "پروژه‌ها فعلاً در محیط نمونه مدیریت می‌شوند. موتور تولید APK در مرحله بعد اضافه می‌شود.",
                            Modifier.padding(16.dp)
                        )
                    }
                }
            }

            "خانه" -> Column(
                Modifier.fillMaxSize().padding(padding).background(DeepNavy).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                HomeAction("ایجاد پروژه جدید", "شروع ساخت یک اپلیکیشن تازه") {
                    showProjectDialog = true
                }
                HomeAction("مدیریت فایل‌ها", "عکس، موسیقی، ویدیو، PDF و فونت") {
                    selectedTab = "فایل‌ها"
                }
                HomeAction("مدیریت صفحات وب", "ویرایش HTML و پیش‌نمایش") {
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
                        projects = projects + projectName.trim()
                        preferences.edit().putStringSet("projects", projects.toSet()).apply()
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

    notice?.let { text ->
        AlertDialog(
            onDismissRequest = { notice = null },
            confirmButton = { TextButton(onClick = { notice = null }) { Text("باشه") } },
            text = { Text(text) }
        )
    }
}

@Composable
private fun HomeAction(title: String, subtitle: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(title, fontSize = 19.sp)
            Spacer(Modifier.height(6.dp))
            Text(subtitle, color = Color.Gray, fontSize = 13.sp)
        }
    }
}
