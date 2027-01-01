package com.appstudio.mobile

import android.os.Bundle
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.webkit.WebViewAssetLoader
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.appstudio.mobile.build.AppStudioBuildEngine
import com.appstudio.mobile.build.AppStudioBuildMedia
import com.vibe.build.engine.model.BuildStage
import com.vibe.build.engine.model.BuildStatus
import com.vibe.build.engine.pipeline.BuildProgressUpdate
import com.vibe.build.engine.pipeline.BuildProgressState

private val BrandBlue = Color(0xFF258DDF)
private val DeepNavy = Color(0xFF080B55)
private val PageGray = Color(0xFFF4F4F6)

data class ButtonBranchAction(
    val action: String = "alert",
    val target: String = "",
    val condition: String = "always",
    val conditionMessage: String = "",
    val conditionValue: String = "",
    val conditionFalseAction: String = "none",
    val conditionFalseTarget: String = "",
    val conditionTrueActions: List<ButtonBranchAction> = emptyList(),
    val conditionFalseActions: List<ButtonBranchAction> = emptyList()
)

data class ButtonActionStep(
    val action: String = "alert",
    val target: String = "",
    val condition: String = "always",
    val conditionMessage: String = "",
    val conditionValue: String = "",
    val conditionFalseAction: String = "none",
    val conditionFalseTarget: String = "",
    val conditionTrueActions: List<ButtonBranchAction> = emptyList(),
    val conditionFalseActions: List<ButtonBranchAction> = emptyList()
)

internal data class CanvasBlock(
    val kind: String,
    val text: String,
    val textColor: String = "#172033",
    val backgroundColor: String = "#FFFFFF",
    val fontSize: Int = 18,
    val id: String = java.util.UUID.randomUUID().toString(),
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


internal fun expandCanvasSelectionToGroups(blocks: List<CanvasBlock>, selectedIds: Set<String>): Set<String> {
    if (selectedIds.isEmpty()) return emptySet()
    val selectedGroupIds = blocks.filter { it.id in selectedIds && it.groupId.isNotBlank() }.map { it.groupId }.toSet()
    return blocks.filter { it.id in selectedIds || (it.groupId.isNotBlank() && it.groupId in selectedGroupIds) }.map { it.id }.toSet()
}

internal fun canvasSelectionUnitCount(blocks: List<CanvasBlock>, selectedIds: Set<String>): Int {
    val expandedIds = expandCanvasSelectionToGroups(blocks, selectedIds)
    return blocks.asSequence()
        .filter { it.id in expandedIds }
        .map { block -> (block.groupId.isNotBlank()) to block.groupId.ifBlank { block.id } }
        .distinct()
        .count()
}

internal fun editableSelectionUnits(blocks: List<CanvasBlock>, selectedIds: Set<String>): List<List<Int>> {
    val expandedIds = selectedIds.toMutableSet()
    blocks.filter { it.id in selectedIds && it.groupId.isNotBlank() }
        .forEach { selected -> blocks.filter { it.groupId == selected.groupId }.forEach { expandedIds.add(it.id) } }
    val eligible = blocks.indices.filter { index ->
        val block = blocks[index]
        block.id in expandedIds && !block.locked &&
            (block.groupId.isBlank() || blocks.none { it.groupId == block.groupId && it.locked })
    }
    val grouped = eligible.groupBy { index ->
        val block = blocks[index]
        (block.groupId.isNotBlank()) to block.groupId.ifBlank { block.id }
    }
    return grouped.values.map { it.sorted() }
}

private fun alignCanvasSelection(blocks: List<CanvasBlock>, selectedIds: Set<String>, alignment: String): List<CanvasBlock> {
    val units = editableSelectionUnits(blocks, selectedIds)
    if (units.sumOf { it.size } < 2) return blocks
    val bounds = units.map { indices ->
        val left = indices.minOf { blocks[it].xDp }
        val right = indices.maxOf { blocks[it].xDp + blocks[it].widthDp }
        val top = indices.minOf { if (blocks[it].yDp < 0) 34 + it * 64 else blocks[it].yDp }
        val bottom = indices.maxOf { index -> (if (blocks[index].yDp < 0) 34 + index * 64 else blocks[index].yDp) + blocks[index].heightDp }
        intArrayOf(left, top, right, bottom)
    }
    val targetLeft = bounds.minOf { it[0] }
    val targetRight = bounds.maxOf { it[2] }
    val targetTop = bounds.minOf { it[1] }
    val targetBottom = bounds.maxOf { it[3] }
    val deltas = units.mapIndexed { index, indices ->
        val box = bounds[index]
        val dx = when (alignment) {
            "left" -> targetLeft - box[0]
            "centerH" -> (targetLeft + targetRight - box[2] - box[0]) / 2
            "right" -> targetRight - box[2]
            else -> 0
        }
        val dy = when (alignment) {
            "top" -> targetTop - box[1]
            "centerV" -> (targetTop + targetBottom - box[3] - box[1]) / 2
            "bottom" -> targetBottom - box[3]
            else -> 0
        }
        indices.associateWith { dx to dy }
    }.flatMap { it.entries }.associate { it.key to it.value }
    return blocks.mapIndexed { index, block ->
        val delta = deltas[index] ?: return@mapIndexed block
        block.copy(
            xDp = (block.xDp + delta.first).coerceIn(0, 245 - block.widthDp.coerceAtMost(220)),
            yDp = ((if (block.yDp < 0) 34 + index * 64 else block.yDp) + delta.second).coerceIn(24, 390)
        )
    }
}

private fun distributeCanvasSelection(blocks: List<CanvasBlock>, selectedIds: Set<String>, horizontal: Boolean): List<CanvasBlock> {
    val units = editableSelectionUnits(blocks, selectedIds).sortedBy { indices ->
        if (horizontal) indices.minOf { blocks[it].xDp }
        else indices.minOf { if (blocks[it].yDp < 0) 34 + it * 64 else blocks[it].yDp }
    }
    if (units.size < 3) return blocks
    val boxes = units.map { indices ->
        val left = indices.minOf { blocks[it].xDp }
        val right = indices.maxOf { blocks[it].xDp + blocks[it].widthDp }
        val top = indices.minOf { if (blocks[it].yDp < 0) 34 + it * 64 else blocks[it].yDp }
        val bottom = indices.maxOf { index -> (if (blocks[index].yDp < 0) 34 + index * 64 else blocks[index].yDp) + blocks[index].heightDp }
        intArrayOf(left, top, right, bottom)
    }
    val start = if (horizontal) boxes.first()[0] else boxes.first()[1]
    val end = if (horizontal) boxes.last()[2] else boxes.last()[3]
    val totalSize = boxes.sumOf { if (horizontal) it[2] - it[0] else it[3] - it[1] }
    val gap = ((end - start - totalSize).toFloat() / (units.size - 1)).coerceAtLeast(0f)
    var cursor = start.toFloat()
    val deltas = mutableMapOf<Int, Int>()
    units.forEachIndexed { unitIndex, indices ->
        val box = boxes[unitIndex]
        val currentStart = if (horizontal) box[0] else box[1]
        val delta = cursor.toInt() - currentStart
        indices.forEach { deltas[it] = delta }
        cursor += (if (horizontal) box[2] - box[0] else box[3] - box[1]) + gap
    }
    return blocks.mapIndexed { index, block ->
        val delta = deltas[index] ?: return@mapIndexed block
        if (horizontal) block.copy(xDp = (block.xDp + delta).coerceIn(0, 245 - block.widthDp.coerceAtMost(220)))
        else block.copy(yDp = ((if (block.yDp < 0) 34 + index * 64 else block.yDp) + delta).coerceIn(24, 390))
    }
}

private fun moveCanvasLayerUnit(blocks: List<CanvasBlock>, layerId: String, direction: Int): List<CanvasBlock> {
    if (direction == 0) return blocks
    val units = blocks.indices
        .groupBy { index ->
            val block = blocks[index]
            block.groupId.takeIf { it.isNotBlank() }?.let { "group:$it" } ?: "single:${block.id}"
        }
        .values
        .map { it.sorted() }
        .sortedBy { it.firstOrNull() ?: Int.MAX_VALUE }
        .toMutableList()
    val sourceUnit = units.indexOfFirst { indices -> indices.any { blocks[it].id == layerId } }
    val targetUnit = sourceUnit + direction.coerceIn(-1, 1)
    if (sourceUnit !in units.indices || targetUnit !in units.indices) return blocks
    val moving = units.removeAt(sourceUnit)
    units.add(targetUnit, moving)
    return units.flatten().map { blocks[it] }
}

private fun moveCanvasLayerUnitToTarget(blocks: List<CanvasBlock>, layerId: String, targetId: String, direction: Int): List<CanvasBlock> {
    val units = blocks.indices
        .groupBy { index ->
            val block = blocks[index]
            block.groupId.takeIf { it.isNotBlank() }?.let { "group:$it" } ?: "single:${block.id}"
        }
        .values.map { it.sorted() }.sortedBy { it.firstOrNull() ?: Int.MAX_VALUE }.toMutableList()
    val source = units.indexOfFirst { unit -> unit.any { blocks[it].id == layerId } }
    val target = units.indexOfFirst { unit -> unit.any { blocks[it].id == targetId } }
    if (source !in units.indices || target !in units.indices || source == target) return blocks
    val moving = units.removeAt(source)
    val targetAfterRemoval = units.indexOfFirst { unit -> unit.any { blocks[it].id == targetId } }
    if (targetAfterRemoval !in units.indices) return blocks
    val insertionIndex = (targetAfterRemoval + if (direction > 0) 1 else 0).coerceIn(0, units.size)
    units.add(insertionIndex, moving)
    return units.flatten().map { blocks[it] }
}

private fun canvasLayerUnitNeighborId(blocks: List<CanvasBlock>, layerId: String, direction: Int): String? {
    val units = blocks.indices
        .groupBy { index ->
            val block = blocks[index]
            block.groupId.takeIf { it.isNotBlank() }?.let { "group:$it" } ?: "single:${block.id}"
        }
        .values.sortedBy { it.minOrNull() ?: Int.MAX_VALUE }
    val source = units.indexOfFirst { unit -> unit.any { blocks[it].id == layerId } }
    val target = source + direction.coerceIn(-1, 1)
    return units.getOrNull(target)?.firstOrNull()?.let { blocks[it].id }
}

private fun colorFromHex(value: String): Color = try {
    Color(android.graphics.Color.parseColor(value))
} catch (_: Exception) { Color(0xFF172033) }

private fun String.escapeHtml(): String = replace("&", "&amp;")
    .replace("<", "&lt;").replace(">", "&gt;")
    .replace("\"", "&quot;").replace("'", "&#39;")

fun String.escapeJsString(): String = replace("\\", "\\\\")
    .replace("'", "\\'").replace("\r", "").replace("\n", "")

internal fun htmlSnippetTemplates(): List<Pair<String, String>> = listOf(
    "عنوان" to "<h1>عنوان جدید</h1>",
    "متن" to "<p>متن خود را اینجا بنویسید.</p>",
    "دکمه" to "<button type=\"button\">دکمه جدید</button>",
    "کارت" to "<section class=\"card\"><h2>عنوان کارت</h2><p>توضیحات کارت</p></section>",
    "فرم" to """<form class="contact-form" action="#" method="post">
  <label for="full-name">نام</label>
  <input id="full-name" name="name" type="text" required>
  <label for="email">ایمیل</label>
  <input id="email" name="email" type="email" required>
  <label for="message">پیام</label>
  <textarea id="message" name="message" rows="4"></textarea>
  <button type="submit">ارسال</button>
</form>""",
    "جدول" to """<div class="table-wrap" style="overflow-x:auto">
  <table style="width:100%;border-collapse:collapse">
    <thead><tr><th>عنوان</th><th>توضیحات</th><th>وضعیت</th></tr></thead>
    <tbody><tr><td>مورد اول</td><td>شرح نمونه</td><td>فعال</td></tr></tbody>
  </table>
</div>""",
    "منو" to """<nav aria-label="منوی اصلی">
  <a href="#home">خانه</a>
  <a href="#about">درباره ما</a>
  <a href="#contact">تماس</a>
</nav>"""
)

/**
 * Converts legacy project-local PDF anchors into the same in-app PDF action used by
 * newly inserted PDF buttons. This runs at preview time, so old saved/imported HTML
 * does not need to be edited or re-imported.
 */
internal fun normalizeLegacyPdfLinks(document: String): String {
    val anchorPattern = Regex("""(?is)<a\b([^>]*)>(.*?)</a\s*>""")
    val hrefPattern = Regex("""(?is)\bhref\s*=\s*(['"])(.*?)\1""")
    val localPdfName = Regex("""[A-Za-z0-9-]+\.pdf""", RegexOption.IGNORE_CASE)

    return anchorPattern.replace(document) { anchor ->
        val attributes = anchor.groupValues[1]
        val href = hrefPattern.find(attributes)?.groupValues?.get(2)
            ?.replace("&amp;", "&")
            ?.trim()
            ?: return@replace anchor.value

        // Never intercept external web links or non-local URI schemes.
        if (href.contains("://") || href.startsWith("mailto:", true) ||
            href.startsWith("tel:", true) || href.startsWith("data:", true) ||
            href.startsWith("javascript:", true) || href.startsWith("appstudio-pdf:", true)
        ) return@replace anchor.value

        val localPath = href.substringBefore('?').substringBefore('#')
            .removePrefix("./").removePrefix("/")
        val fileName = localPath.substringAfterLast('/')
        if (!localPdfName.matches(fileName)) return@replace anchor.value

        // Project assets are stored under assets/ regardless of the legacy relative URL.
        val relativePath = "assets/$fileName"
        val label = anchor.groupValues[2].ifBlank { "باز کردن PDF: $fileName" }
        """<button type="button" class="pdf-document-button" data-appstudio-pdf="$relativePath" onclick="window.location.href='appstudio-pdf://open/$relativePath'" style="display:flex;align-items:center;justify-content:center;gap:10px;width:100%;max-width:420px;margin:16px auto;padding:14px 18px;border:0;border-radius:12px;background:#2563eb;color:#fff;font-size:16px;font-weight:600;cursor:pointer">$label</button>"""
    }
}

internal fun previewImageDiagnosticsScript(): String = """
    <script>
    (function () {
      if (window.__appStudioPreviewImageDiagnostics) return;
      window.__appStudioPreviewImageDiagnostics = true;

      function report(img, reason) {
        if (!img) return;
        var rect = img.getBoundingClientRect();
        var style = window.getComputedStyle(img);
        var details = img.closest('details');
        console.info('APPSTUDIO_IMAGE_DOM ' + JSON.stringify({
          reason: reason,
          src: img.currentSrc || img.src,
          complete: img.complete,
          naturalWidth: img.naturalWidth,
          naturalHeight: img.naturalHeight,
          renderedWidth: Math.round(rect.width),
          renderedHeight: Math.round(rect.height),
          display: style.display,
          visibility: style.visibility,
          opacity: style.opacity,
          detailsOpen: details ? details.open : null
        }));
      }

      function observe(img) {
        if (img.__appStudioObserved) return;
        img.__appStudioObserved = true;
        img.addEventListener('load', function () { report(img, 'load'); });
        img.addEventListener('error', function () { report(img, 'error'); });
        report(img, 'initial');
      }

      function scan(root) {
        (root || document).querySelectorAll('details.appstudio-button-menu img').forEach(observe);
      }

      document.querySelectorAll('details.appstudio-button-menu').forEach(function (details) {
        details.addEventListener('toggle', function () {
          if (!details.open) return;
          details.querySelectorAll('img').forEach(function (img) {
            observe(img);
            report(img, 'submenu-open');
            if (typeof img.decode === 'function') {
              img.decode().then(function () {
                report(img, 'decode-success');
              }).catch(function (error) {
                console.info('APPSTUDIO_IMAGE_DECODE_ERROR ' + (error && error.message ? error.message : error));
                report(img, 'decode-error');
              });
            }
          });
        });
      });

      scan(document);
      if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', function () { scan(document); }, { once: true });
      }
    })();
    </script>
""".trimIndent()

/**
 * Preview-only image viewer. It intercepts image button submenu taps and opens
 * the selected project image in a dedicated in-WebView page, without changing
 * generated/exported HTML or the shared video/PDF/audio runtime.
 */
internal fun previewImagePageScript(): String = """
    <script>
    (function () {
      if (window.__appStudioPreviewImagePageLoaded) return;
      window.__appStudioPreviewImagePageLoaded = true;
      var imagePage = null;

      function closeImagePage(fromBrowserBack) {
        if (!imagePage) return;
        var oldPage = imagePage;
        imagePage = null;
        oldPage.remove();
        if (!fromBrowserBack && window.history.state && window.history.state.appStudioPreviewImagePage) {
          window.history.back();
        }
      }

      window.addEventListener('popstate', function () {
        if (imagePage) closeImagePage(true);
      });

      function openImagePage(src, title) {
        if (!src) return;
        if (imagePage) closeImagePage(true);
        window.history.pushState({ appStudioPreviewImagePage: true }, '', window.location.pathname + window.location.search + '#appstudio-image');

        var page = document.createElement('section');
        page.setAttribute('role', 'dialog');
        page.setAttribute('aria-modal', 'true');
        page.setAttribute('aria-label', title || 'نمایش تصویر');
        page.style.cssText = 'position:fixed;inset:0;z-index:2147483647;display:flex;flex-direction:column;background:#05070b;color:#fff;padding:env(safe-area-inset-top) 0 env(safe-area-inset-bottom);';

        var header = document.createElement('header');
        header.style.cssText = 'height:56px;min-height:56px;display:flex;align-items:center;gap:12px;padding:0 16px;background:#111827;border-bottom:1px solid #263244;direction:rtl;';
        var back = document.createElement('button');
        back.type = 'button';
        back.textContent = '‹';
        back.setAttribute('aria-label', 'بازگشت');
        back.style.cssText = 'width:42px;height:42px;border:0;border-radius:12px;background:#263244;color:#fff;font-size:30px;line-height:1;cursor:pointer;';
        back.addEventListener('click', function () { closeImagePage(false); });
        var heading = document.createElement('div');
        heading.textContent = title || 'نمایش تصویر';
        heading.style.cssText = 'font:16px Tahoma,Arial,sans-serif;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;flex:1;';
        header.appendChild(back);
        header.appendChild(heading);

        var image = document.createElement('img');
        image.alt = title || 'تصویر';
        image.style.cssText = 'display:block;width:100%;height:100%;min-height:0;flex:1;object-fit:contain;background:#000;';
        var status = document.createElement('div');
        status.textContent = 'در حال بارگذاری تصویر…';
        status.style.cssText = 'padding:12px 16px;text-align:center;color:#e5e7eb;font:13px Tahoma,Arial,sans-serif;';
        image.addEventListener('load', function () { status.style.display = 'none'; });
        image.addEventListener('error', function () {
          status.textContent = 'بارگذاری تصویر ناموفق بود. مسیر فایل یا دسترسی به آن را بررسی کنید.';
          status.style.display = 'block';
        });

        page.appendChild(header);
        page.appendChild(image);
        page.appendChild(status);
        document.body.appendChild(page);
        imagePage = page;
        try {
          image.src = new URL(src, document.baseURI).toString();
        } catch (error) {
          status.textContent = 'مسیر تصویر معتبر نیست.';
        }
      }

      document.addEventListener('click', function (event) {
        var summary = event.target && event.target.closest
          ? event.target.closest('details.appstudio-button-menu > summary')
          : null;
        if (!summary || event.defaultPrevented) return;
        var details = summary.parentElement;
        var image = details ? details.querySelector('.appstudio-button-submenu img') : null;
        if (!image) return;
        event.preventDefault();
        openImagePage(image.getAttribute('src') || image.currentSrc || image.src, image.alt || 'نمایش تصویر');
      });
    })();
    </script>
""".trimIndent()

internal fun appendHtmlSnippet(document: String, snippet: String): String {
    if (document.isBlank()) {
        return """<!doctype html>
<html lang="fa" dir="rtl">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>صفحه جدید</title>
</head>
<body>
$snippet
</body>
</html>"""
    }
    val closingBody = Regex("</body\\s*>", RegexOption.IGNORE_CASE).find(document)
    return if (closingBody != null) {
        document.substring(0, closingBody.range.first) + snippet + "\n" +
            document.substring(closingBody.range.first)
    } else {
        document.trimEnd() + "\n" + snippet
    }
}

internal fun buildHtmlFromBlocks(blocks: List<CanvasBlock>, title: String, appSettings: StudioAppSettings = StudioAppSettings(), settingsKey: String = "app"): String {
    val safeTitle = title.escapeHtml()
    fun renderBlock(block: CanvasBlock): String {
        val text = block.text.escapeHtml()
        val effectiveY = if (block.yDp < 0) 34 + blocks.indexOfFirst { it.id == block.id }.coerceAtLeast(0) * 64 else block.yDp
        val style = "position:absolute;left:${block.xDp}px;top:${effectiveY}px;width:${block.widthDp}px;min-height:${block.heightDp}px;display:flex;align-items:center;justify-content:center;box-sizing:border-box;color:${block.textColor};background-color:${block.backgroundColor};font-size:${block.fontSize}px;padding:10px 14px;border-radius:10px;margin:0"
        return when (block.kind) {
            "عنوان" -> "<h1 style=\"$style\">$text</h1>"
            "دکمه" -> {
                fun actionScript(actionName: String, rawTarget: String): String {
                    val target = rawTarget.escapeJsString().escapeHtml()
                    return when (actionName) {
                    "url" -> if (rawTarget.startsWith("https://") || rawTarget.startsWith("http://")) "if(__appstudioNav){__appstudioNav.location.href='$target'}else{window.open('$target','_blank','noopener')}" else ""
                    "file" -> ""
                    "section" -> "document.getElementById('$target')?.scrollIntoView({behavior:'smooth'})"
                    "email" -> if (rawTarget.contains("@")) "location.href='mailto:$target'" else ""
                    "phone" -> if (rawTarget.any { it.isDigit() }) "location.href='tel:$target'" else ""
                    "sms" -> if (rawTarget.any { it.isDigit() }) "location.href='sms:$target'" else ""
                    "alert" -> if (rawTarget.isBlank()) "" else "window.alert('$target')"
                    "copy" -> "try{if(navigator.clipboard&&navigator.clipboard.writeText){await navigator.clipboard.writeText('$target');window.alert('متن کپی شد')}else{window.prompt('متن را کپی کنید','$target')}}catch(e){window.prompt('متن را کپی کنید','$target')}"
                    "share" -> "try{if(navigator.share){await navigator.share({text:'$target'})}else if(navigator.clipboard&&navigator.clipboard.writeText){await navigator.clipboard.writeText('$target');window.alert('متن کپی شد؛ می‌توانید آن را به اشتراک بگذارید')}else{window.prompt('متن را کپی کنید','$target')}}catch(e){window.prompt('متن را کپی کنید','$target')}"
                    "delay" -> {
                        val milliseconds = rawTarget.toLongOrNull()?.coerceIn(0L, 30000L) ?: 0L
                        "await new Promise(resolve=>setTimeout(resolve,$milliseconds))"
                    }
                    "toggle" -> "(()=>{const e=document.getElementById('$target');if(e)e.hidden=!e.hidden;else window.alert('بخش مقصد پیدا نشد')})()"
                    "back" -> "history.back()"
                    "refresh" -> "location.reload()"
                    "map" -> "if(__appstudioNav){__appstudioNav.location.href='https://www.google.com/maps/search/?api=1&query='+encodeURIComponent('$target')}else{window.open('https://www.google.com/maps/search/?api=1&query='+encodeURIComponent('$target'),'_blank','noopener')}"
                    else -> ""
                    }
                }
                fun conditionExpression(step: ButtonActionStep): String {
                    val message = step.conditionMessage.escapeJsString().escapeHtml()
                    val expected = step.conditionValue.escapeJsString().escapeHtml()
                    return when (step.condition) {
                        "confirm" -> "window.confirm('$message')"
                        "input_equals" -> "(()=>{const v=window.prompt('$message');return v!==null&&v==='$expected'})()"
                        "input_not_equals" -> "(()=>{const v=window.prompt('$message');return v!==null&&v!=='$expected'})()"
                        "input_contains" -> "(()=>{const v=window.prompt('$message');return v!==null&&v.includes('$expected')})()"
                        "input_not_empty" -> "(()=>{const v=window.prompt('$message');return v!==null&&v.trim().length>0})()"
                        "element_exists" -> "!!document.getElementById('$expected')"
                        "element_visible" -> "(()=>{const e=document.getElementById('$expected');if(!e||e.hidden)return false;const s=getComputedStyle(e);return s.display!=='none'&&s.visibility!=='hidden'})()"
                        else -> "true"
                    }
                }
                val actionParts = if (block.buttonAction == "none" || block.buttonAction == "file") {
                    ""
                } else {
                    val primary = actionScript(block.buttonAction, block.buttonTarget)
                    val followUps = block.buttonActions.joinToString(";") { step ->
                        val stepScript = actionScript(step.action, step.target)
                        val falseScript = actionScript(step.conditionFalseAction, step.conditionFalseTarget)
                        when {
                            step.condition == "always" -> stepScript
                            stepScript.isBlank() && falseScript.isBlank() &&
                                step.conditionTrueActions.isEmpty() && step.conditionFalseActions.isEmpty() -> ""
                            else -> {
                                val condition = conditionExpression(step)
                                fun renderNestedBranch(branch: ButtonBranchAction, depth: Int): String {
                                    val own = actionScript(branch.action, branch.target)
                                    if (branch.condition == "always" || depth >= 2) return own
                                    val nestedTrue = branch.conditionTrueActions.joinToString(";") { renderNestedBranch(it, depth + 1) }.trim(';')
                                    val nestedFalse = branch.conditionFalseActions.joinToString(";") { renderNestedBranch(it, depth + 1) }.trim(';')
                                    val falseOwn = actionScript(branch.conditionFalseAction, branch.conditionFalseTarget)
                                    val trueCode = listOf(own, nestedTrue).filter { it.isNotBlank() }.joinToString(";")
                                    val falseCode = listOf(falseOwn, nestedFalse).filter { it.isNotBlank() }.joinToString(";")
                                    val nestedCondition = conditionExpression(ButtonActionStep(condition = branch.condition, conditionMessage = branch.conditionMessage, conditionValue = branch.conditionValue))
                                    return if (falseCode.isBlank()) "if($nestedCondition){$trueCode}" else "if($nestedCondition){$trueCode}else{$falseCode}"
                                }
                                val trueScripts = listOf(stepScript) + step.conditionTrueActions.map { renderNestedBranch(it, 1) }
                                val falseScripts = listOf(falseScript) + step.conditionFalseActions.map { renderNestedBranch(it, 1) }
                                val trueBranch = trueScripts.filter { it.isNotBlank() }.joinToString(";")
                                val falseBranch = falseScripts.filter { it.isNotBlank() }.joinToString(";")
                                if (falseBranch.isBlank()) "if($condition){$trueBranch}"
                                else "if($condition){$trueBranch}else{$falseBranch}"
                            }
                        }
                    }
                    listOf(primary, followUps).filter { it.isNotBlank() }.joinToString(";")
                }
                fun branchNeedsNavigation(branch: ButtonBranchAction, depth: Int = 0): Boolean =
                    branch.action in setOf("url", "map") || branch.conditionFalseAction in setOf("url", "map") ||
                        (depth < 2 && (branch.conditionTrueActions + branch.conditionFalseActions).any { branchNeedsNavigation(it, depth + 1) })
                val hasNavigation = block.buttonAction in setOf("url", "map") ||
                    block.buttonActions.any { step ->
                        step.action in setOf("url", "map") || step.conditionFalseAction in setOf("url", "map") ||
                            (step.conditionTrueActions + step.conditionFalseActions).any { branchNeedsNavigation(it) }
                    }
                val action = if (actionParts.isBlank()) "" else {
                    val reservedWindow = if (hasNavigation) "window.open('about:blank','_blank')" else "null"
                    "(async()=>{const __appstudioNav=$reservedWindow;if(__appstudioNav)__appstudioNav.opener=null;const __appstudioStop=()=>{if(__appstudioNav&&!__appstudioNav.closed)__appstudioNav.close()};$actionParts;try{if(__appstudioNav&&!__appstudioNav.closed&&__appstudioNav.location.href==='about:blank')__appstudioNav.close()}catch(e){}})()"
                }
                if (block.buttonAction == "file" && ProjectAssets.isStoredAsset(block.buttonTarget)) {
                    BuildHtmlButtonMenu.render(block.id, text, style, block.buttonTarget, block.buttonConfirmation)
                } else {
                    val confirmation = block.buttonConfirmation.trim()
                    val guardedAction = if (action.isNotBlank() && confirmation.isNotBlank()) {
                        "if(window.confirm('" + confirmation.escapeJsString().escapeHtml() + "')){" + action + "}"
                    } else action
                    val handler = if (guardedAction.isBlank()) "" else " onclick=\"$guardedAction\""
                    val radius = when (block.buttonShape) { "square" -> 0; "pill", "circle" -> 999; else -> block.buttonRadius.coerceIn(0, 48) }
                    val effect = when (block.buttonEffect) {
                        "flat" -> "box-shadow:none"
                        "neumorphic" -> "box-shadow:6px 6px 12px rgba(15,23,42,.18),-6px -6px 12px rgba(255,255,255,.85)"
                        "glossy" -> "background-image:linear-gradient(145deg,rgba(255,255,255,.34),rgba(255,255,255,0) 52%);box-shadow:0 5px 12px rgba(15,23,42,.24),inset 0 1px 0 rgba(255,255,255,.55)"
                        else -> "box-shadow:0 5px 0 rgba(15,23,42,.22),0 8px 14px rgba(15,23,42,.16)"
                    }
                    val circleSize = if (block.buttonShape == "circle") "width:52px;height:52px;padding:0" else ""
                    "<button type=\"button\"$handler style=\"$style;border:2px solid ${block.buttonBorderColor};border-radius:${radius}px;$effect;$circleSize;cursor:pointer\">$text</button>"
                }
            }
            "تصویر" -> when {
                block.text.startsWith("data:image/") ->
                    "<img src=\"$text\" alt=\"تصویر\" style=\"display:block;max-width:100%;max-height:70vh;height:auto;object-fit:contain;margin:16px auto\">"
                ProjectAssets.isStoredAsset(block.text) -> {
                    val source = ProjectAssets.relativePath(block.text).escapeHtml()
                    "<img src=\"$source\" alt=\"تصویر\" style=\"display:block;max-width:100%;max-height:70vh;height:auto;object-fit:contain;margin:16px auto\">"
                }
                else -> ""
            }
            "ویدیو" -> if (ProjectAssets.isStoredAsset(block.text)) {
                val source = ProjectAssets.relativePath(block.text).escapeHtml()
                "<video controls playsinline preload=\"metadata\" src=\"$source\" style=\"display:block;width:100%;max-width:100%;max-height:70vh;height:auto;object-fit:contain;margin:16px auto;background:#000;border-radius:12px\"></video>"
            } else ""
            "صوت" -> if (ProjectAssets.isStoredAsset(block.text)) {
                val source = ProjectAssets.relativePath(block.text).escapeHtml()
                "<audio controls preload=\"none\" src=\"$source\" style=\"display:block;width:100%;max-width:560px;margin:16px auto\"></audio>"
            } else ""
            else -> "<p style=\"$style;white-space:pre-wrap;overflow-wrap:anywhere\">$text</p>"
        }
    }
    val grouped = linkedMapOf<String, MutableList<CanvasBlock>>()
    blocks.forEachIndexed { index, block ->
        if (block.visible) {
            val key = if (block.kind == "دکمه" && block.menuGroup.isNotBlank()) "menu:${block.menuGroup.trim()}" else "block:$index"
            grouped.getOrPut(key) { mutableListOf() }.add(block)
        }
    }
    val content = grouped.entries.joinToString("\n") { (key, items) ->
        if (key.startsWith("menu:")) {
            val menuName = key.removePrefix("menu:").escapeHtml()
            val options = items.joinToString("\n") { renderBlock(it) }
            "<section class=\"appstudio-menu-group\"><h2>$menuName</h2><div class=\"appstudio-menu-options\">$options</div></section>"
        } else renderBlock(items.first())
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
main{position:relative;width:100%;max-width:760px;min-height:720px;margin:0 auto;padding:0;background:#fff;border-radius:18px;box-shadow:0 8px 30px #15254a12;overflow:hidden}
h1{font-size:clamp(24px,5vw,36px);margin:0 0 16px}
p{font-size:16px;white-space:pre-wrap;overflow-wrap:anywhere}
button{border:0;border-radius:10px;padding:12px 20px;background:#258DDF;color:white;font-size:16px;cursor:pointer}
main>button,.appstudio-menu-options>button{display:block;width:100%;min-height:50px;margin:0 0 14px;text-align:center}
.appstudio-menu-group{margin:18px 0 24px;padding:14px;border:1px solid #dce5f1;border-radius:16px;background:#f8faff}
.appstudio-menu-group h2{font-size:16px;margin:0 0 14px;color:#17233c}
.appstudio-menu-options{display:flex;flex-direction:column;gap:14px}
.appstudio-menu-options>button,.appstudio-menu-options>.appstudio-button-menu{margin:0!important}
.appstudio-button-menu{display:block;width:100%;margin:0 0 14px!important}
.appstudio-button-menu>summary{display:flex!important;width:100%;min-height:50px;align-items:center;justify-content:center;text-align:center;padding:12px 18px}
.appstudio-button-menu[open]>summary{border-bottom-left-radius:0;border-bottom-right-radius:0}
.appstudio-button-submenu{margin-top:8px!important}
.image-placeholder{padding:10px}
</style></head>
<body><main>$content</main>${BuildHtmlButtonMenu.runtimeScript()}${AppStudioRuntimeSettings.inject("", appSettings, settingsKey)}</body></html>"""
}
private fun parseBranchAction(json: JSONObject, depth: Int): ButtonBranchAction {
    if (depth >= 2) return ButtonBranchAction(json.optString("action", "alert"), json.optString("target", ""))
    fun children(key: String) = json.optJSONArray(key)?.let { array ->
        (0 until array.length()).mapNotNull { i -> array.optJSONObject(i)?.let { parseBranchAction(it, depth + 1) } }
    } ?: emptyList()
    return ButtonBranchAction(
        action = json.optString("action", "alert"), target = json.optString("target", ""),
        condition = json.optString("condition", "always"), conditionMessage = json.optString("conditionMessage", ""),
        conditionValue = json.optString("conditionValue", ""), conditionFalseAction = json.optString("conditionFalseAction", "none"),
        conditionFalseTarget = json.optString("conditionFalseTarget", ""),
        conditionTrueActions = children("conditionTrueActions"), conditionFalseActions = children("conditionFalseActions")
    )
}
private fun branchActionJson(branch: ButtonBranchAction, depth: Int = 0): JSONObject {
    val json = JSONObject().put("action", branch.action).put("target", branch.target)
    if (depth < 2) json.put("condition", branch.condition).put("conditionMessage", branch.conditionMessage)
        .put("conditionValue", branch.conditionValue).put("conditionFalseAction", branch.conditionFalseAction)
        .put("conditionFalseTarget", branch.conditionFalseTarget)
        .put("conditionTrueActions", JSONArray().apply { branch.conditionTrueActions.forEach { put(branchActionJson(it, depth + 1)) } })
        .put("conditionFalseActions", JSONArray().apply { branch.conditionFalseActions.forEach { put(branchActionJson(it, depth + 1)) } })
    return json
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
                item.optInt("fontSize", 18).coerceIn(10, 48),
                item.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                item.optString("buttonAction", "none"),
                item.optString("buttonTarget", ""),
                item.optString("menuGroup", ""),
                item.optString("buttonConfirmation", ""),
                item.optJSONArray("buttonActions")?.let { steps ->
                    (0 until steps.length()).mapNotNull { index ->
                        steps.optJSONObject(index)?.let { step ->
                            ButtonActionStep(
                                step.optString("action", "alert"),
                                step.optString("target", ""),
                                step.optString("condition", "always"),
                                step.optString("conditionMessage", ""),
                                step.optString("conditionValue", ""),
                                step.optString("conditionFalseAction", "none"),
                                step.optString("conditionFalseTarget", ""),
                                step.optJSONArray("conditionTrueActions")?.let { actions ->
                                    (0 until actions.length()).mapNotNull { i -> actions.optJSONObject(i)?.let { parseBranchAction(it, 0) } }
                                } ?: emptyList(),
                                step.optJSONArray("conditionFalseActions")?.let { actions ->
                                    (0 until actions.length()).mapNotNull { i -> actions.optJSONObject(i)?.let { parseBranchAction(it, 0) } }
                                } ?: emptyList()
                            )
                        }
                    }
                } ?: emptyList(),
                buttonBorderColor = item.optString("buttonBorderColor", "#7894C8"),
                buttonShape = item.optString("buttonShape", "rounded").takeIf { it in setOf("rounded", "square", "pill", "circle") } ?: "rounded",
                buttonEffect = item.optString("buttonEffect", "raised").takeIf { it in setOf("flat", "raised", "neumorphic", "glossy") } ?: "raised",
                buttonRadius = item.optInt("buttonRadius", 12).coerceIn(0, 48),
                xDp = item.optInt("xDp", 12).coerceIn(0, 400),
                yDp = item.optInt("yDp", -1).coerceIn(-1, 1200),
                widthDp = item.optInt("widthDp", 220).coerceIn(80, 600),
                heightDp = item.optInt("heightDp", 54).coerceIn(36, 600),
                locked = item.optBoolean("locked", false),
                groupId = item.optString("groupId", ""),
                layerName = item.optString("layerName", ""),
                visible = item.optBoolean("visible", true),
                groupName = item.optString("groupName", ""),
                groupColor = item.optString("groupColor", "")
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
                .put("buttonBorderColor", block.buttonBorderColor)
                .put("buttonShape", block.buttonShape)
                .put("buttonEffect", block.buttonEffect)
                .put("buttonRadius", block.buttonRadius)
                .put("xDp", block.xDp).put("yDp", block.yDp)
                .put("widthDp", block.widthDp).put("heightDp", block.heightDp)
                .put("locked", block.locked).put("groupId", block.groupId)
                .put("layerName", block.layerName).put("visible", block.visible)
                .put("groupName", block.groupName)
                .put("groupColor", block.groupColor)
                .put("fontSize", block.fontSize)
                .put("id", block.id)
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
                            .put("conditionTrueActions", JSONArray().apply { step.conditionTrueActions.forEach { put(branchActionJson(it)) } })
                            .put("conditionFalseActions", JSONArray().apply { step.conditionFalseActions.forEach { put(branchActionJson(it)) } }))
                    }
                }))
    }
    context.getSharedPreferences("appstudio_data", Context.MODE_PRIVATE)
        .edit().putString("visual_canvas", array.toString()).apply()
}

private data class ManagedFile(
    val uri: String,
    val category: String,
    val displayName: String,
    val projectId: String = ""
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
                item.optString("displayName", "فایل بدون نام"),
                item.optString("projectId", "")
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
                .put("projectId", file.projectId)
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

private fun applyCanvasGeometry(
    blocks: List<CanvasBlock>,
    indices: List<Int>,
    targetX: Int,
    targetY: Int,
    targetWidth: Int,
    targetHeight: Int
): List<CanvasBlock> {
    if (indices.isEmpty()) return blocks
    val left = indices.minOf { blocks[it].xDp }
    val top = indices.minOf { index -> if (blocks[index].yDp < 0) 34 + index * 64 else blocks[index].yDp }
    val right = indices.maxOf { blocks[it].xDp + blocks[it].widthDp }
    val bottom = indices.maxOf { index ->
        (if (blocks[index].yDp < 0) 34 + index * 64 else blocks[index].yDp) + blocks[index].heightDp
    }
    val oldWidth = (right - left).coerceAtLeast(1)
    val oldHeight = (bottom - top).coerceAtLeast(1)

    // Use one shared scale per axis. Clamping each child independently distorts
    // the relative proportions of a multi-selection when a child hits a size limit.
    val minScaleX = indices.maxOf { 80f / blocks[it].widthDp.coerceAtLeast(1) }
    val maxScaleX = indices.minOf { 230f / blocks[it].widthDp.coerceAtLeast(1) }
    val minScaleY = indices.maxOf { 36f / blocks[it].heightDp.coerceAtLeast(1) }
    val maxScaleY = indices.minOf { 180f / blocks[it].heightDp.coerceAtLeast(1) }
    val scaleX = (targetWidth.coerceAtLeast(1).toFloat() / oldWidth).coerceIn(minScaleX, maxScaleX)
    val scaleY = (targetHeight.coerceAtLeast(1).toFloat() / oldHeight).coerceIn(minScaleY, maxScaleY)
    val scaledBoundsWidth = (oldWidth * scaleX).toInt().coerceAtLeast(1)
    val scaledBoundsHeight = (oldHeight * scaleY).toInt().coerceAtLeast(1)
    val newX = targetX.coerceIn(0, (245 - scaledBoundsWidth.coerceAtMost(220)).coerceAtLeast(0))
    val newY = targetY.coerceIn(24, (430 - scaledBoundsHeight).coerceAtLeast(24))
    val updated = blocks.toMutableList()
    indices.forEach { index ->
        val block = blocks[index]
        val oldBlockY = if (block.yDp < 0) 34 + index * 64 else block.yDp
        val width = (block.widthDp * scaleX).toInt().coerceIn(80, 230)
        val height = (block.heightDp * scaleY).toInt().coerceIn(36, 180)
        updated[index] = block.copy(
            xDp = (newX + (block.xDp - left) * scaleX).toInt().coerceIn(0, 245 - width.coerceAtMost(220)),
            yDp = (newY + (oldBlockY - top) * scaleY).toInt().coerceIn(24, 430 - height),
            widthDp = width,
            heightDp = height
        )
    }
    return updated
}
@Composable
private fun CanvasGeometryPanel(
    blocks: List<CanvasBlock>,
    indices: List<Int>,
    onApply: (Int, Int, Int, Int) -> Unit
) {
    val selectionKey = indices.joinToString("|") { blocks[it].id }
    val bounds = remember(blocks, indices) {
        if (indices.isEmpty()) null else {
            val left = indices.minOf { blocks[it].xDp }
            val top = indices.minOf { index -> if (blocks[index].yDp < 0) 34 + index * 64 else blocks[index].yDp }
            val right = indices.maxOf { blocks[it].xDp + blocks[it].widthDp }
            val bottom = indices.maxOf { index ->
                (if (blocks[index].yDp < 0) 34 + index * 64 else blocks[index].yDp) + blocks[index].heightDp
            }
            listOf(left, top, right - left, bottom - top)
        }
    }
    var xText by remember { mutableStateOf("") }
    var yText by remember { mutableStateOf("") }
    var widthText by remember { mutableStateOf("") }
    var heightText by remember { mutableStateOf("") }
    LaunchedEffect(selectionKey, bounds) {
        bounds?.let {
            xText = it[0].toString()
            yText = it[1].toString()
            widthText = it[2].toString()
            heightText = it[3].toString()
        } ?: run {
            xText = ""; yText = ""; widthText = ""; heightText = ""
        }
    }
    val x = xText.toIntOrNull()
    val y = yText.toIntOrNull()
    val width = widthText.toIntOrNull()
    val height = heightText.toIntOrNull()
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("تنظیم دقیق موقعیت و اندازه", color = Color(0xFF17233C), fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
            if (bounds == null) {
                Text("برای ویرایش عددی، یک جزء یا چند جزء را انتخاب کن.", color = Color(0xFF64748B), fontSize = 11.sp)
            } else {
                Text("مقادیر مربوط به کادر کل انتخاب هستند؛ تغییر اندازه، چیدمان نسبی اجزا را حفظ می‌کند.", color = Color(0xFF64748B), fontSize = 10.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(xText, { xText = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f), label = { Text("X") }, singleLine = true)
                    OutlinedTextField(yText, { yText = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f), label = { Text("Y") }, singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(widthText, { widthText = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f), label = { Text("عرض") }, singleLine = true)
                    OutlinedTextField(heightText, { heightText = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f), label = { Text("ارتفاع") }, singleLine = true)
                }
                Button(
                    onClick = { if (x != null && y != null && width != null && height != null) onApply(x, y, width, height) },
                    enabled = x != null && y != null && width != null && height != null,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("اعمال موقعیت و اندازه") }
                Text("${indices.size} لایهٔ قابل ویرایش · لایه‌های قفل‌شده از تغییر مستثنا هستند", color = Color(0xFF8792A8), fontSize = 10.sp)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppStudioApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val buildScope = rememberCoroutineScope()
    val exportSettingsStore = remember(context) { ExportSettingsStore(context) }
    val initialExportSettings = remember(exportSettingsStore) { exportSettingsStore.load() }
    var selectedTab by remember { mutableStateOf("ساخت") }
    var selectedFileType by remember { mutableStateOf("عکس") }
    var projects by remember {
        mutableStateOf(ProjectRepository.load(context).ifEmpty {
            listOf(ProjectRepository.create(context, "پروژه من"))
        })
    }
    var activeProjectId by remember { mutableStateOf(projects.firstOrNull()?.id) }
    var files by remember { mutableStateOf(loadManagedFiles(context).filter { it.projectId == projects.firstOrNull()?.id }) }
    var projectName by remember { mutableStateOf("") }
    var showProjectDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var exportAppLabel by remember { mutableStateOf(initialExportSettings.appLabel) }
    var exportPackageId by remember { mutableStateOf(initialExportSettings.packageId) }
    var exportVersionName by remember { mutableStateOf(initialExportSettings.versionName) }
    var exportVersionCode by remember { mutableStateOf(initialExportSettings.versionCode) }
    var exportLauncherIcon by remember { mutableStateOf<ByteArray?>(null) }
    var renameProjectId by remember { mutableStateOf<String?>(null) }
    var renameValue by remember { mutableStateOf("") }
    var showPreview by remember { mutableStateOf(false) }
    var previewDevice by remember { mutableStateOf("موبایل") }
    var previewReloadKey by remember { mutableIntStateOf(0) }
    var previewPdfFile by remember { mutableStateOf<java.io.File?>(null) }
    var selectingBackgroundMusic by remember { mutableStateOf(false) }
    var selectingBackgroundImage by remember { mutableStateOf(false) }
    val activeProject = projects.firstOrNull { it.id == activeProjectId }
    var appSettings by remember { mutableStateOf(activeProject?.appSettings ?: StudioAppSettings()) }
    var canvasBlocks by remember {
        mutableStateOf(activeProject?.blocks?.map {
            CanvasBlock(it.type, it.text, it.textColor, it.backgroundColor, it.fontSize, it.id, it.buttonAction, it.buttonTarget, it.menuGroup, it.buttonConfirmation, it.buttonActions, it.buttonBorderColor, it.buttonShape, it.buttonEffect, it.buttonRadius, it.xDp, it.yDp, it.widthDp, it.heightDp, it.locked, it.groupId, it.layerName, it.visible, it.groupName, it.groupColor)
        } ?: loadCanvas(context))
    }
    var selectedBlock by remember { mutableIntStateOf(-1) }
    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedBlockIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var editingLayerId by remember { mutableStateOf<String?>(null) }
    var layerNameDraft by remember { mutableStateOf("") }
    var editingGroupId by remember { mutableStateOf<String?>(null) }
    var groupNameDraft by remember { mutableStateOf("") }
    var layersPanelExpanded by remember { mutableStateOf(true) }
    var collapsedGroupIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var dropTargetLayerId by remember { mutableStateOf<String?>(null) }
    var pendingLayerDropTargetId by remember { mutableStateOf<String?>(null) }
    var pendingLayerDropDirection by remember { mutableIntStateOf(0) }
    var verticalAlignmentGuide by remember { mutableStateOf(false) }
    var horizontalAlignmentGuide by remember { mutableStateOf(false) }
    var html by remember { mutableStateOf(activeProject?.html ?: ProjectRepository.defaultHtml()) }
    var notice by remember { mutableStateOf<String?>(null) }
    var buildProgress by remember { mutableStateOf<BuildProgressUpdate?>(null) }

    fun persistWorkspace(updatedHtml: String = html, updatedBlocks: List<CanvasBlock> = canvasBlocks) {
        val current = projects.firstOrNull { it.id == activeProjectId } ?: return
        val storedBlocks = updatedBlocks.map { block ->
            StudioBlock(
                block.id,
                block.kind, block.text, block.textColor, block.backgroundColor, block.fontSize,
                block.buttonAction, block.buttonTarget, block.menuGroup, block.buttonConfirmation, block.buttonActions, block.buttonBorderColor, block.buttonShape, block.buttonEffect, block.buttonRadius, block.xDp, block.yDp, block.widthDp, block.heightDp, block.locked, block.groupId, block.layerName, block.visible, block.groupName, block.groupColor
            )
        }
        ProjectRepository.update(context, current.copy(html = updatedHtml, blocks = storedBlocks, appSettings = appSettings))
        projects = ProjectRepository.load(context)
    }

    var undoHistory by remember { mutableStateOf<List<List<CanvasBlock>>>(emptyList()) }
    var redoHistory by remember { mutableStateOf<List<List<CanvasBlock>>>(emptyList()) }

    fun recordCanvasHistory() {
        undoHistory = (undoHistory + listOf(canvasBlocks.toList())).takeLast(40)
        redoHistory = emptyList()
    }

    fun undoCanvasEdit() {
        if (undoHistory.isEmpty()) return
        redoHistory = (redoHistory + listOf(canvasBlocks.toList())).takeLast(40)
        canvasBlocks = undoHistory.last()
        undoHistory = undoHistory.dropLast(1)
        selectedBlock = selectedBlock.coerceIn(-1, canvasBlocks.lastIndex)
        selectedBlockIds = selectedBlockIds.intersect(canvasBlocks.map { it.id }.toSet())
        saveCanvas(context, canvasBlocks)
        persistWorkspace(updatedBlocks = canvasBlocks)
    }

    fun redoCanvasEdit() {
        if (redoHistory.isEmpty()) return
        undoHistory = (undoHistory + listOf(canvasBlocks.toList())).takeLast(40)
        canvasBlocks = redoHistory.last()
        redoHistory = redoHistory.dropLast(1)
        selectedBlock = selectedBlock.coerceIn(-1, canvasBlocks.lastIndex)
        selectedBlockIds = selectedBlockIds.intersect(canvasBlocks.map { it.id }.toSet())
        saveCanvas(context, canvasBlocks)
        persistWorkspace(updatedBlocks = canvasBlocks)
    }

    fun saveAppSettings(updated: StudioAppSettings) {
        appSettings = updated.copy(
            fontScale = updated.fontScale.coerceIn(0.8f, 1.4f),
            backgroundMusicVolume = updated.backgroundMusicVolume.coerceIn(0f, 1f)
        )
        val updatedHtml = if (canvasBlocks.isNotEmpty()) {
            buildHtmlFromBlocks(canvasBlocks, activeProject?.name ?: "برنامه من", appSettings, activeProjectId ?: "app")
        } else html
        html = updatedHtml
        persistWorkspace(updatedHtml = updatedHtml)
    }

    fun openProject(project: StudioProject) {
        undoHistory = emptyList()
        redoHistory = emptyList()
        activeProjectId = project.id
        collapsedGroupIds = emptySet()
        files = loadManagedFiles(context).filter { it.projectId == project.id }
        html = project.html
        appSettings = project.appSettings
        canvasBlocks = project.blocks.map {
            CanvasBlock(it.type, it.text, it.textColor, it.backgroundColor, it.fontSize, it.id, it.buttonAction, it.buttonTarget, it.menuGroup, it.buttonConfirmation, it.buttonActions, it.buttonBorderColor, it.buttonShape, it.buttonEffect, it.buttonRadius, it.xDp, it.yDp, it.widthDp, it.heightDp, it.locked, it.groupId, it.layerName, it.visible, it.groupName, it.groupColor)
        }
        selectedBlock = -1
        selectedBlockIds = emptySet()
        multiSelectMode = false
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


    val visualVideoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            try {
                val projectId = activeProjectId ?: throw IllegalStateException("پروژه فعالی انتخاب نشده است.")
                val mime = context.contentResolver.getType(uri) ?: "video/mp4"
                require(mime.startsWith("video/")) { "فایل انتخاب‌شده ویدیو نیست." }
                val name = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }?.takeIf { it.isNotBlank() } ?: "video.mp4"
                val stream = context.contentResolver.openInputStream(uri) ?: throw IllegalStateException("خواندن ویدیو ممکن نشد.")
                val ref = ProjectAssets.storeFile(context, projectId, name, mime, stream)
                val replacing = selectedBlock in canvasBlocks.indices && canvasBlocks[selectedBlock].kind == "ویدیو"
                val old = if (replacing) canvasBlocks[selectedBlock].text else null
                val next = if (replacing) canvasBlocks.toMutableList().also { it[selectedBlock] = it[selectedBlock].copy(text = ref) } else canvasBlocks + CanvasBlock("ویدیو", ref)
                if (old != null) ProjectAssets.deleteAsset(context, projectId, old)
                canvasBlocks = next
                if (!replacing) selectedBlock = next.lastIndex
                saveCanvas(context, next); persistWorkspace(updatedBlocks = next)
                notice = "ویدیو به طراحی اضافه شد."
            } catch (error: Exception) { notice = error.localizedMessage ?: "افزودن ویدیو ناموفق بود." }
        }
    }

    val backgroundImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            try {
                val projectId = activeProjectId ?: throw IllegalStateException("پروژه فعالی انتخاب نشده است.")
                val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                require(mime.startsWith("image/")) { "فایل انتخاب‌شده تصویر نیست." }
                val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }?.takeIf { it.isNotBlank() } ?: "background.jpg"
                val stream = context.contentResolver.openInputStream(uri) ?: throw IllegalStateException("خواندن تصویر ممکن نشد.")
                val ref = ProjectAssets.storeFile(context, projectId, name, mime, stream)
                val previous = appSettings.backgroundImageRef
                saveAppSettings(appSettings.copy(backgroundImageRef = ref))
                if (previous.isNotBlank() && previous != ref) ProjectAssets.deleteAsset(context, projectId, previous)
                selectingBackgroundImage = false
                notice = "تصویر پس‌زمینه ذخیره شد."
            } catch (error: Exception) {
                selectingBackgroundImage = false
                notice = error.localizedMessage ?: "انتخاب تصویر پس‌زمینه ناموفق بود."
            }
        } else selectingBackgroundImage = false
    }

    val visualAudioPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            try {
                val projectId = activeProjectId ?: throw IllegalStateException("پروژه فعالی انتخاب نشده است.")
                val mime = context.contentResolver.getType(uri) ?: "audio/mpeg"
                require(mime.startsWith("audio/")) { "فایل انتخاب‌شده صوتی نیست." }
                val name = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }?.takeIf { it.isNotBlank() } ?: "audio.mp3"
                val stream = context.contentResolver.openInputStream(uri) ?: throw IllegalStateException("خواندن فایل صوتی ممکن نشد.")
                val ref = ProjectAssets.storeFile(context, projectId, name, mime, stream)
                if (selectingBackgroundMusic) {
                    saveAppSettings(appSettings.copy(backgroundMusicRef = ref, backgroundMusicEnabled = true))
                    selectingBackgroundMusic = false
                    notice = "موسیقی زمینه به پروژه اضافه شد."
                } else {
                    val replacing = selectedBlock in canvasBlocks.indices && canvasBlocks[selectedBlock].kind == "صوت"
                    val old = if (replacing) canvasBlocks[selectedBlock].text else null
                    val next = if (replacing) canvasBlocks.toMutableList().also { it[selectedBlock] = it[selectedBlock].copy(text = ref) } else canvasBlocks + CanvasBlock("صوت", ref)
                    if (old != null) ProjectAssets.deleteAsset(context, projectId, old)
                    canvasBlocks = next
                    if (!replacing) selectedBlock = next.lastIndex
                    saveCanvas(context, next)
                    persistWorkspace(updatedBlocks = next)
                    notice = "فایل صوتی به طراحی اضافه شد."
                }
            } catch (error: Exception) {
                selectingBackgroundMusic = false
                notice = error.localizedMessage ?: "افزودن فایل صوتی ناموفق بود."
            }
        } else {
            selectingBackgroundMusic = false
        }
    }

    val htmlExportPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                    val settingsHtml = AppStudioRuntimeSettings.inject(html, appSettings, activeProjectId ?: "app")
                    it.write(activeProjectId?.let { id -> ProjectAssets.exportHtml(context, id, settingsHtml) } ?: settingsHtml)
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
                val current = project.copy(html = html, appSettings = appSettings)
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

    val apkOutputPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { uri ->
        if (uri != null) {
            val projectId = activeProjectId
            val label = exportAppLabel.trim()
            val packageId = exportPackageId.trim()
            val versionName = exportVersionName.trim()
            val versionCode = exportVersionCode.toIntOrNull() ?: 1
            if (projectId == null) {
                notice = "ابتدا یک پروژه را انتخاب کنید."
            } else {
                // Always rebuild from the current visual blocks before APK export so media
                // cannot leak into the page outside its assigned button submenu.
                val htmlSnapshot = if (canvasBlocks.isNotEmpty()) {
                    buildHtmlFromBlocks(canvasBlocks, activeProject?.name ?: "پیش‌نمایش", appSettings, projectId)
                } else AppStudioRuntimeSettings.inject(html, appSettings, projectId)
                html = htmlSnapshot
                persistWorkspace(updatedHtml = htmlSnapshot)
                val iconSnapshot = exportLauncherIcon?.copyOf()
                buildScope.launch {
                    val buildStartedAt = android.os.SystemClock.elapsedRealtime()
                    notice = "ساخت APK روی گوشی آغاز شد؛ زمان مراحل ساخت در گزارش ثبت می‌شود."
                    try {
                        val mediaSnapshot = ProjectAssets.listBuildMedia(context, projectId)
                            .map { (path, file) -> AppStudioBuildMedia(path, file) }
                        val selectedFileReferences = canvasBlocks
                            .filter { it.kind == "دکمه" && it.buttonAction == "file" }
                            .map { it.buttonTarget }
                        val missingButtonFiles = ProjectAssets.missingButtonMediaReferences(
                            selectedFileReferences,
                            mediaSnapshot.map { it.relativePath }.toSet()
                        )
                        check(missingButtonFiles.isEmpty()) {
                            "فایل انتخاب‌شده برای یکی از دکمه‌ها در منابع پروژه پیدا نشد: ${missingButtonFiles.joinToString()}. فایل را دوباره به کتابخانه رسانه اضافه و برای دکمه انتخاب کنید."
                        }
                        val result = AppStudioBuildEngine.buildHtmlProject(
                            context = context,
                            projectId = projectId,
                            appLabel = label,
                            packageName = packageId,
                            html = htmlSnapshot,
                            media = mediaSnapshot,
                            launcherIconPng = iconSnapshot,
                            versionCode = versionCode,
                            versionName = versionName,
                            onProgress = { update ->
                                buildScope.launch { buildProgress = update }
                            }
                        )
                        check(result.status == BuildStatus.SUCCESS) {
                            result.errorMessage ?: result.logs.lastOrNull()?.message ?: "ساخت APK ناموفق بود."
                        }
                        val signedApk = result.artifacts.firstOrNull { it.stage == BuildStage.SIGN }
                            ?: throw IllegalStateException("فایل APK امضاشده در خروجی موتور پیدا نشد.")
                        val apkFile = java.io.File(signedApk.path)
                        check(apkFile.isFile && apkFile.length() > 0) { "فایل APK خروجی معتبر نیست." }
                        context.contentResolver.openOutputStream(uri)?.use { output ->
                            apkFile.inputStream().use { input -> input.copyTo(output) }
                        } ?: throw IllegalStateException("ذخیره فایل APK ممکن نشد.")
                        val elapsedSeconds = (android.os.SystemClock.elapsedRealtime() - buildStartedAt) / 1000
                        notice = "APK در ${elapsedSeconds} ثانیه ساخته و ذخیره شد. این نسخه با کلید آزمایشی امضا شده است."
                        buildProgress = null
                    } catch (error: Exception) {
                        buildProgress = null
                        notice = "ساخت APK ناموفق بود: ${error.localizedMessage ?: "خطای ناشناخته"}"
                    }
                }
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
            val projectId = activeProjectId ?: throw IllegalStateException("ابتدا یک پروژه انتخاب کنید.")
            val displayName = queryDisplayName(context, selectedUri)
            val assetRef = context.contentResolver.openInputStream(selectedUri)?.use { input ->
                ProjectAssets.storeFile(context, projectId, displayName, context.contentResolver.getType(selectedUri), input)
            } ?: throw IllegalStateException("خواندن فایل انتخاب‌شده ممکن نشد.")
            val newFile = ManagedFile(
                uri = assetRef,
                category = selectedFileType,
                displayName = displayName,
                projectId = projectId
            )
            files = files + newFile
            saveManagedFiles(context, loadManagedFiles(context).filterNot { it.projectId == projectId } + files)
            notice = "فایل در منابع داخلی همین پروژه ذخیره شد و برای بسته‌بندی آفلاین آماده است."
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
                            Text("اندروید من", fontSize = 20.sp, color = Color(0xFF17233C), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            Text("سازنده اپلیکیشن آفلاین", fontSize = 11.sp, color = Color(0xFF8792A8))
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("فایل‌ها", "برنامه", "ویرایشگر", "تنظیمات اپ", "پرداخت", "تبلیغات", "ساخت").forEach { tab ->
                        val active = selectedTab == tab
                        val tabIcon = when (tab) {
                            "فایل‌ها" -> Icons.Default.FolderOpen
                            "برنامه" -> Icons.Default.Apps
                            "ویرایشگر" -> Icons.Default.Widgets
                            "تنظیمات اپ" -> Icons.Default.Settings
                            "پرداخت" -> Icons.Default.AccountBalanceWallet
                            "تبلیغات" -> Icons.Default.Campaign
                            else -> Icons.Default.Code
                        }
                        Surface(
                            onClick = { selectedTab = tab },
                            shape = RoundedCornerShape(15.dp),
                            color = if (active) Color(0xFF315FEA) else Color(0xFFF3F5FA),
                            border = if (active) null else androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE9EDF5))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Icon(tabIcon, contentDescription = tab, tint = if (active) Color.White else Color(0xFF71809A), modifier = Modifier.size(17.dp))
                                Text(
                                    tab,
                                    color = if (active) Color.White else Color(0xFF53627B),
                                    fontSize = 12.sp,
                                    fontWeight = if (active) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Medium
                                )
                            }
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
                        selected = if (label == "خانه") selectedTab !in listOf("پروژه‌ها", "برنامه", "تنظیمات", "تنظیمات اپ") else selectedTab == label,
                        onClick = { selectedTab = label },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label) }
                    )
                }
            }
        }
    ) { padding ->
        when (selectedTab) {
            "فایل‌ها" -> Column(
                Modifier.fillMaxSize().padding(padding).background(Color(0xFFF5F7FC)).padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("کتابخانه رسانه", fontSize = 22.sp, color = Color(0xFF17233C), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        Text("فایل‌های مورد استفاده در پروژه", fontSize = 12.sp, color = Color(0xFF8792A8))
                    }
                    Surface(color = Color(0xFFEAF0FF), shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.Default.FolderOpen, null, tint = Color(0xFF315FEA), modifier = Modifier.padding(11.dp).size(21.dp))
                    }
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 15.dp, bottom = 13.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    fileTypes.keys.forEach { type ->
                        val icon = when (type) {
                            "عکس" -> Icons.Default.Image
                            "موسیقی" -> Icons.Default.MusicNote
                            "ویدیو" -> Icons.Default.VideoFile
                            "پی‌دی‌اف" -> Icons.Default.PictureAsPdf
                            else -> Icons.Default.FontDownload
                        }
                        val active = selectedFileType == type
                        Surface(
                            onClick = { selectedFileType = type },
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) Color(0xFF315FEA) else Color.White,
                            border = if (active) null else androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE8ECF4))
                        ) {
                            Row(Modifier.padding(horizontal = 13.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                Icon(icon, null, tint = if (active) Color.White else Color(0xFF71809A), modifier = Modifier.size(17.dp))
                                Text(type, fontSize = 12.sp, color = if (active) Color.White else Color(0xFF53627B), fontWeight = if (active) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Medium)
                            }
                        }
                    }
                }
                val visibleFiles = files.filter { it.category == selectedFileType }
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(selectedFileType, fontSize = 15.sp, color = Color(0xFF17233C), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                        Text("${visibleFiles.size} فایل", fontSize = 11.sp, color = Color(0xFF8792A8))
                    }
                    FilledTonalButton(
                        onClick = { filePicker.launch(arrayOf(fileTypes[selectedFileType] ?: "*/*")) },
                        shape = RoundedCornerShape(13.dp),
                        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 9.dp)
                    ) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("افزودن فایل", fontSize = 12.sp)
                    }
                }
                if (visibleFiles.isEmpty()) {
                    Card(
                        Modifier.fillMaxWidth().weight(1f),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)
                    ) {
                        Column(Modifier.fillMaxSize().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Box(Modifier.size(68.dp).background(Color(0xFFEFF3FF), CircleShape), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Inventory2, null, tint = Color(0xFF315FEA), modifier = Modifier.size(31.dp))
                            }
                            Spacer(Modifier.height(14.dp))
                            Text("کتابخانه خالی است", color = Color(0xFF17233C), fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                            Text("برای استفاده در اپلیکیشن، فایل‌های خود را اضافه کنید.", color = Color(0xFF8792A8), fontSize = 12.sp)
                            Spacer(Modifier.height(13.dp))
                            OutlinedButton(onClick = { filePicker.launch(arrayOf(fileTypes[selectedFileType] ?: "*/*")) }, shape = RoundedCornerShape(12.dp)) {
                                Icon(Icons.Default.UploadFile, null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("انتخاب فایل")
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        items(visibleFiles, key = { it.uri }) { file ->
                            Card(
                                Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(17.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                            ) {
                                Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 5.dp, top = 7.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(46.dp).background(Color(0xFFF0F4FF), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                                        Icon(when (file.category) {
                                            "عکس" -> Icons.Default.Image
                                            "موسیقی" -> Icons.Default.MusicNote
                                            "ویدیو" -> Icons.Default.VideoFile
                                            "پی‌دی‌اف" -> Icons.Default.PictureAsPdf
                                            else -> Icons.Default.InsertDriveFile
                                        }, null, tint = Color(0xFF315FEA), modifier = Modifier.size(23.dp))
                                    }
                                    Column(Modifier.weight(1f).padding(horizontal = 11.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(file.displayName, fontSize = 12.sp, maxLines = 1, color = Color(0xFF17233C), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                                        Text(ProjectAssets.relativePath(file.uri), fontSize = 10.sp, color = Color(0xFF8792A8), maxLines = 1)
                                    }
                                    IconButton(onClick = {
                                        val relativePath = ProjectAssets.relativePath(file.uri)
                                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("مسیر منبع پروژه", relativePath))
                                        notice = "مسیر $relativePath کپی شد؛ آن را در src یا url فایل HTML/CSS قرار دهید."
                                    }) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "کپی مسیر فایل", tint = Color(0xFF64748B), modifier = Modifier.size(19.dp))
                                    }
                                    IconButton(onClick = {
                                        files = files.filterNot { it.uri == file.uri }
                                        saveManagedFiles(context, loadManagedFiles(context).filterNot { it.projectId == file.projectId } + files)
                                        ProjectAssets.deleteAsset(context, file.projectId, file.uri)
                                    }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "حذف فایل", tint = Color(0xFFDC6470), modifier = Modifier.size(19.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "برنامه", "پروژه‌ها" -> Column(
                Modifier.fillMaxSize().padding(padding).background(Color(0xFFF5F7FC)).padding(horizontal = 16.dp, vertical = 15.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("فضای پروژه‌ها", color = Color(0xFF17233C), fontSize = 23.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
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
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(11.dp),
                        contentPadding = PaddingValues(bottom = 20.dp)
                    ) {
                        items(projects, key = { it.id }) { project ->
                            Card(
                                Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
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
                                            Modifier.size(48.dp).background(if (project.id == activeProjectId) Color(0xFFE7F7F3) else Color(0xFFEEF2FF), RoundedCornerShape(15.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.Apps, null, tint = if (project.id == activeProjectId) Color(0xFF159887) else Color(0xFF315FEA), modifier = Modifier.size(24.dp))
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
                    html = buildHtmlFromBlocks(canvasBlocks, activeProject?.name ?: "برنامه من", appSettings, activeProjectId ?: "app")
                    persistWorkspace(updatedHtml = html)
                    selectedTab = "ساخت"
                    showPreview = true
                },
                blocks = canvasBlocks,
                selectedIndex = selectedBlock,
                previewBaseUrl = activeProjectId?.let { ProjectAssets.previewBaseUrl(context, it) } ?: "",
                buttonMedia = activeProjectId?.let { id -> ProjectAssets.listBuildMedia(context, id).map { (_, file) -> file.name to ("appstudio-asset:" + file.name) } } ?: emptyList(),
                onPickImage = { visualImagePicker.launch("image/*") },
                onPickVideo = { visualVideoPicker.launch("video/*") },
                onPickAudio = { visualAudioPicker.launch("audio/*") },
                onMove = { index, delta ->
                    val target = index + delta
                    if (target in canvasBlocks.indices) {
                        val next = canvasBlocks.toMutableList().apply {
                            add(target, removeAt(index))
                        }
                        recordCanvasHistory()
                    canvasBlocks = next
                        selectedBlock = target
                        saveCanvas(context, next)
                        persistWorkspace(updatedBlocks = next)
                    }
                },
                onSelect = { selectedBlock = it },
                onAdd = { kind, text ->
                    val next = canvasBlocks + CanvasBlock(kind, text)
                    recordCanvasHistory()
                    canvasBlocks = next
                    selectedBlock = next.lastIndex
                    saveCanvas(context, next)
                    persistWorkspace(updatedBlocks = next)
                },
                onEdit = { index, text ->
                    val next = canvasBlocks.toMutableList().also { it[index] = it[index].copy(text = text) }
                    recordCanvasHistory()
                    canvasBlocks = next
                    saveCanvas(context, next)
                    persistWorkspace(updatedBlocks = next)
                },
                onButtonBorderStyle = { index, borderColor ->
                    val next = canvasBlocks.toMutableList().also { it[index] = it[index].copy(buttonBorderColor = borderColor) }
                    recordCanvasHistory()
                    canvasBlocks = next
                    saveCanvas(context, next)
                    persistWorkspace(updatedBlocks = next)
                },
                onButtonVisualStyle = { index, shape, effect, radius ->
                    val next = canvasBlocks.toMutableList().also { it[index] = it[index].copy(buttonShape = shape, buttonEffect = effect, buttonRadius = radius.coerceIn(0, 48)) }
                    recordCanvasHistory()
                    canvasBlocks = next
                    saveCanvas(context, next)
                    persistWorkspace(updatedBlocks = next)
                },
                onButtonConfig = { index, action, target ->
                    val next = canvasBlocks.toMutableList().also {
                        it[index] = it[index].copy(
                            buttonAction = action,
                            buttonTarget = target,
                            buttonActions = if (action == "none" || action == "file") emptyList() else it[index].buttonActions
                        )
                    }
                    recordCanvasHistory()
                    canvasBlocks = next
                    saveCanvas(context, next)
                    persistWorkspace(updatedBlocks = next)
                },
                onButtonMenuGroup = { index, menuGroup ->
                    val next = canvasBlocks.toMutableList().also { it[index] = it[index].copy(menuGroup = menuGroup) }
                    recordCanvasHistory()
                    canvasBlocks = next
                    saveCanvas(context, next)
                    persistWorkspace(updatedBlocks = next)
                },
                onButtonConfirmation = { index, message ->
                    val next = canvasBlocks.toMutableList().also { it[index] = it[index].copy(buttonConfirmation = message) }
                    recordCanvasHistory()
                    canvasBlocks = next
                    saveCanvas(context, next)
                    persistWorkspace(updatedBlocks = next)
                },
                onButtonActions = { index, steps ->
                    val next = canvasBlocks.toMutableList().also { it[index] = it[index].copy(buttonActions = steps) }
                    recordCanvasHistory()
                    canvasBlocks = next
                    saveCanvas(context, next)
                    persistWorkspace(updatedBlocks = next)
                },
                onStyle = { index, textColor, backgroundColor, fontSize ->
                    val next = canvasBlocks.toMutableList().also {
                        it[index] = it[index].copy(textColor = textColor, backgroundColor = backgroundColor, fontSize = fontSize.coerceIn(10, 48))
                    }
                    recordCanvasHistory()
                    canvasBlocks = next
                    saveCanvas(context, next)
                    persistWorkspace(updatedBlocks = next)
                },
                onDelete = { index ->
                    // Keep media assets in the project so undo can restore deleted media blocks.
                    val next = canvasBlocks.filterIndexed { i, _ -> i != index }
                    recordCanvasHistory()
                    canvasBlocks = next
                    selectedBlock = -1
                    saveCanvas(context, next)
                    persistWorkspace(updatedBlocks = next)
                },
                modifier = Modifier.fillMaxSize().padding(padding)
            )

            "تنظیمات اپ" -> Column(
                Modifier.fillMaxSize().padding(padding).background(Color(0xFFF5F7FC))
                    .verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("تنظیمات اپلیکیشن خروجی", color = Color(0xFF17233C), fontSize = 22.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                Text(activeProject?.name ?: "ابتدا یک پروژه انتخاب کنید", color = Color(0xFF8792A8), fontSize = 12.sp)
                if (activeProject == null) {
                    Text("برای ویرایش تنظیمات، ابتدا یک پروژه بسازید یا انتخاب کنید.")
                } else {
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("ظاهر برنامه", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = Color(0xFF17233C))
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("حالت تاریک")
                                    Text("کاربر می‌تواند در تنظیمات اپ خروجی آن را تغییر دهد.", fontSize = 11.sp, color = Color.Gray)
                                }
                                Switch(checked = appSettings.darkMode, onCheckedChange = { saveAppSettings(appSettings.copy(darkMode = it)) })
                            }
                            Text("اندازه نوشته: ${(appSettings.fontScale * 100).toInt()}%")
                            Slider(value = appSettings.fontScale, onValueChange = { saveAppSettings(appSettings.copy(fontScale = it)) }, valueRange = 0.8f..1.4f)
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("نمایش دکمه تنظیمات در اپ خروجی")
                                    Text("دکمه چرخ‌دنده برای بازکردن تنظیمات داخل برنامه.", fontSize = 11.sp, color = Color.Gray)
                                }
                                Switch(checked = appSettings.showSettingsButton, onCheckedChange = { saveAppSettings(appSettings.copy(showSettingsButton = it)) })
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("صدای رسانه‌های داخل برنامه")
                                    Text("این گزینه صدای فایل‌های صوتی و ویدیویی صفحه را کنترل می‌کند.", fontSize = 11.sp, color = Color.Gray)
                                }
                                Switch(checked = appSettings.appSoundEnabled, onCheckedChange = { saveAppSettings(appSettings.copy(appSoundEnabled = it)) })
                            }
                        }
                    }
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("تصویر پس‌زمینه", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = Color(0xFF17233C))
                            Text(if (appSettings.backgroundImageRef.isBlank()) "هنوز تصویری انتخاب نشده است." else "تصویر انتخاب‌شده: ${runCatching { ProjectAssets.relativePath(appSettings.backgroundImageRef).substringAfterLast('/') }.getOrDefault("تصویر")}", fontSize = 12.sp, color = Color.Gray)
                            val backgroundBitmap = remember(appSettings.backgroundImageRef, activeProjectId) {
                                runCatching {
                                    val projectId = activeProjectId ?: return@remember null
                                    val relative = ProjectAssets.relativePath(appSettings.backgroundImageRef)
                                    BitmapFactory.decodeFile(java.io.File(java.io.File(context.filesDir, "projects/$projectId"), relative).absolutePath)?.asImageBitmap()
                                }.getOrNull()
                            }
                            if (backgroundBitmap != null) {
                                Image(bitmap = backgroundBitmap, contentDescription = "پیش‌نمایش تصویر پس‌زمینه", modifier = Modifier.fillMaxWidth().height(150.dp), contentScale = ContentScale.Crop)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { selectingBackgroundImage = true; backgroundImagePicker.launch("image/*") }) {
                                    Icon(Icons.Default.Image, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (appSettings.backgroundImageRef.isBlank()) "انتخاب تصویر" else "تغییر تصویر")
                                }
                                if (appSettings.backgroundImageRef.isNotBlank()) {
                                    OutlinedButton(onClick = {
                                        val old = appSettings.backgroundImageRef
                                        saveAppSettings(appSettings.copy(backgroundImageRef = ""))
                                        activeProjectId?.let { ProjectAssets.deleteAsset(context, it, old) }
                                    }) { Text("حذف تصویر") }
                                }
                            }
                            Text("نحوه نمایش تصویر")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("cover" to "پوشش کامل", "contain" to "بدون برش", "fill" to "کشیده").forEach { (value, label) ->
                                    FilterChip(selected = appSettings.backgroundImageFit == value, onClick = { saveAppSettings(appSettings.copy(backgroundImageFit = value)) }, label = { Text(label) })
                                }
                            }
                        }
                    }
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("طراحی دکمه‌ها", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = Color(0xFF17233C))
                            Text("شکل: ${appSettings.buttonShape}", fontSize = 12.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("rounded" to "گرد", "rectangle" to "مستطیل", "pill" to "کپسولی", "circle" to "دایره‌ای").forEach { (value, label) ->
                                    FilterChip(selected = appSettings.buttonShape == value, onClick = { saveAppSettings(appSettings.copy(buttonShape = value)) }, label = { Text(label) })
                                }
                            }
                            Text("جلوه: ${appSettings.buttonEffect}", fontSize = 12.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("flat" to "ساده", "raised" to "برجسته", "neumorphic" to "نئومورفیک", "glossy" to "براق سه‌بعدی").forEach { (value, label) ->
                                    FilterChip(selected = appSettings.buttonEffect == value, onClick = { saveAppSettings(appSettings.copy(buttonEffect = value)) }, label = { Text(label) })
                                }
                            }
                            var fillHex by remember(appSettings.buttonFillColor) { mutableStateOf(appSettings.buttonFillColor) }
                            var textHex by remember(appSettings.buttonTextColor) { mutableStateOf(appSettings.buttonTextColor) }
                            var borderHex by remember(appSettings.buttonBorderColor) { mutableStateOf(appSettings.buttonBorderColor) }
                            Text("رنگ‌های اختصاصی دکمه", fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                            OutlinedTextField(value = fillHex, onValueChange = { value ->
                                fillHex = value.uppercase().take(7)
                                if (fillHex.matches(Regex("^#[0-9A-F]{6}$"))) saveAppSettings(appSettings.copy(buttonFillColor = fillHex))
                            }, label = { Text("رنگ زمینه (HEX)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = textHex, onValueChange = { value ->
                                textHex = value.uppercase().take(7)
                                if (textHex.matches(Regex("^#[0-9A-F]{6}$"))) saveAppSettings(appSettings.copy(buttonTextColor = textHex))
                            }, label = { Text("رنگ نوشته (HEX)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = borderHex, onValueChange = { value ->
                                borderHex = value.uppercase().take(7)
                                if (borderHex.matches(Regex("^#[0-9A-F]{6}$"))) saveAppSettings(appSettings.copy(buttonBorderColor = borderHex))
                            }, label = { Text("رنگ حاشیه (HEX)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Text("نمونه رنگ‌ها: ${appSettings.buttonFillColor} · ${appSettings.buttonTextColor} · ${appSettings.buttonBorderColor}", fontSize = 11.sp, color = Color.Gray)
                            Text("پیش‌نمایش زنده", fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                            val previewShape = when (appSettings.buttonShape) {
                                "rectangle" -> RoundedCornerShape(0.dp)
                                "pill" -> RoundedCornerShape(50)
                                "circle" -> CircleShape
                                else -> RoundedCornerShape(appSettings.buttonRadius.dp)
                            }
                            val previewElevation = if (appSettings.reduceVisualEffects || appSettings.buttonEffect == "flat") 0.dp
                                else (appSettings.buttonDepth * appSettings.buttonShadowIntensity).dp
                            Box(
                                Modifier.fillMaxWidth().background(Color(0xFFF0F2F7), RoundedCornerShape(16.dp)).padding(18.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Button(
                                    onClick = { notice = "این فقط پیش‌نمایش ظاهر دکمه است." },
                                    shape = previewShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = colorFromHex(appSettings.buttonFillColor), contentColor = colorFromHex(appSettings.buttonTextColor)),
                                    elevation = ButtonDefaults.buttonElevation(defaultElevation = previewElevation, pressedElevation = if (appSettings.buttonAnimationEnabled) 1.dp else previewElevation, disabledElevation = 0.dp),
                                    border = if (appSettings.buttonBorderWidth > 0) androidx.compose.foundation.BorderStroke(appSettings.buttonBorderWidth.dp, colorFromHex(appSettings.buttonBorderColor)) else null
                                ) {
                                    Text("دکمه نمونه")
                                }
                            }
                            Text("با تغییر گزینه‌ها، پیش‌نمایش همین‌جا به‌روزرسانی می‌شود.", fontSize = 11.sp, color = Color.Gray)
                            Text("گردی گوشه‌ها: ${appSettings.buttonRadius} dp")
                            Slider(value = appSettings.buttonRadius.toFloat(), onValueChange = { saveAppSettings(appSettings.copy(buttonRadius = it.toInt())) }, valueRange = 0f..48f)
                            Text("عمق برجستگی: ${appSettings.buttonDepth}")
                            Slider(value = appSettings.buttonDepth.toFloat(), onValueChange = { saveAppSettings(appSettings.copy(buttonDepth = it.toInt())) }, valueRange = 0f..16f)
                            Text("شدت سایه: ${(appSettings.buttonShadowIntensity * 100).toInt()}%")
                            Slider(value = appSettings.buttonShadowIntensity, onValueChange = { saveAppSettings(appSettings.copy(buttonShadowIntensity = it)) }, valueRange = 0f..1f)
                            Text("زاویه نور: ${appSettings.buttonLightAngle}°")
                            Slider(value = appSettings.buttonLightAngle.toFloat(), onValueChange = { saveAppSettings(appSettings.copy(buttonLightAngle = it.toInt())) }, valueRange = 0f..360f)
                            Text("ضخامت حاشیه: ${appSettings.buttonBorderWidth} dp")
                            Slider(value = appSettings.buttonBorderWidth.toFloat(), onValueChange = { saveAppSettings(appSettings.copy(buttonBorderWidth = it.toInt())) }, valueRange = 0f..8f)
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("گرادیان و بازتاب براق", Modifier.weight(1f))
                                Switch(checked = appSettings.buttonGradientEnabled, onCheckedChange = { saveAppSettings(appSettings.copy(buttonGradientEnabled = it)) })
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("انیمیشن فشردن دکمه", Modifier.weight(1f))
                                Switch(checked = appSettings.buttonAnimationEnabled, onCheckedChange = { saveAppSettings(appSettings.copy(buttonAnimationEnabled = it)) })
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("حالت سبک برای گوشی‌های ضعیف")
                                    Text("سایه‌ها و جلوه‌های سنگین کاهش می‌یابند.", fontSize = 11.sp, color = Color.Gray)
                                }
                                Switch(checked = appSettings.reduceVisualEffects, onCheckedChange = { saveAppSettings(appSettings.copy(reduceVisualEffects = it)) })
                            }
                        }
                    }
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("موسیقی زمینه", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = Color(0xFF17233C))
                            Text(if (appSettings.backgroundMusicRef.isBlank()) "هنوز فایلی انتخاب نشده است." else "فایل انتخاب‌شده: ${ProjectAssets.relativePath(appSettings.backgroundMusicRef).substringAfterLast('/')}", fontSize = 12.sp, color = Color.Gray)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { selectingBackgroundMusic = true; visualAudioPicker.launch("audio/*") }) {
                                    Icon(Icons.Default.MusicNote, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (appSettings.backgroundMusicRef.isBlank()) "انتخاب موسیقی" else "تغییر موسیقی")
                                }
                                if (appSettings.backgroundMusicRef.isNotBlank()) {
                                    OutlinedButton(onClick = { saveAppSettings(appSettings.copy(backgroundMusicRef = "", backgroundMusicEnabled = false)) }) { Text("حذف انتخاب") }
                                }
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("فعال‌بودن موسیقی زمینه", Modifier.weight(1f))
                                Switch(checked = appSettings.backgroundMusicEnabled && appSettings.backgroundMusicRef.isNotBlank(), onCheckedChange = { saveAppSettings(appSettings.copy(backgroundMusicEnabled = it && appSettings.backgroundMusicRef.isNotBlank())) }, enabled = appSettings.backgroundMusicRef.isNotBlank())
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("تکرار خودکار", Modifier.weight(1f))
                                Switch(checked = appSettings.backgroundMusicLoop, onCheckedChange = { saveAppSettings(appSettings.copy(backgroundMusicLoop = it)) }, enabled = appSettings.backgroundMusicRef.isNotBlank())
                            }
                            Text("بلندی صدا: ${(appSettings.backgroundMusicVolume * 100).toInt()}%")
                            Slider(value = appSettings.backgroundMusicVolume, onValueChange = { saveAppSettings(appSettings.copy(backgroundMusicVolume = it)) }, valueRange = 0f..1f, enabled = appSettings.backgroundMusicRef.isNotBlank())
                            Text("به‌دلیل محدودیت مرورگرها، پخش موسیقی پس از اولین لمس کاربر آغاز می‌شود؛ با رفتن برنامه به پس‌زمینه متوقف و پس از بازگشت قابل ادامه است.", fontSize = 11.sp, color = Color.Gray, lineHeight = 17.sp)
                        }
                    }
                    OutlinedButton(onClick = { saveAppSettings(StudioAppSettings()) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("بازنشانی تنظیمات پروژه")
                    }
                }
            }

            "ساخت" -> {
                if (showPreview) {
                    Column(
                        Modifier.fillMaxSize().padding(padding).background(Color.White)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(onClick = { showPreview = false }) {
                                Icon(Icons.Default.ArrowBack, contentDescription = "بازگشت به ویرایشگر")
                            }
                            Column(Modifier.weight(1f)) {
                                Text("پیش‌نمایش زنده", fontSize = 14.sp, color = DeepNavy)
                                Text(activeProject?.name ?: "پروژه فعال", fontSize = 11.sp, color = Color(0xFF8792A8), maxLines = 1)
                            }
                            Row(
                                modifier = Modifier.background(Color(0xFFF1F4F9), RoundedCornerShape(14.dp)).padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                listOf("موبایل", "تبلت", "دسکتاپ").forEach { device ->
                                    val selected = previewDevice == device
                                    Surface(
                                        onClick = { previewDevice = device },
                                        shape = RoundedCornerShape(11.dp),
                                        color = if (selected) Color.White else Color.Transparent,
                                        shadowElevation = if (selected) 1.dp else 0.dp
                                    ) {
                                        Text(
                                            device,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                            color = if (selected) BrandBlue else Color(0xFF68758A),
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }
                            IconButton(onClick = { previewReloadKey++ }) {
                                Icon(Icons.Default.Refresh, contentDescription = "بارگذاری دوباره پیش‌نمایش", tint = Color(0xFF52627A))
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
                            key(activeProjectId, previewDevice, previewReloadKey) {
                                AndroidView(
                                    modifier = Modifier
                                        .width(minOf(targetWidth, maxWidth))
                                        .fillMaxHeight(),
                                factory = { viewContext ->
                                    WebView(viewContext).apply {
                                        val projectRoot = activeProjectId?.let { projectId ->
                                            java.io.File(java.io.File(viewContext.filesDir, "projects"), projectId).canonicalFile
                                        }
                                        val previewAssetLoader = projectRoot?.let { root ->
                                            WebViewAssetLoader.Builder()
                                                .addPathHandler(
                                                    "/project/",
                                                    WebViewAssetLoader.InternalStoragePathHandler(viewContext, root)
                                                )
                                                .build()
                                        }
                                        webViewClient = object : WebViewClient() {
                                            override fun shouldOverrideUrlLoading(
                                                view: WebView,
                                                request: android.webkit.WebResourceRequest
                                            ): Boolean {
                                                val uri = request.url
                                                if (uri.scheme == "appstudio-pdf" && uri.host == "open") {
                                                    val root = projectRoot
                                                    if (root == null) {
                                                        notice = "پروژهٔ فعالی برای بازکردن PDF وجود ندارد."
                                                        return true
                                                    }
                                                    return try {
                                                        val relativePath = uri.path.orEmpty().removePrefix("/")
                                                        val pdfFile = java.io.File(root, relativePath).canonicalFile
                                                        val rootPath = root.canonicalPath
                                                        if (pdfFile.canonicalPath.startsWith(rootPath + java.io.File.separator) &&
                                                            pdfFile.isFile && pdfFile.canRead() &&
                                                            pdfFile.extension.equals("pdf", ignoreCase = true)
                                                        ) {
                                                            previewPdfFile = pdfFile
                                                        } else {
                                                            notice = "فایل PDF پیدا نشد یا مسیر آن معتبر نیست."
                                                        }
                                                        true
                                                    } catch (error: Exception) {
                                                        android.util.Log.e("AppStudioPreview", "PDF_PREVIEW_ERROR url=$uri", error)
                                                        notice = "بازکردن فایل PDF ناموفق بود."
                                                        true
                                                    }
                                                }
                                                return false
                                            }

                                            override fun shouldInterceptRequest(
                                                view: WebView,
                                                request: android.webkit.WebResourceRequest
                                            ): android.webkit.WebResourceResponse? {
                                                val uri = request.url
                                                val path = uri.path.orEmpty()
                                                val isProjectImage = uri.host == "appassets.androidplatform.net" &&
                                                    path.startsWith("/project/") &&
                                                    listOf(".jpg", ".jpeg", ".png", ".webp", ".gif").any { path.endsWith(it, ignoreCase = true) }
                                                val isProjectMedia = uri.host == "appassets.androidplatform.net" &&
                                                    path.startsWith("/project/") &&
                                                    (path.endsWith(".mp4", ignoreCase = true) || path.endsWith(".webm", ignoreCase = true))
                                                if (isProjectImage) {
                                                    android.util.Log.i(
                                                        "AppStudioPreview",
                                                        "IMAGE_REQUEST method=${request.method} url=$uri mainFrame=${request.isForMainFrame}"
                                                    )
                                                    return try {
                                                        val response = previewAssetLoader?.shouldInterceptRequest(uri)
                                                        android.util.Log.i(
                                                            "AppStudioPreview",
                                                            "IMAGE_ASSET_LOADER_RESPONSE status=${response?.statusCode} mime=${response?.mimeType} url=$uri"
                                                        )
                                                        response
                                                    } catch (error: Exception) {
                                                        android.util.Log.e("AppStudioPreview", "IMAGE_ASSET_LOADER_ERROR url=$uri", error)
                                                        android.webkit.WebResourceResponse(
                                                            "text/plain", "UTF-8", 500, "Preview Image Error",
                                                            emptyMap(), ByteArray(0).inputStream()
                                                        )
                                                    }
                                                }
                                                if (isProjectMedia) {
                                                    val rangeHeader = request.requestHeaders.entries.firstOrNull { it.key.equals("Range", ignoreCase = true) }?.value
                                                    android.util.Log.i(
                                                        "AppStudioPreview",
                                                        "MEDIA_REQUEST method=${request.method} url=$uri range=$rangeHeader mainFrame=${request.isForMainFrame} gesture=${request.hasGesture()}"
                                                    )
                                                    // Use the exact same WebViewAssetLoader path that already serves project images/audio.
                                                    // This avoids the custom 206/InputStream response path while isolating the video-preview failure.
                                                    return try {
                                                        val response = previewAssetLoader?.shouldInterceptRequest(uri)
                                                        android.util.Log.i(
                                                            "AppStudioPreview",
                                                            "MEDIA_ASSET_LOADER_RESPONSE status=${response?.statusCode} mime=${response?.mimeType} headers=${response?.responseHeaders} range=$rangeHeader"
                                                        )
                                                        response
                                                    } catch (error: Exception) {
                                                        android.util.Log.e("AppStudioPreview", "MEDIA_ASSET_LOADER_ERROR url=$uri", error)
                                                        android.webkit.WebResourceResponse(
                                                            "text/plain", "UTF-8", 500, "Preview Media Error",
                                                            emptyMap(), ByteArray(0).inputStream()
                                                        )
                                                    }
                                                }
                                                return previewAssetLoader?.shouldInterceptRequest(uri)
                                            }

                                            override fun onReceivedHttpError(
                                                view: WebView,
                                                request: android.webkit.WebResourceRequest,
                                                errorResponse: android.webkit.WebResourceResponse
                                            ) {
                                                val uri = request.url
                                                val errorPath = uri.path.orEmpty()
                                                if (errorPath.let { it.endsWith(".mp4", true) || it.endsWith(".webm", true) }) {
                                                    android.util.Log.e(
                                                        "AppStudioPreview",
                                                        "MEDIA_HTTP_ERROR status=${errorResponse.statusCode} reason=${errorResponse.reasonPhrase} url=$uri headers=${errorResponse.responseHeaders}"
                                                    )
                                                } else if (listOf(".jpg", ".jpeg", ".png", ".webp", ".gif").any { errorPath.endsWith(it, true) }) {
                                                    android.util.Log.e(
                                                        "AppStudioPreview",
                                                        "IMAGE_HTTP_ERROR status=${errorResponse.statusCode} reason=${errorResponse.reasonPhrase} url=$uri headers=${errorResponse.responseHeaders}"
                                                    )
                                                }
                                                super.onReceivedHttpError(view, request, errorResponse)
                                            }

                                            override fun onReceivedError(
                                                view: WebView,
                                                request: android.webkit.WebResourceRequest,
                                                error: android.webkit.WebResourceError
                                            ) {
                                                val uri = request.url
                                                val errorPath = uri.path.orEmpty()
                                                if (errorPath.let { it.endsWith(".mp4", true) || it.endsWith(".webm", true) }) {
                                                    android.util.Log.e(
                                                        "AppStudioPreview",
                                                        "MEDIA_LOAD_ERROR code=${error.errorCode} description=${error.description} url=$uri"
                                                    )
                                                } else if (listOf(".jpg", ".jpeg", ".png", ".webp", ".gif").any { errorPath.endsWith(it, true) }) {
                                                    android.util.Log.e(
                                                        "AppStudioPreview",
                                                        "IMAGE_LOAD_ERROR code=${error.errorCode} description=${error.description} url=$uri"
                                                    )
                                                }
                                                super.onReceivedError(view, request, error)
                                            }
                                        }
                                        webChromeClient = object : android.webkit.WebChromeClient() {
                                            override fun onConsoleMessage(message: android.webkit.ConsoleMessage): Boolean {
                                                android.util.Log.d(
                                                    "AppStudioPreview",
                                                    "WEB_CONSOLE ${message.message()} -- line ${message.lineNumber()} of ${message.sourceId()}"
                                                )
                                                return true
                                            }
                                        }
                                        setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
                                        settings.javaScriptEnabled = true
                                        settings.mediaPlaybackRequiresUserGesture = false
                                        settings.domStorageEnabled = true
                                        settings.useWideViewPort = true
                                        settings.loadWithOverviewMode = false
                                        settings.builtInZoomControls = true
                                        settings.displayZoomControls = false
                                        // Preview assets are served through WebViewAssetLoader at
                                        // https://appassets.androidplatform.net/project/. Do not use file://
                                        // URLs here: Chromium's file media path can show controls/poster
                                        // without reliably streaming MP4 byte ranges.
                                        settings.allowFileAccess = false
                                        settings.allowContentAccess = false
                                        settings.allowFileAccessFromFileURLs = false
                                        settings.allowUniversalAccessFromFileURLs = false
                                        isVerticalScrollBarEnabled = true
                                        isHorizontalScrollBarEnabled = true
                                    }
                                },
                                update = { webView ->
                                    // Render the current visual blocks, not the last manually saved HTML snapshot.
                                    // File-button assignments update canvasBlocks immediately and must appear in preview.
                                    val rawContent = if (canvasBlocks.isNotEmpty()) {
                                        buildHtmlFromBlocks(canvasBlocks, activeProject?.name ?: "پیش‌نمایش", appSettings, activeProjectId ?: "app")
                                    } else html
                                    // Normalize older saved/imported PDF links before WebView renders them.
                                    val normalizedContent = AppStudioRuntimeSettings.inject(
                                        normalizeLegacyPdfLinks(rawContent), appSettings, activeProjectId ?: "app"
                                    )
                                    // DOM diagnostics are injected only into the in-app preview, never exported HTML/APKs.
                                    val content = if (activeProjectId != null) {
                                        appendHtmlSnippet(normalizedContent, previewImageDiagnosticsScript() + previewImagePageScript())
                                    } else normalizedContent
                                    // Use the same HTTPS origin handled by WebViewAssetLoader.
                                    // Relative media URLs (assets/name.mp4) then resolve to
                                    // /project/assets/name.mp4 and receive proper byte-range responses.
                                    val baseUrl = if (activeProjectId != null) {
                                        "https://appassets.androidplatform.net/project/"
                                    } else {
                                        "https://appstudio.local/"
                                    }
                                    // Include document, project asset root and reload token to avoid stale media.
                                    val documentKey = "$baseUrl\n$content\n$previewReloadKey"
                                    if (webView.tag != documentKey) {
                                        webView.tag = documentKey
                                        webView.loadDataWithBaseURL(
                                            baseUrl,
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
                    val editorScrollState = rememberScrollState()
                    val layerDragScope = rememberCoroutineScope()
                    var layerPanelTopInWindow by remember { mutableFloatStateOf(0f) }
                    var layerPanelBottomInWindow by remember { mutableFloatStateOf(0f) }
                    var layerSearchQuery by remember { mutableStateOf("") }
                    var layerVisibilityFilter by remember { mutableStateOf("all") }
                    var layerLockFilter by remember { mutableStateOf("all") }
                    var layerKindFilter by remember { mutableStateOf("all") }
                    var layerRevealRequestId by remember { mutableStateOf("") }
                    Column(Modifier.fillMaxSize().padding(padding).background(Color(0xFFF4F6FC)).verticalScroll(editorScrollState).padding(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("سازنده زنده اپلیکیشن", color = Color(0xFF17233C), fontSize = 22.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                                Text("اجزا را اضافه کن و نتیجه را همان لحظه روی صفحه گوشی ببین", color = Color(0xFF8792A8), fontSize = 11.sp)
                            }
                            Surface(color = Color(0xFFE8F7F2), shape = RoundedCornerShape(20.dp)) { Text("● زنده", Modifier.padding(horizontal = 10.dp, vertical = 7.dp), color = Color(0xFF13866F), fontSize = 11.sp) }
                        }
                        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(25.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFE3E8F1))) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                Text("صحنه گوشی", color = Color(0xFF52627A), fontSize = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                                Box(
                                    Modifier.width(260.dp).height(440.dp).clip(RoundedCornerShape(28.dp))
                                        .background(Color.White)
                                ) {
                                    Box(Modifier.fillMaxWidth().height(22.dp), contentAlignment = Alignment.Center) {
                                        Box(Modifier.width(58.dp).height(5.dp).background(Color(0xFF182235), CircleShape))
                                    }
                                    if (canvasBlocks.none { it.visible }) {
                                        Box(Modifier.fillMaxSize().padding(top = 22.dp), contentAlignment = Alignment.Center) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Icon(Icons.Default.TouchApp, null, tint = Color(0xFF9AA8BD), modifier = Modifier.size(38.dp))
                                                Text(if (canvasBlocks.isEmpty()) "صفحه خالی است" else "همه لایه‌ها پنهان هستند", color = Color(0xFF64748B), fontSize = 13.sp)
                                                Text(if (canvasBlocks.isEmpty()) "از ابزارهای پایین اولین جزء را اضافه کن" else "از پنل مدیریت لایه‌ها، نمایش را فعال کن", color = Color(0xFF9AA8BD), fontSize = 10.sp)
                                            }
                                        }
                                    } else canvasBlocks.forEachIndexed { index, block ->
                                        if (block.visible) {
                                        val selected = selectedBlockIds.contains(block.id) || selectedBlock == index
                                        val top = if (block.yDp < 0) 34 + index * 64 else block.yDp
                                        val shape = when {
                                            block.kind != "دکمه" -> RoundedCornerShape(9.dp)
                                            block.buttonShape == "square" -> RoundedCornerShape(0.dp)
                                            block.buttonShape == "pill" || block.buttonShape == "circle" -> RoundedCornerShape(50)
                                            else -> RoundedCornerShape(block.buttonRadius.dp)
                                        }
                                        Box(
                                            Modifier.offset(x = block.xDp.dp, y = top.dp)
                                                .width(block.widthDp.dp).height(block.heightDp.dp)
                                                .then(if (selected) Modifier.border(2.dp, Color(0xFF3975F6), shape) else Modifier)
                                                .clip(shape).background(colorFromHex(block.backgroundColor))
                                                .then(if (!block.locked && (block.groupId.isBlank() || canvasBlocks.filter { it.groupId == block.groupId }.none { it.locked })) Modifier.pointerInput(block.id, index, selectedBlockIds, multiSelectMode) {
                                                    var dragHistoryRecorded = false
                                                    detectDragGestures(
                                                        onDragStart = { dragHistoryRecorded = false },
                                                        onDragEnd = { verticalAlignmentGuide = false; horizontalAlignmentGuide = false },
                                                        onDragCancel = { verticalAlignmentGuide = false; horizontalAlignmentGuide = false }
                                                    ) { change, dragAmount ->
                                                        change.consume()
                                                        val moved = canvasBlocks.toMutableList()
                                                        val current = moved[index]
                                                        val deltaX = (dragAmount.x / density.density).toInt()
                                                        val deltaY = (dragAmount.y / density.density).toInt()
                                                        if (multiSelectMode && block.id in selectedBlockIds && selectedBlockIds.size > 1) {
                                                            val selectedIndices = editableSelectionUnits(moved, selectedBlockIds).flatten().toSet()
                                                            selectedIndices.forEach { memberIndex ->
                                                                val member = moved[memberIndex]
                                                                moved[memberIndex] = member.copy(
                                                                    xDp = (member.xDp + deltaX).coerceIn(0, 245 - member.widthDp.coerceAtMost(220)),
                                                                    yDp = ((if (member.yDp < 0) 34 + memberIndex * 64 else member.yDp) + deltaY).coerceIn(24, 390)
                                                                )
                                                            }
                                                            verticalAlignmentGuide = false
                                                            horizontalAlignmentGuide = false
                                                        } else if (current.groupId.isNotBlank()) {
                                                            val members = moved.indices.filter { moved[it].groupId == current.groupId }
                                                            members.forEach { memberIndex ->
                                                                val member = moved[memberIndex]
                                                                moved[memberIndex] = member.copy(
                                                                    xDp = (member.xDp + deltaX).coerceIn(0, 245 - member.widthDp.coerceAtMost(220)),
                                                                    yDp = ((if (member.yDp < 0) 34 + memberIndex * 64 else member.yDp) + deltaY).coerceIn(24, 390)
                                                                )
                                                            }
                                                            verticalAlignmentGuide = false
                                                            horizontalAlignmentGuide = false
                                                        } else {
                                                            val proposedX = (current.xDp + deltaX).coerceIn(0, 245 - current.widthDp.coerceAtMost(220))
                                                            val proposedY = ((if (current.yDp < 0) top else current.yDp) + deltaY).coerceIn(24, 390)
                                                            val centerX = proposedX + current.widthDp / 2
                                                            val centerY = proposedY + current.heightDp / 2
                                                            verticalAlignmentGuide = kotlin.math.abs(centerX - 130) <= 7
                                                            horizontalAlignmentGuide = kotlin.math.abs(centerY - 220) <= 7
                                                            moved[index] = current.copy(
                                                                xDp = if (verticalAlignmentGuide) 130 - current.widthDp / 2 else proposedX,
                                                                yDp = if (horizontalAlignmentGuide) 220 - current.heightDp / 2 else proposedY
                                                            )
                                                        }
                                                        if (moved != canvasBlocks) {
                                                            if (!dragHistoryRecorded) {
                                                                recordCanvasHistory()
                                                                dragHistoryRecorded = true
                                                            }
                                                            canvasBlocks = moved
                                                            saveCanvas(context, moved)
                                                            persistWorkspace(updatedBlocks = moved)
                                                        }
                                                    }
                                                } else Modifier)
                                                .clickable {
                                                    if (multiSelectMode) {
                                                        selectedBlockIds = if (selectedBlockIds.contains(block.id)) selectedBlockIds - block.id else selectedBlockIds + block.id
                                                        selectedBlock = canvasBlocks.indexOfLast { selectedBlockIds.contains(it.id) }
                                                    } else {
                                                        selectedBlock = index
                                                        selectedBlockIds = setOf(block.id)
                                                    }
                                                    layerSearchQuery = ""
                                                    layerVisibilityFilter = "all"
                                                    layerLockFilter = "all"
                                                    layerKindFilter = "all"
                                                    if (block.groupId.isNotBlank()) collapsedGroupIds = collapsedGroupIds - block.groupId
                                                    layerRevealRequestId = block.id
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            val shown = when (block.kind) {
                                                "تصویر" -> if (ProjectAssets.isStoredAsset(block.text)) "🖼 تصویر انتخاب‌شده" else block.text
                                                "ویدیو" -> "▶ " + if (ProjectAssets.isStoredAsset(block.text)) "ویدیوی پروژه" else block.text
                                                "صوت" -> "♫ " + if (ProjectAssets.isStoredAsset(block.text)) "فایل صوتی" else block.text
                                                else -> block.text
                                            }
                                            Text(shown, color = colorFromHex(block.textColor), fontSize = block.fontSize.sp,
                                                fontWeight = if (block.kind == "دکمه") androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Normal)
                                            if (block.locked) {
                                                Icon(Icons.Default.Lock, contentDescription = "جزء قفل‌شده", tint = Color(0xFF315FEA), modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(14.dp))
                                            }
                                                    }
                                                }
                                            }
                                    val selectedResizeIndices = editableSelectionUnits(canvasBlocks, selectedBlockIds).flatten().distinct()
                                    val selectionBounds = selectedResizeIndices.takeIf { selectedBlockIds.isNotEmpty() && it.isNotEmpty() }?.let { indices ->
                                        val left = indices.minOf { canvasBlocks[it].xDp }
                                        val top = indices.minOf { idx -> if (canvasBlocks[idx].yDp < 0) 34 + idx * 64 else canvasBlocks[idx].yDp }
                                        val right = indices.maxOf { canvasBlocks[it].xDp + canvasBlocks[it].widthDp }
                                        val bottom = indices.maxOf { idx -> (if (canvasBlocks[idx].yDp < 0) 34 + idx * 64 else canvasBlocks[idx].yDp) + canvasBlocks[idx].heightDp }
                                        listOf(left, top, right - left, bottom - top)
                                    }
                                    if (selectionBounds != null) {
                                        val left = selectionBounds[0]; val top = selectionBounds[1]
                                        val boundsWidth = selectionBounds[2].coerceAtLeast(1); val boundsHeight = selectionBounds[3].coerceAtLeast(1)
                                        val canResize = selectedResizeIndices.any { !canvasBlocks[it].locked } &&
                                            selectedResizeIndices.none { idx -> canvasBlocks[idx].groupId.isNotBlank() && canvasBlocks.any { it.groupId == canvasBlocks[idx].groupId && it.locked } }
                                        Box(Modifier.offset(x = left.dp, y = top.dp).width(boundsWidth.dp).height(boundsHeight.dp)
                                            .border(2.dp, Color(0xFF315FEA), RoundedCornerShape(3.dp))) {
                                            if (canResize) {
                                                val handles = listOf(Alignment.TopStart to "top-left", Alignment.TopCenter to "top", Alignment.TopEnd to "top-right",
                                                    Alignment.CenterStart to "left", Alignment.CenterEnd to "right", Alignment.BottomStart to "bottom-left",
                                                    Alignment.BottomCenter to "bottom", Alignment.BottomEnd to "bottom-right")
                                                handles.forEach { (alignment, handle) ->
                                                    Box(Modifier.align(alignment).size(15.dp).background(Color(0xFF315FEA), RoundedCornerShape(4.dp))
                                                        .pointerInput(selectedBlockIds, multiSelectMode, handle) {
                                                            var initial = emptyList<CanvasBlock>(); var indices = emptyList<Int>()
                                                            var dx = 0f; var dy = 0f
                                                            val fl = handle.contains("left"); val fr = handle.contains("right")
                                                            val ft = handle.startsWith("top"); val fb = handle.startsWith("bottom")
                                                            val horizontal = fl || fr; val vertical = ft || fb; val corner = horizontal && vertical
                                                            detectDragGestures(onDragStart = {
                                                                recordCanvasHistory(); initial = canvasBlocks.toList()
                                                                indices = editableSelectionUnits(initial, selectedBlockIds).flatten().distinct()
                                                                dx = 0f; dy = 0f
                                                            }) { change, amount ->
                                                                change.consume(); dx += amount.x / density.density; dy += amount.y / density.density
                                                                if (indices.isEmpty()) return@detectDragGestures
                                                                val l = indices.minOf { initial[it].xDp }
                                                                val t = indices.minOf { i -> if (initial[i].yDp < 0) 34 + i * 64 else initial[i].yDp }
                                                                val r = indices.maxOf { initial[it].xDp + initial[it].widthDp }
                                                                val b = indices.maxOf { i -> (if (initial[i].yDp < 0) 34 + i * 64 else initial[i].yDp) + initial[i].heightDp }
                                                                val bw = (r-l).coerceAtLeast(1); val bh = (b-t).coerceAtLeast(1)
                                                                val minX = indices.maxOf { 80f / initial[it].widthDp.coerceAtLeast(1) }
                                                                val maxX = indices.minOf { 230f / initial[it].widthDp.coerceAtLeast(1) }
                                                                val minY = indices.maxOf { 36f / initial[it].heightDp.coerceAtLeast(1) }
                                                                val maxY = indices.minOf { 180f / initial[it].heightDp.coerceAtLeast(1) }
                                                                var sx = if (horizontal) ((bw + if (fl) -dx else dx) / bw).coerceIn(minX,maxX) else 1f
                                                                var sy = if (vertical) ((bh + if (ft) -dy else dy) / bh).coerceIn(minY,maxY) else 1f
                                                                if (corner) { val low=maxOf(minX,minY); val high=minOf(maxX,maxY); sx=(if (kotlin.math.abs(sx-1f)>=kotlin.math.abs(sy-1f)) sx else sy).coerceIn(low,high); sy=sx }
                                                                val next=initial.toMutableList()
                                                                indices.forEach { i ->
                                                                    val item=initial[i]; val itemTop=if(item.yDp<0) 34+i*64 else item.yDp
                                                                    val anchorX=if(fl) r else l; val anchorY=if(ft) b else t
                                                                    val w=(item.widthDp*sx).toInt().coerceIn(80,230); val h=(item.heightDp*sy).toInt().coerceIn(36,180)
                                                                    next[i]=item.copy(xDp=(anchorX+(item.xDp-anchorX)*sx).toInt().coerceIn(0,245-w.coerceAtMost(220)),
                                                                        yDp=(anchorY+(itemTop-anchorY)*sy).toInt().coerceIn(24,390),widthDp=w,heightDp=h)
                                                                }
                                                                canvasBlocks=next; saveCanvas(context,next); persistWorkspace(updatedBlocks=next)
                                                            }
                                                        }, contentAlignment = Alignment.Center) {
                                                        Box(Modifier.size(5.dp).background(Color.White, CircleShape))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (verticalAlignmentGuide) {
                                        Box(Modifier.offset(x = 130.dp).width(1.dp).height(440.dp).background(Color(0xFF0EA5E9)))
                                    }
                                    if (horizontalAlignmentGuide) {
                                        Box(Modifier.offset(y = 220.dp).width(260.dp).height(1.dp).background(Color(0xFF0EA5E9)))
                                    }
                                    Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp).width(82.dp).height(4.dp).background(Color(0xFFCBD1DA), CircleShape))
                                }
                                Text("${canvasBlocks.size} جزء · برای جابه‌جایی بکش؛ گوشه آبی برای تغییر اندازه", color = Color(0xFF64748B), fontSize = 10.sp)
                            }
                        }
                        val geometrySelectionIds = selectedBlockIds.ifEmpty {
                            canvasBlocks.getOrNull(selectedBlock)?.let { setOf(it.id) } ?: emptySet()
                        }
                        val geometryIndices = editableSelectionUnits(canvasBlocks, geometrySelectionIds)
                            .flatten().distinct()
                        CanvasGeometryPanel(canvasBlocks, geometryIndices) { x, y, width, height ->
                            val next = applyCanvasGeometry(canvasBlocks, geometryIndices, x, y, width, height)
                            if (next != canvasBlocks) {
                                recordCanvasHistory()
                                canvasBlocks = next
                                saveCanvas(context, next)
                                persistWorkspace(updatedBlocks = next)
                            }
                        }
                        Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                            Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(onClick = { undoCanvasEdit() }, enabled = undoHistory.isNotEmpty(), modifier = Modifier.weight(1f)) {
                                        Text("↶ بازگشت", fontSize = 11.sp)
                                    }
                                    FilledTonalButton(onClick = { redoCanvasEdit() }, enabled = redoHistory.isNotEmpty(), modifier = Modifier.weight(1f)) {
                                        Text("↷ جلو رفتن", fontSize = 11.sp)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    FilledTonalButton(onClick = {
                                        multiSelectMode = !multiSelectMode
                                        if (!multiSelectMode) { selectedBlockIds = emptySet(); selectedBlock = -1 }
                                    }, modifier = Modifier.weight(1f)) {
                                        Text(if (multiSelectMode) "پایان انتخاب" else "انتخاب چندتایی", fontSize = 11.sp)
                                    }
                                    Text(if (multiSelectMode) "${selectedBlockIds.size} انتخاب" else "چند جزء را انتخاب کن", color = Color(0xFF64748B), fontSize = 10.sp)
                                }
                                Text("افزودن به صفحه", color = Color(0xFF17233C), fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    FilledTonalButton(onClick = { recordCanvasHistory(); val next = canvasBlocks + CanvasBlock("عنوان", "عنوان جدید"); canvasBlocks = next; selectedBlock = next.lastIndex; saveCanvas(context, next); persistWorkspace(updatedBlocks = next) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 5.dp)) { Icon(Icons.Default.Title, null, modifier = Modifier.size(16.dp)); Text("عنوان", fontSize = 11.sp) }
                                    FilledTonalButton(onClick = { recordCanvasHistory(); val next = canvasBlocks + CanvasBlock("دکمه", "دکمه جدید"); canvasBlocks = next; selectedBlock = next.lastIndex; saveCanvas(context, next); persistWorkspace(updatedBlocks = next) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 5.dp)) { Icon(Icons.Default.SmartButton, null, modifier = Modifier.size(16.dp)); Text("دکمه", fontSize = 11.sp) }
                                    FilledTonalButton(onClick = { visualImagePicker.launch("image/*") }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 5.dp)) { Icon(Icons.Default.Image, null, modifier = Modifier.size(16.dp)); Text("تصویر", fontSize = 11.sp) }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    FilledTonalButton(onClick = { visualVideoPicker.launch("video/*") }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 5.dp)) { Icon(Icons.Default.VideoLibrary, null, modifier = Modifier.size(16.dp)); Text("ویدیو", fontSize = 11.sp) }
                                    FilledTonalButton(onClick = { visualAudioPicker.launch("audio/*") }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 5.dp)) { Icon(Icons.Default.MusicNote, null, modifier = Modifier.size(16.dp)); Text("صوت", fontSize = 11.sp) }
                                    OutlinedButton(onClick = { selectedTab = "ویرایشگر" }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 5.dp)) { Icon(Icons.Default.Tune, null, modifier = Modifier.size(16.dp)); Text("تنظیمات", fontSize = 11.sp) }
                                }
                            }
                        }

                        if (selectedBlockIds.size >= 2) {
                            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("${selectedBlockIds.size} جزء انتخاب شده", color = Color(0xFF17233C), fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(onClick = {
                                            val expandedIds = canvasBlocks.filter { block ->
                                                block.id in selectedBlockIds || (block.groupId.isNotBlank() && canvasBlocks.any { it.id in selectedBlockIds && it.groupId == block.groupId })
                                            }.map { it.id }.toSet()
                                            selectedBlockIds = expandedIds
                                            selectedBlock = canvasBlocks.indexOfLast { it.id in expandedIds }
                                            multiSelectMode = true
                                        }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) { Text("گسترش انتخاب گروه‌ها", fontSize = 10.sp) }
                                        OutlinedButton(onClick = {
                                            val relatedIds = canvasBlocks.filter { block ->
                                                block.id in selectedBlockIds || (block.groupId.isNotBlank() && canvasBlocks.any { it.id in selectedBlockIds && it.groupId == block.groupId })
                                            }.map { it.id }.toSet()
                                            val makeVisible = canvasBlocks.any { it.id in relatedIds && !it.visible }
                                            recordCanvasHistory()
                                            val next = canvasBlocks.map { if (it.id in relatedIds) it.copy(visible = makeVisible) else it }
                                            canvasBlocks = next
                                            saveCanvas(context, next)
                                            persistWorkspace(updatedBlocks = next)
                                        }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) { Text("نمایش/پنهان گروه‌ها", fontSize = 10.sp) }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(onClick = {
                                            val relatedIds = canvasBlocks.filter { block ->
                                                block.id in selectedBlockIds || (block.groupId.isNotBlank() && canvasBlocks.any { it.id in selectedBlockIds && it.groupId == block.groupId })
                                            }.map { it.id }.toSet()
                                            val lockMembers = relatedIds.any { id -> canvasBlocks.any { it.id == id && !it.locked } }
                                            recordCanvasHistory()
                                            val next = canvasBlocks.map { if (it.id in relatedIds) it.copy(locked = lockMembers) else it }
                                            canvasBlocks = next
                                            saveCanvas(context, next)
                                            persistWorkspace(updatedBlocks = next)
                                        }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) { Text("قفل/بازکردن گروه‌ها", fontSize = 10.sp) }
                                        Text("عملیات گروهی، همه اعضای گروه‌های انتخاب‌شده را دربرمی‌گیرد.", modifier = Modifier.weight(1f), color = Color(0xFF64748B), fontSize = 9.sp)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilledTonalButton(onClick = {
                                            val relatedIds = canvasBlocks.filter { block ->
                                                block.id in selectedBlockIds || (block.groupId.isNotBlank() && canvasBlocks.any { it.id in selectedBlockIds && it.groupId == block.groupId })
                                            }.map { it.id }.toSet()
                                            val group = java.util.UUID.randomUUID().toString()
                                            val next = canvasBlocks.map { if (it.id in relatedIds) it.copy(groupId = group, groupName = "", groupColor = "") else it }
                                            if (next != canvasBlocks) {
                                                recordCanvasHistory()
                                                canvasBlocks = next
                                                selectedBlockIds = relatedIds
                                                saveCanvas(context, next)
                                                persistWorkspace(updatedBlocks = next)
                                            }
                                            multiSelectMode = false
                                        }, enabled = canvasSelectionUnitCount(canvasBlocks, selectedBlockIds) >= 2, modifier = Modifier.weight(1f)) { Text("گروه‌بندی", fontSize = 11.sp) }
                                        OutlinedButton(onClick = {
                                            val relatedIds = canvasBlocks.filter { block ->
                                                block.id in selectedBlockIds || (block.groupId.isNotBlank() && canvasBlocks.any { it.id in selectedBlockIds && it.groupId == block.groupId })
                                            }.map { it.id }.toSet()
                                            val next = canvasBlocks.map { if (it.id in relatedIds) it.copy(groupId = "", groupName = "", groupColor = "") else it }
                                            if (next != canvasBlocks) {
                                                recordCanvasHistory()
                                                canvasBlocks = next
                                                saveCanvas(context, next)
                                                persistWorkspace(updatedBlocks = next)
                                            }
                                            multiSelectMode = false
                                        }, enabled = canvasBlocks.any { it.id in selectedBlockIds && it.groupId.isNotBlank() }, modifier = Modifier.weight(1f)) { Text("لغو گروه", fontSize = 11.sp) }
                                    }
                                     Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(onClick = {
                                            val groupId = canvasBlocks.firstOrNull { it.id in selectedBlockIds && it.groupId.isNotBlank() }?.groupId
                                            if (groupId != null) {
                                                editingGroupId = groupId
                                                groupNameDraft = canvasBlocks.firstOrNull { it.groupId == groupId && it.groupName.isNotBlank() }?.groupName.orEmpty()
                                            }
                                        }, modifier = Modifier.weight(1f)) { Text("نام گروه", fontSize = 11.sp) }
                                        OutlinedButton(onClick = {
                                            val groupId = canvasBlocks.firstOrNull { it.id in selectedBlockIds && it.groupId.isNotBlank() }?.groupId
                                            if (groupId != null) {
                                                val palette = listOf("#DCE8FF", "#DDF5E5", "#FFE8CC", "#EDE1FF")
                                                val current = canvasBlocks.firstOrNull { it.groupId == groupId }?.groupColor.orEmpty()
                                                val nextColor = palette[(palette.indexOf(current) + 1).mod(palette.size)]
                                                recordCanvasHistory()
                                                val next = canvasBlocks.map { block -> if (block.groupId == groupId) block.copy(groupColor = nextColor) else block }
                                                canvasBlocks = next
                                                saveCanvas(context, next)
                                                persistWorkspace(updatedBlocks = next)
                                            }
                                        }, modifier = Modifier.weight(1f)) { Text("رنگ گروه", fontSize = 11.sp) }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("چپ" to "left", "مرکز افقی" to "centerH", "راست" to "right").forEach { (label, mode) ->
                                            OutlinedButton(onClick = {
                                                val next = alignCanvasSelection(canvasBlocks, selectedBlockIds, mode)
                                                if (next != canvasBlocks) { recordCanvasHistory(); canvasBlocks = next; saveCanvas(context, next); persistWorkspace(updatedBlocks = next) }
                                            }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 2.dp)) { Text(label, fontSize = 10.sp) }
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("بالا" to "top", "مرکز عمودی" to "centerV", "پایین" to "bottom").forEach { (label, mode) ->
                                            OutlinedButton(onClick = {
                                                val next = alignCanvasSelection(canvasBlocks, selectedBlockIds, mode)
                                                if (next != canvasBlocks) { recordCanvasHistory(); canvasBlocks = next; saveCanvas(context, next); persistWorkspace(updatedBlocks = next) }
                                            }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 2.dp)) { Text(label, fontSize = 10.sp) }
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilledTonalButton(onClick = {
                                            val next = distributeCanvasSelection(canvasBlocks, selectedBlockIds, true)
                                            if (next != canvasBlocks) { recordCanvasHistory(); canvasBlocks = next; saveCanvas(context, next); persistWorkspace(updatedBlocks = next) }
                                        }, enabled = editableSelectionUnits(canvasBlocks, selectedBlockIds).size >= 3, modifier = Modifier.weight(1f)) { Text("توزیع افقی", fontSize = 11.sp) }
                                        FilledTonalButton(onClick = {
                                            val next = distributeCanvasSelection(canvasBlocks, selectedBlockIds, false)
                                            if (next != canvasBlocks) { recordCanvasHistory(); canvasBlocks = next; saveCanvas(context, next); persistWorkspace(updatedBlocks = next) }
                                        }, enabled = editableSelectionUnits(canvasBlocks, selectedBlockIds).size >= 3, modifier = Modifier.weight(1f)) { Text("توزیع عمودی", fontSize = 11.sp) }
                                    }
                                }
                            }
                        }
                        Card(modifier = Modifier.fillMaxWidth().onGloballyPositioned { coordinates ->
                            val panelPosition = coordinates.positionInWindow()
                            layerPanelTopInWindow = panelPosition.y
                            layerPanelBottomInWindow = panelPosition.y + coordinates.size.height
                        }, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("مدیریت لایه‌ها", modifier = Modifier.weight(1f), color = Color(0xFF17233C), fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                                    TextButton(onClick = { layersPanelExpanded = !layersPanelExpanded }) { Text(if (layersPanelExpanded) "بستن" else "نمایش") }
                                }
                                if (layersPanelExpanded) {
                                    Text("ترتیب فهرست از پایین‌ترین لایه تا بالاترین لایه است.", color = Color(0xFF64748B), fontSize = 10.sp)
                                    OutlinedTextField(
                                        value = layerSearchQuery,
                                        onValueChange = { layerSearchQuery = it.take(64) },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true,
                                        label = { Text("جست‌وجوی لایه یا گروه") },
                                        placeholder = { Text("نام، نوع یا عنوان جزء...") },
                                        trailingIcon = {
                                            if (layerSearchQuery.isNotBlank()) {
                                                TextButton(onClick = { layerSearchQuery = "" }) { Text("پاک‌کردن") }
                                            }
                                        }
                                    )
                                    val normalizedLayerQuery = layerSearchQuery.trim()
                                    val matchingGroupIds = if (normalizedLayerQuery.isBlank()) emptySet() else canvasBlocks
                                        .filter { it.groupId.isNotBlank() && it.groupName.contains(normalizedLayerQuery, ignoreCase = true) }
                                        .map { it.groupId }.toSet()
                                    val matchingGroupMemberIds = canvasBlocks
                                        .filter { it.groupId.isNotBlank() && it.groupId in matchingGroupIds }
                                        .map { it.id }.toSet()
                                    val filteredLayerIds = canvasBlocks.filter { layer ->
                                        val matchesQuery = normalizedLayerQuery.isBlank() ||
                                            layer.id in matchingGroupMemberIds ||
                                            layer.layerName.contains(normalizedLayerQuery, ignoreCase = true) ||
                                            layer.text.contains(normalizedLayerQuery, ignoreCase = true) ||
                                            layer.kind.contains(normalizedLayerQuery, ignoreCase = true)
                                        val matchesVisibility = when (layerVisibilityFilter) {
                                            "visible" -> layer.visible
                                            "hidden" -> !layer.visible
                                            else -> true
                                        }
                                        val matchesLock = when (layerLockFilter) {
                                            "locked" -> layer.locked
                                            "unlocked" -> !layer.locked
                                            else -> true
                                        }
                                        val matchesKind = when (layerKindFilter) {
                                            "title" -> layer.kind == "عنوان"
                                            "button" -> layer.kind == "دکمه"
                                            "media" -> layer.kind in setOf("تصویر", "ویدیو", "صوت", "پی‌دی‌اف")
                                            "other" -> layer.kind !in setOf("عنوان", "دکمه", "تصویر", "ویدیو", "صوت", "پی‌دی‌اف")
                                            else -> true
                                        }
                                        matchesQuery && matchesVisibility && matchesLock && matchesKind
                                    }.map { it.id }.toSet()
                                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("نمایش:", color = Color(0xFF64748B), fontSize = 10.sp)
                                        FilterChip(selected = layerVisibilityFilter == "all", onClick = { layerVisibilityFilter = "all" }, label = { Text("همه", fontSize = 10.sp) })
                                        FilterChip(selected = layerVisibilityFilter == "visible", onClick = { layerVisibilityFilter = "visible" }, label = { Text("نمایان", fontSize = 10.sp) })
                                        FilterChip(selected = layerVisibilityFilter == "hidden", onClick = { layerVisibilityFilter = "hidden" }, label = { Text("مخفی", fontSize = 10.sp) })
                                    }
                                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("قفل:", color = Color(0xFF64748B), fontSize = 10.sp)
                                        FilterChip(selected = layerLockFilter == "all", onClick = { layerLockFilter = "all" }, label = { Text("همه", fontSize = 10.sp) })
                                        FilterChip(selected = layerLockFilter == "locked", onClick = { layerLockFilter = "locked" }, label = { Text("قفل‌شده", fontSize = 10.sp) })
                                        FilterChip(selected = layerLockFilter == "unlocked", onClick = { layerLockFilter = "unlocked" }, label = { Text("باز", fontSize = 10.sp) })
                                    }
                                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("نوع:", color = Color(0xFF64748B), fontSize = 10.sp)
                                        FilterChip(selected = layerKindFilter == "all", onClick = { layerKindFilter = "all" }, label = { Text("همه", fontSize = 10.sp) })
                                        FilterChip(selected = layerKindFilter == "title", onClick = { layerKindFilter = "title" }, label = { Text("عنوان", fontSize = 10.sp) })
                                        FilterChip(selected = layerKindFilter == "button", onClick = { layerKindFilter = "button" }, label = { Text("دکمه", fontSize = 10.sp) })
                                        FilterChip(selected = layerKindFilter == "media", onClick = { layerKindFilter = "media" }, label = { Text("رسانه", fontSize = 10.sp) })
                                        FilterChip(selected = layerKindFilter == "other", onClick = { layerKindFilter = "other" }, label = { Text("سایر", fontSize = 10.sp) })
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            "${filteredLayerIds.size} نتیجه · ${selectedBlockIds.size} انتخاب",
                                            modifier = Modifier.weight(1f), color = Color(0xFF8792A8), fontSize = 10.sp
                                        )
                                        TextButton(onClick = {
                                            val expandedSelection = expandCanvasSelectionToGroups(canvasBlocks, filteredLayerIds)
                                            selectedBlockIds = expandedSelection
                                            selectedBlock = canvasBlocks.indexOfFirst { it.id in expandedSelection }
                                            multiSelectMode = true
                                        }, enabled = filteredLayerIds.isNotEmpty(), contentPadding = PaddingValues(horizontal = 5.dp)) {
                                            Text("انتخاب نتایج", fontSize = 10.sp)
                                        }
                                        TextButton(onClick = {
                                            val invertTargets = expandCanvasSelectionToGroups(canvasBlocks, filteredLayerIds)
                                            val nextSelection = selectedBlockIds.toMutableSet().also { ids ->
                                                invertTargets.forEach { id -> if (!ids.add(id)) ids.remove(id) }
                                            }
                                            selectedBlockIds = expandCanvasSelectionToGroups(canvasBlocks, nextSelection)
                                            selectedBlock = canvasBlocks.indexOfFirst { it.id in selectedBlockIds }
                                            multiSelectMode = true
                                        }, enabled = filteredLayerIds.isNotEmpty(), contentPadding = PaddingValues(horizontal = 5.dp)) {
                                            Text("معکوس", fontSize = 10.sp)
                                        }
                                        TextButton(onClick = {
                                            selectedBlockIds = emptySet()
                                            selectedBlock = -1
                                        }, enabled = selectedBlockIds.isNotEmpty(), contentPadding = PaddingValues(horizontal = 5.dp)) {
                                            Text("پاک‌کردن", fontSize = 10.sp)
                                        }
                                    }
                                    canvasBlocks.forEachIndexed { index, layer ->
                                        if (layer.groupId.isNotBlank() && canvasBlocks.take(index).none { it.groupId == layer.groupId } && canvasBlocks.any { it.groupId == layer.groupId && it.id in filteredLayerIds }) {
                                            val groupMembers = canvasBlocks.filter { it.groupId == layer.groupId }
                                            val collapsed = layer.groupId in collapsedGroupIds
                                            val groupTint = when (layer.groupColor) {
                                                "#DCE8FF" -> Color(0xFFDCE8FF)
                                                "#DDF5E5" -> Color(0xFFDDF5E5)
                                                "#FFE8CC" -> Color(0xFFFFE8CC)
                                                "#EDE1FF" -> Color(0xFFEDE1FF)
                                                else -> Color(0xFFEAF0FF)
                                            }
                                            Card(modifier = Modifier.fillMaxWidth().then(if (dropTargetLayerId == layer.id) Modifier.border(2.dp, Color(0xFF2563EB), RoundedCornerShape(12.dp)).then(Modifier.drawBehind {
                                                    if (dropTargetLayerId == layer.id && pendingLayerDropDirection != 0) {
                                                        val indicatorY = if (pendingLayerDropDirection > 0) size.height else 0f
                                                        drawLine(Color(0xFF2563EB), androidx.compose.ui.geometry.Offset(0f, indicatorY), androidx.compose.ui.geometry.Offset(size.width, indicatorY), strokeWidth = 5.dp.toPx())
                                                    }
                                                }) else Modifier), colors = CardDefaults.cardColors(containerColor = groupTint), shape = RoundedCornerShape(12.dp)) {
                                                Row(modifier = Modifier.fillMaxWidth().clickable {
                                                    collapsedGroupIds = if (collapsed) collapsedGroupIds - layer.groupId else collapsedGroupIds + layer.groupId
                                                }.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Text(if (collapsed) "▸" else "▾", color = Color(0xFF315FEA), fontSize = 16.sp)
                                                    var groupDragDistance = 0f
                                                    var groupHandleTopInWindow by remember(layer.id) { mutableFloatStateOf(0f) }
                                                    Text("⠿", color = Color(0xFF315FEA), fontSize = 20.sp, modifier = Modifier.onGloballyPositioned { groupHandleTopInWindow = it.positionInWindow().y }.pointerInput(layer.id) {
                                                        detectDragGesturesAfterLongPress(
                                                            onDragStart = { groupDragDistance = 0f; dropTargetLayerId = null; pendingLayerDropTargetId = null; pendingLayerDropDirection = 0 },
                                                            onDragEnd = {
                                                                val targetId = pendingLayerDropTargetId
                                                                if (targetId != null) {
                                                                    val next = moveCanvasLayerUnitToTarget(canvasBlocks, layer.id, targetId, pendingLayerDropDirection)
                                                                    if (next != canvasBlocks) {
                                                                        recordCanvasHistory()
                                                                        canvasBlocks = next
                                                                        selectedBlock = next.indexOfFirst { it.id == layer.id }
                                                                        saveCanvas(context, next); persistWorkspace(updatedBlocks = next)
                                                                    }
                                                                }
                                                                dropTargetLayerId = null; pendingLayerDropTargetId = null; pendingLayerDropDirection = 0
                                                            },
                                                            onDragCancel = { dropTargetLayerId = null; pendingLayerDropTargetId = null; pendingLayerDropDirection = 0 }
                                                        ) { change, dragAmount ->
                                                            change.consume()
                                                            val pointerYInWindow = groupHandleTopInWindow + change.position.y
                                                            val edgeZone = 64.dp.toPx()
                                                            val topDistance = pointerYInWindow - layerPanelTopInWindow
                                                            val bottomDistance = layerPanelBottomInWindow - pointerYInWindow
                                                            val edgeScroll = when {
                                                                topDistance in 0f..edgeZone -> -((edgeZone - topDistance) / edgeZone * 26.dp.toPx()).coerceAtLeast(5.dp.toPx())
                                                                bottomDistance in 0f..edgeZone -> ((edgeZone - bottomDistance) / edgeZone * 26.dp.toPx()).coerceAtLeast(5.dp.toPx())
                                                                else -> 0f
                                                            }
                                                            if (edgeScroll != 0f) layerDragScope.launch { editorScrollState.scrollBy(edgeScroll) }
                                                            groupDragDistance += dragAmount.y
                                                            val threshold = 42.dp.toPx()
                                                            if (kotlin.math.abs(groupDragDistance) >= threshold) {
                                                                val direction = if (groupDragDistance > 0f) 1 else -1
                                                                val fromId = pendingLayerDropTargetId ?: layer.id
                                                                val nextTarget = canvasLayerUnitNeighborId(canvasBlocks, fromId, direction)
                                                                if (nextTarget != null) {
                                                                    dropTargetLayerId = nextTarget
                                                                    pendingLayerDropTargetId = nextTarget
                                                                    pendingLayerDropDirection = direction
                                                                }
                                                                groupDragDistance = 0f
                                                            }
                                                        }
                                                    })
                                                    Column(Modifier.weight(1f)) {
                                                        Text(layer.groupName.ifBlank { "گروه لایه‌ها" }, color = Color(0xFF17233C), fontSize = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                                                        Text(groupMembers.size.toString() + " لایه · جمع‌کردن فقط فهرست را تغییر می‌دهد", color = Color(0xFF64748B), fontSize = 9.sp)
                                                    }
                                                    TextButton(onClick = {
                                                        selectedBlockIds = groupMembers.map { it.id }.toSet()
                                                        selectedBlock = canvasBlocks.indexOfFirst { it.groupId == layer.groupId }
                                                        multiSelectMode = true
                                                    }, contentPadding = PaddingValues(horizontal = 5.dp)) { Text("انتخاب گروه", fontSize = 10.sp) }
                                                    TextButton(onClick = {
                                                        selectedBlockIds = groupMembers.map { it.id }.toSet()
                                                        selectedBlock = canvasBlocks.indexOfFirst { it.groupId == layer.groupId }
                                                        multiSelectMode = true
                                                        layerDragScope.launch { editorScrollState.animateScrollTo(0) }
                                                    }, contentPadding = PaddingValues(horizontal = 5.dp)) { Text("پیش‌نمایش", fontSize = 10.sp) }
                                                }
                                            }
                                        }
                                        if (layer.id in filteredLayerIds && (layer.groupId.isBlank() || layer.groupId !in collapsedGroupIds)) {
                                            val active = selectedBlockIds.contains(layer.id) || selectedBlock == index
                                            val layerBringIntoViewRequester = remember(layer.id) { BringIntoViewRequester() }
                                            LaunchedEffect(layerRevealRequestId) {
                                                if (layerRevealRequestId == layer.id) {
                                                    layerBringIntoViewRequester.bringIntoView()
                                                    layerRevealRequestId = ""
                                                }
                                            }
                                            Card(modifier = Modifier.fillMaxWidth().bringIntoViewRequester(layerBringIntoViewRequester).then(if (dropTargetLayerId == layer.id) Modifier.border(2.dp, Color(0xFF2563EB), RoundedCornerShape(12.dp)).then(Modifier.drawBehind {
                                                    if (dropTargetLayerId == layer.id && pendingLayerDropDirection != 0) {
                                                        val indicatorY = if (pendingLayerDropDirection > 0) size.height else 0f
                                                        drawLine(Color(0xFF2563EB), androidx.compose.ui.geometry.Offset(0f, indicatorY), androidx.compose.ui.geometry.Offset(size.width, indicatorY), strokeWidth = 5.dp.toPx())
                                                    }
                                                }) else Modifier).clickable {
                                                if (multiSelectMode) {
                                                    val nextSelection = selectedBlockIds.toMutableSet().also { ids -> if (layer.id in ids) ids.remove(layer.id) else ids.add(layer.id) }
                                                    selectedBlockIds = nextSelection
                                                    selectedBlock = nextSelection.firstOrNull()?.let { id -> canvasBlocks.indexOfFirst { it.id == id } } ?: -1
                                                } else {
                                                    selectedBlock = index; selectedBlockIds = setOf(layer.id)
                                                }
                                            }, colors = CardDefaults.cardColors(containerColor = when {
                                                active -> Color(0xFFEAF0FF)
                                                layer.groupColor == "#DCE8FF" -> Color(0xFFDCE8FF)
                                                layer.groupColor == "#DDF5E5" -> Color(0xFFDDF5E5)
                                                layer.groupColor == "#FFE8CC" -> Color(0xFFFFE8CC)
                                                layer.groupColor == "#EDE1FF" -> Color(0xFFEDE1FF)
                                                else -> Color(0xFFF7F8FC)
                                            }), shape = RoundedCornerShape(12.dp)) {
                                            Column(Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Text("${index + 1}", color = Color(0xFF64748B), fontSize = 10.sp)
                                                    var layerDragDistance = 0f
                                                    var layerHandleTopInWindow by remember(layer.id) { mutableFloatStateOf(0f) }
                                                    Text("⠿", color = Color(0xFF64748B), fontSize = 20.sp, modifier = Modifier.onGloballyPositioned { layerHandleTopInWindow = it.positionInWindow().y }.pointerInput(layer.id) {
                                                        detectDragGesturesAfterLongPress(
                                                            onDragStart = { layerDragDistance = 0f; dropTargetLayerId = null; pendingLayerDropTargetId = null; pendingLayerDropDirection = 0 },
                                                            onDragEnd = {
                                                                val targetId = pendingLayerDropTargetId
                                                                if (targetId != null) {
                                                                    val next = moveCanvasLayerUnitToTarget(canvasBlocks, layer.id, targetId, pendingLayerDropDirection)
                                                                    if (next != canvasBlocks) {
                                                                        recordCanvasHistory()
                                                                        canvasBlocks = next
                                                                        selectedBlock = next.indexOfFirst { it.id == layer.id }
                                                                        saveCanvas(context, next); persistWorkspace(updatedBlocks = next)
                                                                    }
                                                                }
                                                                dropTargetLayerId = null; pendingLayerDropTargetId = null; pendingLayerDropDirection = 0
                                                            },
                                                            onDragCancel = { dropTargetLayerId = null; pendingLayerDropTargetId = null; pendingLayerDropDirection = 0 }
                                                        ) { change, dragAmount ->
                                                            change.consume()
                                                            val pointerYInWindow = layerHandleTopInWindow + change.position.y
                                                            val edgeZone = 64.dp.toPx()
                                                            val topDistance = pointerYInWindow - layerPanelTopInWindow
                                                            val bottomDistance = layerPanelBottomInWindow - pointerYInWindow
                                                            val edgeScroll = when {
                                                                topDistance in 0f..edgeZone -> -((edgeZone - topDistance) / edgeZone * 26.dp.toPx()).coerceAtLeast(5.dp.toPx())
                                                                bottomDistance in 0f..edgeZone -> ((edgeZone - bottomDistance) / edgeZone * 26.dp.toPx()).coerceAtLeast(5.dp.toPx())
                                                                else -> 0f
                                                            }
                                                            if (edgeScroll != 0f) layerDragScope.launch { editorScrollState.scrollBy(edgeScroll) }
                                                            layerDragDistance += dragAmount.y
                                                            val threshold = 42.dp.toPx()
                                                            if (kotlin.math.abs(layerDragDistance) >= threshold) {
                                                                val direction = if (layerDragDistance > 0f) 1 else -1
                                                                val fromId = pendingLayerDropTargetId ?: layer.id
                                                                val nextTarget = canvasLayerUnitNeighborId(canvasBlocks, fromId, direction)
                                                                if (nextTarget != null) {
                                                                    dropTargetLayerId = nextTarget
                                                                    pendingLayerDropTargetId = nextTarget
                                                                    pendingLayerDropDirection = direction
                                                                }
                                                                layerDragDistance = 0f
                                                            }
                                                        }
                                                    })
                                                    Column(Modifier.weight(1f)) {
                                                        Text(layer.layerName.ifBlank { layer.text.ifBlank { layer.kind } }, color = Color(0xFF17233C), fontSize = 12.sp, maxLines = 1)
                                                        Text("${layer.kind}  ${if (layer.groupId.isBlank()) "" else "· " + layer.groupName.ifBlank { "عضو گروه" }}", color = Color(0xFF8792A8), fontSize = 9.sp)
                                                    }
                                                    if (layer.groupId.isNotBlank()) {
                                                        val groupMembers = canvasBlocks.filter { it.groupId == layer.groupId }
                                                        TextButton(onClick = {
                                                            val memberIds = groupMembers.map { it.id }.toSet()
                                                            selectedBlockIds = memberIds
                                                            selectedBlock = canvasBlocks.indexOfFirst { it.id in memberIds }
                                                            multiSelectMode = true
                                                        }, contentPadding = PaddingValues(horizontal = 5.dp)) { Text("هم‌گروه", fontSize = 10.sp) }
                                                        TextButton(onClick = {
                                                            val memberIds = groupMembers.map { it.id }.toSet()
                                                            val showMembers = groupMembers.any { !it.visible }
                                                            val next = canvasBlocks.map { block -> if (block.id in memberIds) block.copy(visible = showMembers) else block }
                                                            recordCanvasHistory(); canvasBlocks = next; saveCanvas(context, next); persistWorkspace(updatedBlocks = next)
                                                        }, contentPadding = PaddingValues(horizontal = 5.dp)) {
                                                            Text(if (groupMembers.all { it.visible }) "پنهان‌سازی گروه" else "نمایش گروه", fontSize = 10.sp)
                                                        }
                                                        TextButton(onClick = {
                                                            val memberIds = groupMembers.map { it.id }.toSet()
                                                            val next = canvasBlocks.map { block -> if (block.id in memberIds) block.copy(groupId = "", groupName = "", groupColor = "") else block }
                                                            recordCanvasHistory(); canvasBlocks = next; saveCanvas(context, next); persistWorkspace(updatedBlocks = next)
                                                            selectedBlockIds = memberIds; selectedBlock = next.indexOfFirst { it.id in memberIds }; multiSelectMode = true
                                                        }, contentPadding = PaddingValues(horizontal = 5.dp)) { Text("لغو گروه", fontSize = 10.sp) }
                                                    }
                                                    TextButton(onClick = {
                                                        selectedBlock = index
                                                        selectedBlockIds = setOf(layer.id)
                                                        multiSelectMode = false
                                                        layerDragScope.launch { editorScrollState.animateScrollTo(0) }
                                                    }, contentPadding = PaddingValues(horizontal = 5.dp)) { Text("صحنه", fontSize = 10.sp) }
                                                    TextButton(onClick = { editingLayerId = layer.id; layerNameDraft = layer.layerName }, contentPadding = PaddingValues(horizontal = 5.dp)) { Text("نام", fontSize = 10.sp) }
                                                    TextButton(onClick = {
                                                        val next = canvasBlocks.toMutableList(); next[index] = layer.copy(visible = !layer.visible)
                                                        recordCanvasHistory(); canvasBlocks = next; saveCanvas(context, next); persistWorkspace(updatedBlocks = next)
                                                    }, contentPadding = PaddingValues(horizontal = 5.dp)) { Text(if (layer.visible) "پنهان" else "نمایش", fontSize = 10.sp) }
                                                    TextButton(onClick = {
                                                        val memberIds = if (layer.groupId.isBlank()) setOf(layer.id) else canvasBlocks.filter { it.groupId == layer.groupId }.map { it.id }.toSet()
                                                        val lockMembers = memberIds.any { memberId -> canvasBlocks.any { it.id == memberId && !it.locked } }
                                                        val next = canvasBlocks.map { block -> if (block.id in memberIds) block.copy(locked = lockMembers) else block }
                                                        recordCanvasHistory(); canvasBlocks = next; saveCanvas(context, next); persistWorkspace(updatedBlocks = next)
                                                    }, contentPadding = PaddingValues(horizontal = 5.dp)) {
                                                        val groupLocked = if (layer.groupId.isBlank()) layer.locked else canvasBlocks.filter { it.groupId == layer.groupId }.all { it.locked }
                                                        Text(if (groupLocked) "🔒" else "🔓", fontSize = 11.sp)
                                                    }
                                                    TextButton(onClick = {
                                                        val next = moveCanvasLayerUnit(canvasBlocks, layer.id, -1)
                                                        if (next != canvasBlocks) {
                                                            recordCanvasHistory(); canvasBlocks = next
                                                            selectedBlock = next.indexOfFirst { it.id == layer.id }
                                                            saveCanvas(context, next); persistWorkspace(updatedBlocks = next)
                                                        }
                                                    }, enabled = canvasBlocks.take(index).none { previous -> if (layer.groupId.isBlank()) previous.id == layer.id else previous.groupId == layer.groupId }, contentPadding = PaddingValues(horizontal = 3.dp)) { Text("↑", fontSize = 14.sp) }
                                                    TextButton(onClick = {
                                                        val next = moveCanvasLayerUnit(canvasBlocks, layer.id, 1)
                                                        if (next != canvasBlocks) {
                                                            recordCanvasHistory(); canvasBlocks = next
                                                            selectedBlock = next.indexOfFirst { it.id == layer.id }
                                                            saveCanvas(context, next); persistWorkspace(updatedBlocks = next)
                                                        }
                                                    }, enabled = canvasBlocks.drop(index + 1).none { following -> if (layer.groupId.isBlank()) following.id == layer.id else following.groupId == layer.groupId }, contentPadding = PaddingValues(horizontal = 3.dp)) { Text("↓", fontSize = 14.sp) }
                                                }
                                                if (editingLayerId == layer.id) {
                                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        OutlinedTextField(value = layerNameDraft, onValueChange = { layerNameDraft = it }, modifier = Modifier.weight(1f), singleLine = true, label = { Text("نام لایه") })
                                                        TextButton(onClick = {
                                                            val next = canvasBlocks.toMutableList(); next[index] = layer.copy(layerName = layerNameDraft.trim().take(48))
                                                            recordCanvasHistory(); canvasBlocks = next; saveCanvas(context, next); persistWorkspace(updatedBlocks = next); editingLayerId = null
                                                        }) { Text("ذخیره") }
                                                    }
                                                }
                                            }
                                        }
                                        }
                                    }
                                }
                            }
                        }
                        if (selectedBlock in canvasBlocks.indices) {
                            val selected = canvasBlocks[selectedBlock]
                            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("ابزارهای جزء انتخاب‌شده", color = Color(0xFF17233C), fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                        FilledTonalButton(onClick = {
                                            val copy = selected.copy(id = java.util.UUID.randomUUID().toString(), xDp = (selected.xDp + 14).coerceAtMost(245 - selected.widthDp.coerceAtMost(220)), yDp = ((if (selected.yDp < 0) 34 + selectedBlock * 64 else selected.yDp) + 14).coerceAtMost(390))
                                            recordCanvasHistory()
                                            val next = canvasBlocks.toMutableList().also { it.add(selectedBlock + 1, copy) }
                                            canvasBlocks = next
                                            selectedBlock += 1
                                            saveCanvas(context, next)
                                            persistWorkspace(updatedBlocks = next)
                                        }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 5.dp)) {
                                            Text("تکثیر", fontSize = 10.sp)
                                        }
                                        FilledTonalButton(onClick = {
                                            recordCanvasHistory()
                                            val next = canvasBlocks.toMutableList()
                                            val item = next.removeAt(selectedBlock)
                                            next.add(item)
                                            canvasBlocks = next
                                            selectedBlock = next.lastIndex
                                            saveCanvas(context, next)
                                            persistWorkspace(updatedBlocks = next)
                                        }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 5.dp)) {
                                            Text("جلو", fontSize = 10.sp)
                                        }
                                        FilledTonalButton(onClick = {
                                            recordCanvasHistory()
                                            val next = canvasBlocks.toMutableList()
                                            val item = next.removeAt(selectedBlock)
                                            next.add(0, item)
                                            canvasBlocks = next
                                            selectedBlock = 0
                                            saveCanvas(context, next)
                                            persistWorkspace(updatedBlocks = next)
                                        }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 5.dp)) {
                                            Text("عقب", fontSize = 10.sp)
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                        FilledTonalButton(onClick = {
                                            recordCanvasHistory()
                                            val next = canvasBlocks.toMutableList()
                                            next[selectedBlock] = selected.copy(locked = !selected.locked)
                                            canvasBlocks = next
                                            saveCanvas(context, next)
                                            persistWorkspace(updatedBlocks = next)
                                        }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 5.dp)) {
                                            Icon(if (selected.locked) Icons.Default.LockOpen else Icons.Default.Lock, null, modifier = Modifier.size(14.dp))
                                            Text(if (selected.locked) "بازکردن قفل" else "قفل جزء", fontSize = 10.sp)
                                        }
                                        OutlinedButton(enabled = !selected.locked, onClick = {
                                            recordCanvasHistory()
                                            val next = canvasBlocks.toMutableList()
                                            next[selectedBlock] = selected.copy(xDp = ((260 - selected.widthDp.coerceAtMost(230)) / 2).coerceAtLeast(0))
                                            canvasBlocks = next
                                            saveCanvas(context, next)
                                            persistWorkspace(updatedBlocks = next)
                                        }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 5.dp)) {
                                            Text("وسط افقی", fontSize = 10.sp)
                                        }
                                        OutlinedButton(enabled = !selected.locked, onClick = {
                                            recordCanvasHistory()
                                            val next = canvasBlocks.toMutableList()
                                            next[selectedBlock] = selected.copy(yDp = ((440 - selected.heightDp.coerceAtMost(180)) / 2).coerceAtLeast(24))
                                            canvasBlocks = next
                                            saveCanvas(context, next)
                                            persistWorkspace(updatedBlocks = next)
                                        }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 5.dp)) {
                                            Text("وسط عمودی", fontSize = 10.sp)
                                        }
                                        OutlinedButton(onClick = { selectedBlock = -1 }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 5.dp)) {
                                            Icon(Icons.Default.Close, null, modifier = Modifier.size(15.dp))
                                            Text("لغو", fontSize = 10.sp)
                                        }
                                    }
                                }
                            }
                        }
                        Button(onClick = { showPreview = true }, modifier = Modifier.fillMaxWidth().height(49.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF315FEA))) {
                            Icon(Icons.Default.Visibility, null); Spacer(Modifier.width(8.dp)); Text("اجرای پیش‌نمایش واقعی اپ")
                        }
                        Text("ویرایش مستقیم کد HTML از این صفحه حذف شده است؛ صفحه از طریق صحنه بصری ساخته می‌شود و خروجی HTML و APK همچنان تولید خواهد شد.", color = Color(0xFF8792A8), fontSize = 10.sp)
                    }
                }
            }

            "خانه" -> Column(
                Modifier.fillMaxSize().padding(padding).background(Color(0xFFF5F7FC))
                    .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("سلام، خوش آمدی 👋", color = Color(0xFF8792A8), fontSize = 12.sp)
                        Text("فضای ساخت تو", color = Color(0xFF17233C), fontSize = 24.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    }
                    Surface(color = Color.White, shape = CircleShape, shadowElevation = 2.dp) {
                        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = "اندروید من", tint = Color(0xFF315FEA), modifier = Modifier.size(23.dp))
                        }
                    }
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(26.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF233FBA)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                ) {
                    Box(
                        Modifier.fillMaxWidth().background(
                            Brush.linearGradient(listOf(Color(0xFF233FBA), Color(0xFF456EF0), Color(0xFF12A69C)))
                        ).padding(20.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Surface(color = Color.White.copy(alpha = 0.16f), shape = RoundedCornerShape(30.dp)) {
                                Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                    Text("ایده‌ات را بساز", color = Color.White, fontSize = 11.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                                }
                            }
                            Text("از یک ایده تا یک اپلیکیشن", color = Color.White, fontSize = 20.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            Text("پروژه بساز، فایل‌هایت را اضافه کن و نتیجه را همان‌جا پیش‌نمایش بگیر.", color = Color(0xFFE7EEFF), fontSize = 12.sp, lineHeight = 19.sp)
                            Surface(onClick = { showProjectDialog = true }, color = Color.White, shape = RoundedCornerShape(14.dp)) {
                                Row(Modifier.padding(horizontal = 15.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    Icon(Icons.Default.Add, null, tint = Color(0xFF315FEA), modifier = Modifier.size(18.dp))
                                    Text("پروژه جدید", color = Color(0xFF315FEA), fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HomeStatCard("پروژه‌های من", projects.size.toString(), Icons.Default.Folder, Modifier.weight(1f))
                    HomeStatCard("فایل‌های رسانه", files.size.toString(), Icons.Default.PermMedia, Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("دسترسی سریع", color = Color(0xFF17233C), fontSize = 17.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text("ابزارهای اصلی", color = Color(0xFF9AA4B6), fontSize = 11.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HomeAction("پروژه‌ها", "مدیریت و ادامه کار", Icons.Default.Apps, Modifier.weight(1f)) { selectedTab = "پروژه‌ها" }
                    HomeAction("فایل‌ها", "رسانه و منابع", Icons.Default.FolderOpen, Modifier.weight(1f)) { selectedTab = "فایل‌ها" }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HomeAction("ویرایشگر", "طراحی بصری صفحه", Icons.Default.Widgets, Modifier.weight(1f)) { selectedTab = "ویرایشگر" }
                    HomeAction("ساخت و کد", "HTML و پیش‌نمایش", Icons.Default.Code, Modifier.weight(1f)) { selectedTab = "ساخت" }
                }
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { selectedTab = "تنظیمات" },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                        Box(Modifier.size(40.dp).background(Color(0xFFEAF7F5), RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Tune, null, tint = Color(0xFF159887))
                        }
                        Column(Modifier.weight(1f)) {
                            Text("تنظیمات و شخصی‌سازی", color = Color(0xFF17233C), fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                            Text("مدیریت فضای کاری و ترجیحات برنامه", color = Color(0xFF8792A8), fontSize = 11.sp)
                        }
                        Icon(Icons.Default.ChevronLeft, null, tint = Color(0xFFAAB3C4))
                    }
                }
            }

            "تنظیمات" -> Column(
                Modifier.fillMaxSize().padding(padding).background(Color(0xFFF5F7FC))
                    .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("مرکز تنظیمات", color = Color(0xFF17233C), fontSize = 24.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    Text("مدیریت فضای کاری و ابزارهای برنامه", color = Color(0xFF8792A8), fontSize = 12.sp)
                }
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(50.dp).background(Brush.linearGradient(listOf(Color(0xFF315FEA), Color(0xFF13A89E))), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(26.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("اندروید من", color = Color(0xFF17233C), fontSize = 17.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            Text("نسخه محلی · بدون نیاز به حساب کاربری", color = Color(0xFF8792A8), fontSize = 11.sp)
                        }
                        Surface(color = Color(0xFFE8F7F2), shape = RoundedCornerShape(20.dp)) {
                            Text("آفلاین", color = Color(0xFF13866F), fontSize = 11.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                }
                Text("فضای کاری", color = Color(0xFF17233C), fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
                    Column {
                        ListItem(headlineContent = { Text("پروژه فعال") }, supportingContent = { Text(activeProject?.name ?: "پروژه‌ای انتخاب نشده است") }, leadingContent = { Icon(Icons.Default.Folder, null, tint = Color(0xFF315FEA)) }, trailingContent = { Icon(Icons.Default.ChevronLeft, null, tint = Color(0xFF8792A8)) }, modifier = Modifier.clickable { selectedTab = "پروژه‌ها" })
                        HorizontalDivider(color = Color(0xFFF0F2F7))
                        ListItem(headlineContent = { Text("پروژه‌های ذخیره‌شده") }, supportingContent = { Text("${projects.size} پروژه روی همین دستگاه") }, leadingContent = { Icon(Icons.Default.Apps, null, tint = Color(0xFF315FEA)) }, trailingContent = { Text(projects.size.toString(), color = Color(0xFF64748B), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold) })
                        HorizontalDivider(color = Color(0xFFF0F2F7))
                        ListItem(headlineContent = { Text("منابع و فایل‌ها") }, supportingContent = { Text("${files.size} فایل ثبت‌شده در فهرست منابع") }, leadingContent = { Icon(Icons.Default.PermMedia, null, tint = Color(0xFF13A89E)) }, trailingContent = { Icon(Icons.Default.ChevronLeft, null, tint = Color(0xFF8792A8)) }, modifier = Modifier.clickable { selectedTab = "فایل‌ها" })
                    }
                }
                Text("ابزارهای توسعه", color = Color(0xFF17233C), fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Column {
                        ListItem(headlineContent = { Text("ویرایشگر بصری") }, supportingContent = { Text("طراحی صفحه با بلوک‌های آماده") }, leadingContent = { Icon(Icons.Default.Widgets, null, tint = Color(0xFF315FEA)) }, modifier = Modifier.clickable { selectedTab = "ویرایشگر" })
                        HorizontalDivider(color = Color(0xFFF0F2F7))
                        ListItem(headlineContent = { Text("ویرایش HTML") }, supportingContent = { Text("مشاهده و ویرایش کد صفحه") }, leadingContent = { Icon(Icons.Default.Code, null, tint = Color(0xFF315FEA)) }, modifier = Modifier.clickable { selectedTab = "ساخت"; showPreview = false })
                        HorizontalDivider(color = Color(0xFFF0F2F7))
                        ListItem(headlineContent = { Text("خروجی پروژه اندروید") }, supportingContent = { Text("ساخت بسته ZIP برای Android Studio") }, leadingContent = { Icon(Icons.Default.Archive, null, tint = Color(0xFF13A89E)) }, modifier = Modifier.clickable {
                            exportAppLabel = (activeProject?.name ?: "برنامه من").take(40)
                            exportSettingsStore.saveAppLabel(exportAppLabel)
                            showExportDialog = true
                        })
                    }
                }
                Text("اطلاعات نسخه", color = Color(0xFF17233C), fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                Text("اندروید من · نسخه 0.1.0", color = Color(0xFF8792A8), fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, bottom = 10.dp))
            }

            else -> Column(
                Modifier.fillMaxSize().padding(padding).background(PageGray).padding(20.dp)
            ) {
                Text(selectedTab, fontSize = 24.sp)
                Text("این بخش در نسخه‌های بعدی تکمیل می‌شود.")
            }
        }
    }

    if (editingGroupId != null) {
        AlertDialog(
            onDismissRequest = { editingGroupId = null },
            title = { Text("نام گروه") },
            text = {
                OutlinedTextField(
                    value = groupNameDraft,
                    onValueChange = { groupNameDraft = it.take(40) },
                    label = { Text("نام اختصاصی گروه") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val groupId = editingGroupId
                    if (groupId != null) {
                        recordCanvasHistory()
                        val next = canvasBlocks.map { block ->
                            if (block.groupId == groupId) block.copy(groupName = groupNameDraft.trim()) else block
                        }
                        canvasBlocks = next
                        saveCanvas(context, next)
                        persistWorkspace(updatedBlocks = next)
                    }
                    editingGroupId = null
                }) { Text("ذخیره") }
            },
            dismissButton = {
                TextButton(onClick = { editingGroupId = null }) { Text("انصراف") }
            }
        )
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
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = exportAppLabel,
                        onValueChange = {
                            exportAppLabel = it.take(40)
                            exportSettingsStore.saveAppLabel(exportAppLabel)
                        },
                        label = { Text("نام نمایشی برنامه") },
                        supportingText = { Text("${exportAppLabel.length}/۴۰ نویسه") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = exportPackageId,
                        onValueChange = {
                            exportPackageId = it
                            exportSettingsStore.savePackageId(exportPackageId)
                        },
                        label = { Text("شناسه بسته (Package ID)") },
                        supportingText = { Text("مانند com.example.myapp؛ فقط حروف لاتین، عدد و زیرخط") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = exportVersionName,
                        onValueChange = {
                            exportVersionName = it
                            exportSettingsStore.saveVersionName(exportVersionName)
                        },
                        label = { Text("نام نسخه (Version Name)") },
                        supportingText = { Text("مثلاً 1.0.0 یا 2.1-beta") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = exportVersionCode,
                        onValueChange = {
                            exportVersionCode = it.filter(Char::isDigit).take(9)
                            exportSettingsStore.saveVersionCode(exportVersionCode)
                        },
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
                        if (exportLauncherIcon == null) "آیکون پیش‌فرض اندروید من استفاده می‌شود."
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
                val validExportSettings = exportAppLabel.isNotBlank() &&
                    ProjectPackageExporter.isValidPackageId(exportPackageId.trim()) &&
                    ProjectPackageExporter.isValidVersionName(exportVersionName) &&
                    exportVersionCode.toIntOrNull()?.let { it > 0 } == true
                Column(horizontalAlignment = Alignment.End) {
                    Button(
                        enabled = validExportSettings,
                        onClick = {
                            val fileName = ProjectPackageExporter.safeFileName(exportAppLabel) + ".apk"
                            showExportDialog = false
                            apkOutputPicker.launch(fileName)
                        }
                    ) { Text("ساخت APK روی گوشی") }
                    TextButton(
                        enabled = validExportSettings,
                        onClick = {
                            val fileName = ProjectPackageExporter.safeFileName(exportAppLabel) + ".zip"
                            showExportDialog = false
                            projectZipPicker.launch(fileName)
                        }
                    ) { Text("دریافت پروژه Android (ZIP)") }
                }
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

    buildProgress?.let { progress ->
        val fraction = if (progress.totalSteps > 0) {
            (progress.completedSteps.toFloat() / progress.totalSteps).coerceIn(0f, 1f)
        } else 0f
        val stageLabel = when (progress.stage) {
            BuildStage.PREPARE -> "آماده‌سازی پروژه"
            BuildStage.RESOURCE -> "آماده‌سازی منابع"
            BuildStage.COMPILE -> "کامپایل کد"
            BuildStage.DEX -> "تبدیل کد به DEX"
            BuildStage.PACKAGE -> "بسته‌بندی APK"
            BuildStage.SIGN -> "امضای APK"
            BuildStage.INSTALL -> "نصب برنامه"
        }
        AlertDialog(
            onDismissRequest = {},
            title = { Text("در حال ساخت APK") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stageLabel)
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                    Text("مرحله ${progress.completedSteps.coerceAtMost(progress.totalSteps)} از ${progress.totalSteps}")
                    Text(
                        if (progress.state == BuildProgressState.COMPLETED) "این مرحله با موفقیت تمام شد."
                        else "لطفاً تا پایان ساخت، برنامه را نبندید."
                    )
                }
            },
            confirmButton = {}
        )
    }

    previewPdfFile?.let { pdfFile ->
        PdfPreviewDialog(file = pdfFile, onDismiss = { previewPdfFile = null })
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
private fun HomeAction(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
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
private fun VideoPreview(source: String) {
    var playing by remember(source) { mutableStateOf(false) }
    val thumbnail by produceState<android.graphics.Bitmap?>(initialValue = null, key1 = source) {
        value = withContext(kotlinx.coroutines.Dispatchers.IO) {
            val retriever = android.media.MediaMetadataRetriever()
            try {
                val path = Uri.parse(source).path ?: return@withContext null
                retriever.setDataSource(path)
                retriever.getFrameAtTime(1_000_000, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } catch (_: Exception) {
                null
            } finally {
                try { retriever.release() } catch (_: Exception) { }
            }
        }
    }
    if (playing) {
        AndroidView(
            modifier = Modifier.fillMaxWidth().height(180.dp),
            factory = { viewContext ->
                android.widget.VideoView(viewContext).apply {
                    setBackgroundColor(android.graphics.Color.BLACK)
                    val controller = android.widget.MediaController(viewContext)
                    controller.setAnchorView(this)
                    setMediaController(controller)
                    tag = source
                    setVideoURI(Uri.parse(source))
                    setOnPreparedListener { player -> player.isLooping = false; start() }
                    setOnCompletionListener { playing = false }
                }
            },
            update = { view -> if (view.tag != source) { view.tag = source; view.setVideoURI(Uri.parse(source)); view.start() } }
        )
    } else {
        Box(
            modifier = Modifier.fillMaxWidth().height(180.dp)
                .background(Color(0xFF101827), RoundedCornerShape(12.dp))
                .clickable { playing = true },
            contentAlignment = Alignment.Center
        ) {
            if (thumbnail != null) {
                androidx.compose.foundation.Image(
                    bitmap = thumbnail!!.asImageBitmap(),
                    contentDescription = "پیش‌نمایش ویدیو",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit
                )
            } else {
                Icon(Icons.Default.VideoLibrary, contentDescription = null, tint = Color.White, modifier = Modifier.size(52.dp))
            }
            Surface(color = Color(0xCC172033), shape = CircleShape) {
                Icon(Icons.Default.PlayArrow, contentDescription = "پخش ویدیو", tint = Color.White, modifier = Modifier.padding(10.dp).size(28.dp))
            }
        }
    }
}

@Composable
private fun VisualEditorScreen(
    onSyncHtml: () -> Unit,
    blocks: List<CanvasBlock>,
    selectedIndex: Int,
    previewBaseUrl: String,
    buttonMedia: List<Pair<String, String>>,
    onPickImage: () -> Unit,
    onPickVideo: () -> Unit,
    onPickAudio: () -> Unit,
    onMove: (Int, Int) -> Unit,
    onSelect: (Int) -> Unit,
    onAdd: (String, String) -> Unit,
    onEdit: (Int, String) -> Unit,
    onStyle: (Int, String, String, Int) -> Unit,
    onButtonBorderStyle: (Int, String) -> Unit,
    onButtonVisualStyle: (Int, String, String, Int) -> Unit,
    onButtonConfig: (Int, String, String) -> Unit,
    onButtonMenuGroup: (Int, String) -> Unit,
    onButtonConfirmation: (Int, String) -> Unit,
    onButtonActions: (Int, List<ButtonActionStep>) -> Unit,
    onDelete: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    Column(
        modifier
            .background(Color(0xFFF5F7FC))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("ویرایشگر بصری", fontSize = 22.sp, color = Color(0xFF17233C), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                Text("اجزای صفحه را طراحی و شخصی‌سازی کنید", fontSize = 12.sp, color = Color(0xFF8792A8))
            }
            Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFEAF0FF)) {
                Icon(Icons.Default.Palette, null, tint = Color(0xFF315FEA), modifier = Modifier.padding(10.dp))
            }
        }
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("ساخت منوی دکمه‌ای", fontSize = 13.sp, color = Color(0xFF64748B), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                Text("برای ساخت فهرست، چند گزینه اضافه کنید؛ هر گزینه به شکل مستطیل جداگانه با فاصله نمایش داده می‌شود.", fontSize = 11.sp, color = Color(0xFF8792A8))
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    FilledTonalButton(onClick = { onAdd("عنوان", "عنوان جدید") }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Icon(Icons.Default.Title, null, modifier = Modifier.size(17.dp)); Spacer(Modifier.width(4.dp)); Text("عنوان", fontSize = 12.sp)
                    }
                    FilledTonalButton(onClick = { onAdd("دکمه", "دکمه جدید") }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Icon(Icons.Default.SmartButton, null, modifier = Modifier.size(17.dp)); Spacer(Modifier.width(4.dp)); Text("گزینه منو", fontSize = 12.sp)
                    }
                    FilledTonalButton(onClick = onPickImage, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Icon(Icons.Default.AddPhotoAlternate, null, modifier = Modifier.size(17.dp)); Spacer(Modifier.width(4.dp)); Text("تصویر", fontSize = 12.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    FilledTonalButton(onClick = onPickVideo, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Icon(Icons.Default.VideoLibrary, null, modifier = Modifier.size(17.dp)); Spacer(Modifier.width(4.dp)); Text("ویدیو", fontSize = 12.sp)
                    }
                    FilledTonalButton(onClick = onPickAudio, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Icon(Icons.Default.MusicNote, null, modifier = Modifier.size(17.dp)); Spacer(Modifier.width(4.dp)); Text("صوت", fontSize = 12.sp)
                    }
                    Spacer(Modifier.weight(1f))
                }
            }
        }
        Button(
            onClick = onSyncHtml,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(15.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF315FEA))
        ) {
            Icon(Icons.Default.Visibility, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("اعمال تغییرات و پیش‌نمایش")
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(23.dp)
        ) {
            Column(
                Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("بوم طراحی", color = Color(0xFF17233C), fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("${blocks.size} جزء", color = Color(0xFF8792A8), fontSize = 11.sp)
                }
                if (blocks.isEmpty()) {
                    Column(Modifier.fillMaxWidth().height(180.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(Icons.Default.Widgets, null, tint = Color(0xFFB4C0D4), modifier = Modifier.size(42.dp))
                        Text("صفحه هنوز خالی است", color = Color(0xFF64748B), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                        Text("از بخش افزودن جزء شروع کنید.", color = Color(0xFF8792A8), fontSize = 11.sp)
                    }
                }
                blocks.forEachIndexed { index, block ->
                    val selected = selectedIndex == index
                    var dragOffset by remember(index) { mutableFloatStateOf(0f) }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(index, blocks.size) {
                                detectDragGesturesAfterLongPress(
                                    onDragEnd = { dragOffset = 0f },
                                    onDragCancel = { dragOffset = 0f }
                                ) { change, dragAmount ->
                                    change.consume()
                                    dragOffset += dragAmount.y
                                    val threshold = with(density) { 52.dp.toPx() }
                                    if (dragOffset >= threshold && index < blocks.lastIndex) {
                                        onMove(index, 1)
                                        dragOffset = 0f
                                    } else if (dragOffset <= -threshold && index > 0) {
                                        onMove(index, -1)
                                        dragOffset = 0f
                                    }
                                }
                            }
                            .clickable { onSelect(index) },
                        border = if (selected) androidx.compose.foundation.BorderStroke(2.dp, Color(0xFF315FEA)) else null,
                        colors = CardDefaults.cardColors(containerColor = if (selected) Color(0xFFEAF0FF) else Color(0xFFF7F8FC)),
                        shape = RoundedCornerShape(15.dp)
                    ) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = RoundedCornerShape(10.dp), color = Color.White) {
                                Icon(when (block.kind) {
                                    "دکمه" -> Icons.Default.SmartButton
                                    "تصویر" -> Icons.Default.Image
                                    "ویدیو" -> Icons.Default.VideoLibrary
                                    "صوت" -> Icons.Default.MusicNote
                                    else -> Icons.Default.Title
                                }, null, tint = Color(0xFF315FEA), modifier = Modifier.padding(8.dp).size(19.dp))
                            }
                            val blockShape = when {
                                block.kind != "دکمه" -> RoundedCornerShape(10.dp)
                                block.buttonShape == "square" -> RoundedCornerShape(0.dp)
                                block.buttonShape == "pill" || block.buttonShape == "circle" -> RoundedCornerShape(50)
                                else -> RoundedCornerShape(block.buttonRadius.dp)
                            }
                            val buttonElevation = if (block.kind != "دکمه" || block.buttonEffect == "flat") 0.dp else 5.dp
                            val blockPreviewModifier = Modifier.weight(1f).padding(horizontal = 10.dp)
                                .then(if (buttonElevation > 0.dp) Modifier.shadow(buttonElevation, blockShape) else Modifier)
                                .background(colorFromHex(block.backgroundColor), blockShape)
                                .padding(10.dp)
                            Box(blockPreviewModifier, contentAlignment = Alignment.Center) {
                                when (block.kind) {
                                    "دکمه" -> Text(block.text, color = colorFromHex(block.textColor), fontSize = block.fontSize.sp)
                                    "تصویر" -> Text(if (block.text.startsWith("data:image/") || ProjectAssets.isStoredAsset(block.text)) "تصویر انتخاب‌شده" else block.text, color = colorFromHex(block.textColor), fontSize = block.fontSize.sp)
                                    "ویدیو" -> if (ProjectAssets.isStoredAsset(block.text)) {
                                        VideoPreview(source = previewBaseUrl + ProjectAssets.relativePath(block.text))
                                    } else Text(block.text, color = colorFromHex(block.textColor), fontSize = block.fontSize.sp)
                                    "صوت" -> Text(if (ProjectAssets.isStoredAsset(block.text)) "فایل صوتی ذخیره‌شده · پخش در پیش‌نمایش" else block.text, color = colorFromHex(block.textColor), fontSize = block.fontSize.sp)
                                    else -> Text(block.text, color = colorFromHex(block.textColor), fontSize = block.fontSize.sp)
                                }
                            }
                            Icon(
                                Icons.Default.DragHandle,
                                contentDescription = "برای جابه‌جایی، لمس طولانی و بکشید",
                                tint = Color(0xFF9AA8BD),
                                modifier = Modifier.size(22.dp)
                            )
                            if (selected) Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF315FEA), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
        if (selectedIndex in blocks.indices) {
            var editedText by remember(selectedIndex, blocks[selectedIndex].text) {
                mutableStateOf(blocks[selectedIndex].text)
            }
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("تنظیم جزء انتخاب‌شده", color = Color(0xFF17233C), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(blocks[selectedIndex].kind, color = Color(0xFF315FEA), fontSize = 11.sp)
                    }
                    val palette = listOf("#172033", "#FFFFFF", "#258DDF", "#E53935", "#2E7D32", "#7B1FA2", "#FFB300")
                    Text("رنگ متن", fontSize = 12.sp, color = Color(0xFF64748B))
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        palette.forEach { hex ->
                            Box(Modifier.size(28.dp).background(colorFromHex(hex), RoundedCornerShape(9.dp)).clickable {
                                onStyle(selectedIndex, hex, blocks[selectedIndex].backgroundColor, blocks[selectedIndex].fontSize)
                            }, contentAlignment = Alignment.Center) {
                                if (blocks[selectedIndex].textColor == hex) Icon(Icons.Default.Check, null, tint = if (hex == "#FFFFFF" || hex == "#FFB300") Color.Black else Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    Text("رنگ پس‌زمینه", fontSize = 12.sp, color = Color(0xFF64748B))
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        palette.forEach { hex ->
                            Box(Modifier.size(28.dp).background(colorFromHex(hex), RoundedCornerShape(9.dp)).clickable {
                                onStyle(selectedIndex, blocks[selectedIndex].textColor, hex, blocks[selectedIndex].fontSize)
                            }, contentAlignment = Alignment.Center) {
                                if (blocks[selectedIndex].backgroundColor == hex) Icon(Icons.Default.Check, null, tint = if (hex == "#FFFFFF" || hex == "#FFB300") Color.Black else Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    if (blocks[selectedIndex].kind == "دکمه") {
                        Text("شکل و جلوه اختصاصی این دکمه", fontSize = 12.sp, color = Color(0xFF64748B))
                        val shapeChoices = listOf("rounded" to "گوشه‌گرد", "square" to "مستطیلی", "pill" to "کپسولی", "circle" to "دایره‌ای")
                        val effectChoices = listOf("flat" to "ساده", "raised" to "برجسته", "neumorphic" to "نئومورفیک", "glossy" to "براق سه‌بعدی")
                        var shapeExpanded by remember(selectedIndex) { mutableStateOf(false) }
                        var effectExpanded by remember(selectedIndex) { mutableStateOf(false) }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.weight(1f)) {
                                OutlinedButton(onClick = { shapeExpanded = true }, modifier = Modifier.fillMaxWidth()) { Text(shapeChoices.first { it.first == blocks[selectedIndex].buttonShape }.second, fontSize = 11.sp) }
                                DropdownMenu(expanded = shapeExpanded, onDismissRequest = { shapeExpanded = false }) { shapeChoices.forEach { (value, label) -> DropdownMenuItem(text = { Text(label) }, onClick = { onButtonVisualStyle(selectedIndex, value, blocks[selectedIndex].buttonEffect, blocks[selectedIndex].buttonRadius); shapeExpanded = false }) } }
                            }
                            Box(Modifier.weight(1f)) {
                                OutlinedButton(onClick = { effectExpanded = true }, modifier = Modifier.fillMaxWidth()) { Text(effectChoices.first { it.first == blocks[selectedIndex].buttonEffect }.second, fontSize = 11.sp) }
                                DropdownMenu(expanded = effectExpanded, onDismissRequest = { effectExpanded = false }) { effectChoices.forEach { (value, label) -> DropdownMenuItem(text = { Text(label) }, onClick = { onButtonVisualStyle(selectedIndex, blocks[selectedIndex].buttonShape, value, blocks[selectedIndex].buttonRadius); effectExpanded = false }) } }
                            }
                        }
                        if (blocks[selectedIndex].buttonShape == "rounded") {
                            Text("گردی گوشه‌ها: ${blocks[selectedIndex].buttonRadius}", fontSize = 11.sp, color = Color(0xFF64748B))
                            Slider(value = blocks[selectedIndex].buttonRadius.toFloat(), onValueChange = { onButtonVisualStyle(selectedIndex, blocks[selectedIndex].buttonShape, blocks[selectedIndex].buttonEffect, it.toInt()) }, valueRange = 0f..48f)
                        }
                        Text("رنگ حاشیه اختصاصی این دکمه", fontSize = 12.sp, color = Color(0xFF64748B))
                        val borderPalette = listOf("#7894C8", "#172033", "#FFFFFF", "#258DDF", "#E53935", "#2E7D32", "#7B1FA2", "#FFB300")
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            borderPalette.forEach { hex ->
                                Box(Modifier.size(28.dp).background(colorFromHex(hex), RoundedCornerShape(9.dp)).clickable {
                                    onButtonBorderStyle(selectedIndex, hex)
                                }, contentAlignment = Alignment.Center) {
                                    if (blocks[selectedIndex].buttonBorderColor == hex) Icon(Icons.Default.Check, null, tint = if (hex == "#FFFFFF" || hex == "#FFB300") Color.Black else Color.White, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                        var actionExpanded by remember(selectedIndex) { mutableStateOf(false) }
                        val button = blocks[selectedIndex]
                        val actions = listOf("none" to "بدون عملکرد", "url" to "بازکردن پیوند اینترنتی", "file" to "بازکردن فایل پروژه", "section" to "رفتن به بخش صفحه", "email" to "ارسال ایمیل", "phone" to "تماس تلفنی", "sms" to "ارسال پیامک", "alert" to "نمایش پیام", "copy" to "کپی متن", "share" to "اشتراک‌گذاری متن", "delay" to "مکث بین مراحل", "toggle" to "نمایش یا مخفی‌کردن بخش", "map" to "نمایش مکان روی نقشه", "back" to "بازگشت به صفحه قبل", "refresh" to "بارگذاری دوباره صفحه")
                        OutlinedTextField(value = editedText, onValueChange = { editedText = it; onEdit(selectedIndex, it) }, modifier = Modifier.fillMaxWidth(), label = { Text("عنوان دکمه") }, singleLine = true, shape = RoundedCornerShape(13.dp))
                        OutlinedTextField(
                            value = button.menuGroup,
                            onValueChange = { onButtonMenuGroup(selectedIndex, it) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("نام منو (برای گروه‌بندی دکمه‌ها)") },
                            supportingText = { Text("دکمه‌هایی با نام منوی یکسان در یک فهرست مستقل قرار می‌گیرند.") },
                            singleLine = true,
                            shape = RoundedCornerShape(13.dp)
                        )
                        Text("عملکرد هنگام لمس", fontSize = 12.sp, color = Color(0xFF64748B))
                        Box {
                            OutlinedButton(onClick = { actionExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(actions.firstOrNull { it.first == button.buttonAction }?.second ?: "بدون عملکرد")
                                Spacer(Modifier.weight(1f)); Icon(Icons.Default.ArrowDropDown, null)
                            }
                            DropdownMenu(expanded = actionExpanded, onDismissRequest = { actionExpanded = false }) {
                                actions.forEach { (value, label) -> DropdownMenuItem(text = { Text(label) }, onClick = { onButtonConfig(selectedIndex, value, button.buttonTarget); actionExpanded = false }) }
                            }
                        }
                        if (button.buttonAction != "none") {
                            Text("مراحل بعدی پس از عملکرد اصلی", fontSize = 12.sp, color = Color(0xFF64748B))
                            button.buttonActions.forEachIndexed { stepIndex, step ->
                                var stepExpanded by remember(selectedIndex, stepIndex) { mutableStateOf(false) }
                                val stepLabel = actions.firstOrNull { it.first == step.action }?.second ?: "نمایش پیام"
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(Modifier.weight(1f)) {
                                        OutlinedButton(onClick = { stepExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                                            Text("${stepIndex + 2}. $stepLabel")
                                            Spacer(Modifier.weight(1f)); Icon(Icons.Default.ArrowDropDown, null)
                                        }
                                        DropdownMenu(expanded = stepExpanded, onDismissRequest = { stepExpanded = false }) {
                                            actions.filter { it.first !in setOf("none", "file") }.forEach { (value, label) ->
                                                DropdownMenuItem(text = { Text(label) }, onClick = {
                                                    onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { it[stepIndex] = step.copy(action = value) })
                                                    stepExpanded = false
                                                })
                                            }
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            onButtonActions(selectedIndex, button.buttonActions.toMutableList().apply {
                                                add(stepIndex - 1, removeAt(stepIndex))
                                            })
                                        },
                                        enabled = stepIndex > 0
                                    ) { Icon(Icons.Default.KeyboardArrowUp, "انتقال مرحله به بالا") }
                                    IconButton(
                                        onClick = {
                                            onButtonActions(selectedIndex, button.buttonActions.toMutableList().apply {
                                                add(stepIndex + 1, removeAt(stepIndex))
                                            })
                                        },
                                        enabled = stepIndex < button.buttonActions.lastIndex
                                    ) { Icon(Icons.Default.KeyboardArrowDown, "انتقال مرحله به پایین") }
                                    IconButton(onClick = { onButtonActions(selectedIndex, button.buttonActions.filterIndexed { i, _ -> i != stepIndex }) }) {
                                        Icon(Icons.Default.Delete, "حذف مرحله")
                                    }
                                }
                                var conditionExpanded by remember(selectedIndex, stepIndex) { mutableStateOf(false) }
                                OutlinedButton(onClick = { conditionExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                                    Text(when (step.condition) { "confirm" -> "شرط: تأیید کاربر"; "input_equals" -> "شرط: تطبیق مقدار ورودی"; "input_not_equals" -> "شرط: متفاوت بودن مقدار ورودی"; "input_contains" -> "شرط: شامل بودن عبارت"; "input_not_empty" -> "شرط: ورودی خالی نباشد"; "element_exists" -> "شرط: وجود یک بخش در صفحه"; "element_visible" -> "شرط: قابل مشاهده بودن بخش"; else -> "شرط: همیشه اجرا شود" })
                                    Spacer(Modifier.weight(1f)); Icon(Icons.Default.ArrowDropDown, null)
                                }
                                DropdownMenu(expanded = conditionExpanded, onDismissRequest = { conditionExpanded = false }) {
                                    DropdownMenuItem(text = { Text("همیشه اجرا شود") }, onClick = {
                                        onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { it[stepIndex] = step.copy(condition = "always", conditionMessage = "") })
                                        conditionExpanded = false
                                    })
                                    DropdownMenuItem(text = { Text("فقط با تأیید کاربر") }, onClick = {
                                        onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { it[stepIndex] = step.copy(condition = "confirm", conditionValue = "") })
                                        conditionExpanded = false
                                    })
                                    DropdownMenuItem(text = { Text("اگر ورودی با مقدار مشخص برابر بود") }, onClick = {
                                        onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { it[stepIndex] = step.copy(condition = "input_equals", conditionMessage = "مقدار را وارد کنید", conditionValue = "") })
                                        conditionExpanded = false
                                    })
                                    DropdownMenuItem(text = { Text("اگر ورودی با مقدار مشخص برابر نبود") }, onClick = {
                                        onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { it[stepIndex] = step.copy(condition = "input_not_equals", conditionMessage = "مقدار را وارد کنید", conditionValue = "") })
                                        conditionExpanded = false
                                    })
                                    DropdownMenuItem(text = { Text("اگر ورودی شامل عبارت مشخص بود") }, onClick = {
                                        onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { it[stepIndex] = step.copy(condition = "input_contains", conditionMessage = "متن را وارد کنید", conditionValue = "") })
                                        conditionExpanded = false
                                    })
                                    DropdownMenuItem(text = { Text("اگر ورودی خالی نبود") }, onClick = {
                                        onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { it[stepIndex] = step.copy(condition = "input_not_empty", conditionMessage = "مقداری وارد کنید", conditionValue = "") })
                                        conditionExpanded = false
                                    })
                                    DropdownMenuItem(text = { Text("اگر بخش موردنظر در صفحه وجود داشت") }, onClick = {
                                        onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { it[stepIndex] = step.copy(condition = "element_exists", conditionMessage = "", conditionValue = "") })
                                        conditionExpanded = false
                                    })
                                    DropdownMenuItem(text = { Text("اگر بخش موردنظر قابل مشاهده بود") }, onClick = {
                                        onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { it[stepIndex] = step.copy(condition = "element_visible", conditionMessage = "", conditionValue = "") })
                                        conditionExpanded = false
                                    })
                                }
                                if (step.condition == "confirm" || step.condition == "input_equals" || step.condition == "input_not_equals" || step.condition == "input_contains" || step.condition == "input_not_empty") {
                                    OutlinedTextField(
                                        value = step.conditionMessage,
                                        onValueChange = { value -> onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { it[stepIndex] = step.copy(conditionMessage = value) }) },
                                        modifier = Modifier.fillMaxWidth(),
                                        label = { Text(if (step.condition == "confirm") "پیام پرسش پیش از این مرحله" else "متن درخواست ورود مقدار") },
                                        singleLine = true, shape = RoundedCornerShape(13.dp)
                                    )
                                }
                                if (step.condition == "input_equals" || step.condition == "input_not_equals" || step.condition == "input_contains" || step.condition == "element_exists" || step.condition == "element_visible") {
                                    OutlinedTextField(
                                        value = step.conditionValue,
                                        onValueChange = { value -> onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { it[stepIndex] = step.copy(conditionValue = value) }) },
                                        modifier = Modifier.fillMaxWidth(),
                                        label = { Text(if (step.condition == "element_exists" || step.condition == "element_visible") "شناسه بخش (ID)" else "مقدار مورد انتظار") },
                                        singleLine = true, shape = RoundedCornerShape(13.dp)
                                    )
                                }
                                if (step.condition != "always") {
                                    var falseActionExpanded by remember(selectedIndex, stepIndex) { mutableStateOf(false) }
                                    Text("در صورت برقرار نبودن شرط", fontSize = 12.sp, color = Color(0xFF64748B))
                                    Box {
                                        OutlinedButton(onClick = { falseActionExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                                            Text(actions.firstOrNull { it.first == step.conditionFalseAction }?.second ?: "بدون عملکرد")
                                            Spacer(Modifier.weight(1f)); Icon(Icons.Default.ArrowDropDown, null)
                                        }
                                        DropdownMenu(expanded = falseActionExpanded, onDismissRequest = { falseActionExpanded = false }) {
                                            actions.filter { it.first !in setOf("file") }.forEach { (value, label) ->
                                                DropdownMenuItem(text = { Text(label) }, onClick = {
                                                    onButtonActions(selectedIndex, button.buttonActions.toMutableList().also {
                                                        it[stepIndex] = step.copy(conditionFalseAction = value, conditionFalseTarget = if (value == "none") "" else step.conditionFalseTarget)
                                                    })
                                                    falseActionExpanded = false
                                                })
                                            }
                                        }
                                    }
                                    if (step.conditionFalseAction != "none") {
                                        OutlinedTextField(
                                            value = step.conditionFalseTarget,
                                            onValueChange = { value -> onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { it[stepIndex] = step.copy(conditionFalseTarget = value) }) },
                                            modifier = Modifier.fillMaxWidth(),
                                            label = { Text("مقصد عملکرد جایگزین") },
                                            singleLine = true, shape = RoundedCornerShape(13.dp)
                                        )
                                    }
                                }
                                if (step.condition != "always") {
                                    Text("مراحل مسیر برقرار بودن شرط (حداکثر ۵ عملکرد)", fontSize = 12.sp, color = Color(0xFF64748B))
                                    step.conditionTrueActions.forEachIndexed { branchIndex, branchAction ->
                                        var branchExpanded by remember(selectedIndex, stepIndex, branchIndex) { mutableStateOf(false) }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Box(Modifier.weight(1f)) {
                                                OutlinedButton(onClick = { branchExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                                                    Text(actions.firstOrNull { it.first == branchAction.action }?.second ?: "نمایش پیام")
                                                    Spacer(Modifier.weight(1f)); Icon(Icons.Default.ArrowDropDown, null)
                                                }
                                                DropdownMenu(expanded = branchExpanded, onDismissRequest = { branchExpanded = false }) {
                                                    actions.filter { it.first !in setOf("none", "file") }.forEach { (value, label) ->
                                                        DropdownMenuItem(text = { Text(label) }, onClick = {
                                                            onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { list ->
                                                                list[stepIndex] = step.copy(conditionTrueActions = step.conditionTrueActions.toMutableList().also { it[branchIndex] = branchAction.copy(action = value) })
                                                            })
                                                            branchExpanded = false
                                                        })
                                                    }
                                                }
                                            }
                                            IconButton(onClick = {
                                                onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { list ->
                                                    list[stepIndex] = step.copy(conditionTrueActions = step.conditionTrueActions.filterIndexed { i, _ -> i != branchIndex })
                                                })
                                            }) { Icon(Icons.Default.Delete, "حذف عملکرد مسیر بله") }
                                        }
                                        OutlinedTextField(
                                            value = branchAction.target,
                                            onValueChange = { value -> onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { list ->
                                                list[stepIndex] = step.copy(conditionTrueActions = step.conditionTrueActions.toMutableList().also { it[branchIndex] = branchAction.copy(target = value) })
                                            }) },
                                            modifier = Modifier.fillMaxWidth(),
                                            label = { Text("مقصد عملکرد مسیر بله ${branchIndex + 1}") },
                                            singleLine = true, shape = RoundedCornerShape(13.dp)
                                        )
                                        OutlinedButton(
                                            onClick = { onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { list ->
                                                val current = list[stepIndex].conditionTrueActions
                                                list[stepIndex] = list[stepIndex].copy(conditionTrueActions = current.toMutableList().also { it[branchIndex] = branchAction.copy(action = if (branchAction.condition == "always") "none" else "alert", condition = if (branchAction.condition == "always") "confirm" else "always", conditionMessage = if (branchAction.condition == "always") "شرط تو در تو را تأیید می‌کنید؟" else "") })
                                            }) },
                                            modifier = Modifier.fillMaxWidth()
                                        ) { Text(if (branchAction.condition == "always") "＋ افزودن شرط تو در تو به این عملکرد" else "حذف شرط تو در تو") }
                                        if (branchAction.condition != "always") {
                                            OutlinedTextField(
                                                value = branchAction.conditionMessage,
                                                onValueChange = { value -> onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { list ->
                                                    list[stepIndex] = list[stepIndex].copy(conditionTrueActions = list[stepIndex].conditionTrueActions.toMutableList().also { it[branchIndex] = branchAction.copy(conditionMessage = value) })
                                                }) },
                                                modifier = Modifier.fillMaxWidth(),
                                                label = { Text("متن پرسش شرط تو در تو") },
                                                singleLine = true, shape = RoundedCornerShape(13.dp)
                                            )
                                            Text("عملکردهای مسیر بله شرط تو در تو", fontSize = 11.sp, color = Color(0xFF64748B))
                                            branchAction.conditionTrueActions.forEachIndexed { nestedIndex, nested ->
                                                OutlinedTextField(
                                                    value = nested.target,
                                                    onValueChange = { value -> onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { list ->
                                                        list[stepIndex] = list[stepIndex].copy(conditionTrueActions = list[stepIndex].conditionTrueActions.toMutableList().also { it[branchIndex] = branchAction.copy(conditionTrueActions = branchAction.conditionTrueActions.toMutableList().also { it[nestedIndex] = nested.copy(target = value) }) })
                                                    }) },
                                                    modifier = Modifier.fillMaxWidth(),
                                                    label = { Text("پیام مسیر بله ${nestedIndex + 1}") },
                                                    singleLine = true, shape = RoundedCornerShape(13.dp)
                                                )
                                            }
                                            OutlinedButton(onClick = { onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { list ->
                                                list[stepIndex] = list[stepIndex].copy(conditionTrueActions = list[stepIndex].conditionTrueActions.toMutableList().also { it[branchIndex] = branchAction.copy(conditionTrueActions = branchAction.conditionTrueActions + ButtonBranchAction()) })
                                            }) }, enabled = branchAction.conditionTrueActions.size < 3, modifier = Modifier.fillMaxWidth()) { Text("＋ افزودن عملکرد مسیر بله") }
                                            Text("عملکردهای مسیر خیر شرط تو در تو", fontSize = 11.sp, color = Color(0xFF64748B))
                                            branchAction.conditionFalseActions.forEachIndexed { nestedIndex, nested ->
                                                OutlinedTextField(
                                                    value = nested.target,
                                                    onValueChange = { value -> onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { list ->
                                                        list[stepIndex] = list[stepIndex].copy(conditionTrueActions = list[stepIndex].conditionTrueActions.toMutableList().also { it[branchIndex] = branchAction.copy(conditionFalseActions = branchAction.conditionFalseActions.toMutableList().also { it[nestedIndex] = nested.copy(target = value) }) })
                                                    }) },
                                                    modifier = Modifier.fillMaxWidth(),
                                                    label = { Text("پیام مسیر خیر ${nestedIndex + 1}") },
                                                    singleLine = true, shape = RoundedCornerShape(13.dp)
                                                )
                                            }
                                            OutlinedButton(onClick = { onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { list ->
                                                list[stepIndex] = list[stepIndex].copy(conditionTrueActions = list[stepIndex].conditionTrueActions.toMutableList().also { it[branchIndex] = branchAction.copy(conditionFalseActions = branchAction.conditionFalseActions + ButtonBranchAction()) })
                                            }) }, enabled = branchAction.conditionFalseActions.size < 3, modifier = Modifier.fillMaxWidth()) { Text("＋ افزودن عملکرد مسیر خیر") }
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { list ->
                                            list[stepIndex] = step.copy(conditionTrueActions = step.conditionTrueActions + ButtonBranchAction())
                                        }) },
                                        modifier = Modifier.fillMaxWidth(),
                                        enabled = step.conditionTrueActions.size < 5
                                    ) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("افزودن عملکرد به مسیر بله") }

                                    Text("مراحل مسیر برقرار نبودن شرط (حداکثر ۵ عملکرد)", fontSize = 12.sp, color = Color(0xFF64748B))
                                    step.conditionFalseActions.forEachIndexed { branchIndex, branchAction ->
                                        var branchExpanded by remember(selectedIndex, stepIndex, branchIndex, "false") { mutableStateOf(false) }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Box(Modifier.weight(1f)) {
                                                OutlinedButton(onClick = { branchExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                                                    Text(actions.firstOrNull { it.first == branchAction.action }?.second ?: "نمایش پیام")
                                                    Spacer(Modifier.weight(1f)); Icon(Icons.Default.ArrowDropDown, null)
                                                }
                                                DropdownMenu(expanded = branchExpanded, onDismissRequest = { branchExpanded = false }) {
                                                    actions.filter { it.first !in setOf("none", "file") }.forEach { (value, label) ->
                                                        DropdownMenuItem(text = { Text(label) }, onClick = {
                                                            onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { list ->
                                                                list[stepIndex] = step.copy(conditionFalseActions = step.conditionFalseActions.toMutableList().also { it[branchIndex] = branchAction.copy(action = value) })
                                                            })
                                                            branchExpanded = false
                                                        })
                                                    }
                                                }
                                            }
                                            IconButton(onClick = {
                                                onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { list ->
                                                    list[stepIndex] = step.copy(conditionFalseActions = step.conditionFalseActions.filterIndexed { i, _ -> i != branchIndex })
                                                })
                                            }) { Icon(Icons.Default.Delete, "حذف عملکرد مسیر خیر") }
                                        }
                                        OutlinedTextField(
                                            value = branchAction.target,
                                            onValueChange = { value -> onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { list ->
                                                list[stepIndex] = step.copy(conditionFalseActions = step.conditionFalseActions.toMutableList().also { it[branchIndex] = branchAction.copy(target = value) })
                                            }) },
                                            modifier = Modifier.fillMaxWidth(),
                                            label = { Text("مقصد عملکرد مسیر خیر ${branchIndex + 1}") },
                                            singleLine = true, shape = RoundedCornerShape(13.dp)
                                        )
                                        OutlinedButton(
                                            onClick = { onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { list ->
                                                val current = list[stepIndex].conditionFalseActions
                                                list[stepIndex] = list[stepIndex].copy(conditionFalseActions = current.toMutableList().also { it[branchIndex] = branchAction.copy(condition = if (branchAction.condition == "always") "confirm" else "always", conditionMessage = if (branchAction.condition == "always") "شرط تو در تو را تأیید می‌کنید؟" else "") })
                                            }) },
                                            modifier = Modifier.fillMaxWidth()
                                        ) { Text(if (branchAction.condition == "always") "＋ افزودن شرط تو در تو به این عملکرد" else "حذف شرط تو در تو") }
                                        if (branchAction.condition != "always") {
                                            OutlinedTextField(
                                                value = branchAction.conditionMessage,
                                                onValueChange = { value -> onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { list ->
                                                    list[stepIndex] = list[stepIndex].copy(conditionFalseActions = list[stepIndex].conditionFalseActions.toMutableList().also { it[branchIndex] = branchAction.copy(conditionMessage = value) })
                                                }) },
                                                modifier = Modifier.fillMaxWidth(),
                                                label = { Text("متن پرسش شرط تو در تو") },
                                                singleLine = true, shape = RoundedCornerShape(13.dp)
                                            )
                                            Text("عملکردهای مسیر بله شرط تو در تو", fontSize = 11.sp, color = Color(0xFF64748B))
                                            branchAction.conditionTrueActions.forEachIndexed { nestedIndex, nested ->
                                                OutlinedTextField(
                                                    value = nested.target,
                                                    onValueChange = { value -> onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { list ->
                                                        list[stepIndex] = list[stepIndex].copy(conditionFalseActions = list[stepIndex].conditionFalseActions.toMutableList().also { it[branchIndex] = branchAction.copy(conditionTrueActions = branchAction.conditionTrueActions.toMutableList().also { it[nestedIndex] = nested.copy(target = value) }) })
                                                    }) },
                                                    modifier = Modifier.fillMaxWidth(),
                                                    label = { Text("پیام مسیر بله ${nestedIndex + 1}") },
                                                    singleLine = true, shape = RoundedCornerShape(13.dp)
                                                )
                                            }
                                            OutlinedButton(onClick = { onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { list ->
                                                list[stepIndex] = list[stepIndex].copy(conditionFalseActions = list[stepIndex].conditionFalseActions.toMutableList().also { it[branchIndex] = branchAction.copy(conditionTrueActions = branchAction.conditionTrueActions + ButtonBranchAction()) })
                                            }) }, enabled = branchAction.conditionTrueActions.size < 3, modifier = Modifier.fillMaxWidth()) { Text("＋ افزودن عملکرد مسیر بله") }
                                            Text("عملکردهای مسیر خیر شرط تو در تو", fontSize = 11.sp, color = Color(0xFF64748B))
                                            branchAction.conditionFalseActions.forEachIndexed { nestedIndex, nested ->
                                                OutlinedTextField(
                                                    value = nested.target,
                                                    onValueChange = { value -> onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { list ->
                                                        list[stepIndex] = list[stepIndex].copy(conditionFalseActions = list[stepIndex].conditionFalseActions.toMutableList().also { it[branchIndex] = branchAction.copy(conditionFalseActions = branchAction.conditionFalseActions.toMutableList().also { it[nestedIndex] = nested.copy(target = value) }) })
                                                    }) },
                                                    modifier = Modifier.fillMaxWidth(),
                                                    label = { Text("پیام مسیر خیر ${nestedIndex + 1}") },
                                                    singleLine = true, shape = RoundedCornerShape(13.dp)
                                                )
                                            }
                                            OutlinedButton(onClick = { onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { list ->
                                                list[stepIndex] = list[stepIndex].copy(conditionFalseActions = list[stepIndex].conditionFalseActions.toMutableList().also { it[branchIndex] = branchAction.copy(conditionFalseActions = branchAction.conditionFalseActions + ButtonBranchAction()) })
                                            }) }, enabled = branchAction.conditionFalseActions.size < 3, modifier = Modifier.fillMaxWidth()) { Text("＋ افزودن عملکرد مسیر خیر") }
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { list ->
                                            list[stepIndex] = step.copy(conditionFalseActions = step.conditionFalseActions + ButtonBranchAction())
                                        }) },
                                        modifier = Modifier.fillMaxWidth(),
                                        enabled = step.conditionFalseActions.size < 5
                                    ) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("افزودن عملکرد به مسیر خیر") }
                                }
                                OutlinedTextField(
                                    value = step.target,
                                    onValueChange = { value -> onButtonActions(selectedIndex, button.buttonActions.toMutableList().also { it[stepIndex] = step.copy(target = value) }) },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text(if (step.action == "delay") "مدت مکث به میلی‌ثانیه (حداکثر ۳۰٬۰۰۰)" else "مقصد مرحله ${stepIndex + 2}") },
                                    singleLine = true, shape = RoundedCornerShape(13.dp)
                                )
                            }
                            OutlinedButton(onClick = { onButtonActions(selectedIndex, button.buttonActions + ButtonActionStep("alert", "")) }, modifier = Modifier.fillMaxWidth(), enabled = button.buttonAction != "file" && button.buttonActions.size < 8) {
                                Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("افزودن مرحله بعدی")
                            }
                            if (button.buttonAction == "file") Text("برای دکمه‌های فایل، فعلاً فقط همان نمایش رسانه اجرا می‌شود.", fontSize = 11.sp, color = Color(0xFF8792A8))
                            OutlinedTextField(
                                value = button.buttonConfirmation,
                                onValueChange = { onButtonConfirmation(selectedIndex, it) },
                                modifier = Modifier.fillMaxWidth(), label = { Text("پیام تأیید پیش از اجرای زنجیره (اختیاری)") },
                                singleLine = true, shape = RoundedCornerShape(13.dp)
                            )
                        }
                        if (button.buttonAction == "file") {
                            var fileExpanded by remember(selectedIndex) { mutableStateOf(false) }
                            OutlinedButton(onClick = { fileExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(buttonMedia.firstOrNull { it.second == button.buttonTarget }?.first ?: "انتخاب فایل از کتابخانه رسانه")
                                Spacer(Modifier.weight(1f)); Icon(Icons.Default.ArrowDropDown, null)
                            }
                            DropdownMenu(expanded = fileExpanded, onDismissRequest = { fileExpanded = false }) {
                                buttonMedia.forEach { (name, reference) ->
                                    DropdownMenuItem(text = { Text(name) }, onClick = {
                                        onButtonConfig(selectedIndex, "file", reference)
                                        fileExpanded = false
                                    })
                                }
                            }
                            if (buttonMedia.isEmpty()) Text("ابتدا فایل موردنظر را به منابع همین پروژه اضافه کنید.", fontSize = 11.sp, color = Color(0xFF8792A8))
                        } else if (button.buttonAction != "none") {
                            OutlinedTextField(value = button.buttonTarget, onValueChange = { onButtonConfig(selectedIndex, button.buttonAction, it) }, modifier = Modifier.fillMaxWidth(), label = { Text(when(button.buttonAction) { "url" -> "نشانی کامل پیوند (https://...)"; "section", "toggle" -> "شناسه بخش مقصد در صفحه"; "email" -> "نشانی ایمیل"; "phone", "sms" -> "شماره تلفن"; "alert" -> "متن پیام نمایشی"; "copy", "share" -> "متن برای کپی یا اشتراک"; "map" -> "آدرس یا نام مکان"; "delay" -> "مدت مکث به میلی‌ثانیه (حداکثر ۳۰٬۰۰۰)"; else -> "مقصد" }) }, singleLine = true, shape = RoundedCornerShape(13.dp))
                        }
                    } else if (blocks[selectedIndex].kind !in setOf("تصویر", "ویدیو", "صوت")) {
                        Text("اندازه متن: ${blocks[selectedIndex].fontSize}", fontSize = 12.sp, color = Color(0xFF64748B))
                        Slider(value = blocks[selectedIndex].fontSize.toFloat(), onValueChange = { size ->
                            onStyle(selectedIndex, blocks[selectedIndex].textColor, blocks[selectedIndex].backgroundColor, size.toInt())
                        }, valueRange = 10f..48f)
                    }
                    if (blocks[selectedIndex].kind == "تصویر" && (blocks[selectedIndex].text.startsWith("data:image/") || ProjectAssets.isStoredAsset(blocks[selectedIndex].text))) {
                        Text("تصویر داخل پروژه ذخیره شده است.", color = Color(0xFF8792A8), fontSize = 12.sp)
                        OutlinedButton(onClick = onPickImage, shape = RoundedCornerShape(12.dp)) { Text("جایگزینی تصویر") }
                    } else if (blocks[selectedIndex].kind == "ویدیو" || blocks[selectedIndex].kind == "صوت") {
                        Text("رسانه داخل منابع پروژه ذخیره شده است.", color = Color(0xFF8792A8), fontSize = 12.sp)
                        OutlinedButton(onClick = if (blocks[selectedIndex].kind == "ویدیو") onPickVideo else onPickAudio, shape = RoundedCornerShape(12.dp)) {
                            Text(if (blocks[selectedIndex].kind == "ویدیو") "جایگزینی ویدیو" else "جایگزینی فایل صوتی")
                        }
                    } else {
                        OutlinedTextField(
                            value = editedText,
                            onValueChange = {
                                editedText = it
                                onEdit(selectedIndex, it)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("متن یا عنوان") },
                            shape = RoundedCornerShape(13.dp),
                            singleLine = true
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(onClick = { onMove(selectedIndex, -1) }, enabled = selectedIndex > 0) { Icon(Icons.Default.KeyboardArrowUp, "انتقال به بالا") }
                            IconButton(onClick = { onMove(selectedIndex, 1) }, enabled = selectedIndex < blocks.lastIndex) { Icon(Icons.Default.KeyboardArrowDown, "انتقال به پایین") }
                        }
                        TextButton(onClick = { onDelete(selectedIndex) }) {
                            Icon(Icons.Default.DeleteOutline, null, tint = Color(0xFFDC6470))
                            Text("حذف جزء", color = Color(0xFFDC6470))
                        }
                    }
                }
            }
        }
    }
}
