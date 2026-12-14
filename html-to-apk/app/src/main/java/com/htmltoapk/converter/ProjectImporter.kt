package com.htmltoapk.converter
import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream
object ProjectImporter {
 internal fun normalizeAndValidatePath(raw: String): String {
  val path = raw.replace(92.toChar(), '/')
  val segments = path.split('/')
  require(path.length <= 512 && segments.all { it.length <= 128 }) { "نام یا مسیر فایل بیش از حد طولانی است" }
  require(!path.startsWith("/") && segments.none { it == ".." || it.isBlank() }) { "مسیر ZIP نامعتبر است" }
  return path
 }

 fun import(context: Context, uri: Uri, target: File) {
  val name = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
   ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "index.html"
  if (name.endsWith(".zip", true)) {
   var total = 0L
   var fileCount = 0
   val seen = HashSet<String>()
   context.contentResolver.openInputStream(uri)?.use { raw ->
    ZipInputStream(raw).use { zip ->
     while (true) {
      val e = zip.nextEntry ?: break
      if (e.isDirectory) continue
      val path = normalizeAndValidatePath(e.name)
      fileCount++
      require(fileCount <= 10000) { "تعداد فایل‌های ZIP بیش از حد مجاز است" }
      require(seen.add(path)) { "فایل تکراری: $path" }
      val out = File(target, path)
      require(out.canonicalPath.startsWith(target.canonicalPath + File.separator)) { "مسیر خارج از پروژه" }
      out.parentFile?.mkdirs()
      var size = 0L
      FileOutputStream(out).use { stream ->
       val buffer = ByteArray(8192)
       while (true) {
        val n = zip.read(buffer); if (n < 0) break
        size += n; total += n
        require(size <= 40L * 1024 * 1024 && total <= 150L * 1024 * 1024) { "حجم ZIP بیش از حد مجاز است" }
        stream.write(buffer, 0, n)
       }
      }
     }
    }
   } ?: error("فایل قابل خواندن نیست")
  } else {
   require(name.endsWith(".html", true) || name.endsWith(".htm", true)) { "فقط HTML یا ZIP پشتیبانی می‌شود" }
   context.contentResolver.openInputStream(uri)?.use { input ->
    FileOutputStream(File(target, "index.html")).use { output ->
     val buffer = ByteArray(8192); var total = 0L
     while (true) {
      val n = input.read(buffer); if (n < 0) break
      total += n; require(total <= 40L * 1024 * 1024) { "HTML خیلی بزرگ است" }
      output.write(buffer, 0, n)
     }
    }
   } ?: error("فایل قابل خواندن نیست")
  }
  if (!File(target, "index.html").exists()) {
   val html = target.walkTopDown().firstOrNull { it.isFile && it.name.equals("index.html", true) }
    ?: target.walkTopDown().firstOrNull { it.isFile && it.extension.equals("html", true) }
   require(html != null) { "در ZIP فایل HTML پیدا نشد" }
   if (html!!.parentFile != target || html.name != "index.html") html.copyTo(File(target, "index.html"), overwrite = true)
  }
 }
}
