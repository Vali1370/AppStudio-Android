package com.appstudio.mobile

/**
 * Renders project files assigned to buttons. Video buttons open a dedicated
 * in-app media page instead of expanding a player underneath the button.
 */
internal object BuildHtmlButtonMenu {
    fun render(id: String, buttonText: String, style: String, storedReference: String, confirmation: String = ""): String {
        val path = ProjectAssets.relativePath(storedReference)
        val safePath = path.escapeMenuHtml()
        val safeName = path.substringAfterLast('/').escapeMenuHtml()
        val safeId = id.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.ifBlank { "media-button" }
        val extension = safeName.substringAfterLast('.', "").lowercase()
        val cleanConfirmation = confirmation.trim().replace("\\", "\\\\").replace("'", "\\'").replace("\r", "").replace("\n", "").escapeMenuHtml()

        if (extension in setOf("mp4", "webm")) {
            val onclick = if (cleanConfirmation.isBlank()) {
                "window.appStudioOpenVideo(this)"
            } else {
                "if(window.confirm('$cleanConfirmation')){window.appStudioOpenVideo(this)}"
            }
            return """
                <button type="button" class="appstudio-video-page-trigger" id="video-menu-$safeId"
                    data-media-src="$safePath" data-media-title="$safeName"
                    onclick="$onclick"
                    style="$style;border:0;cursor:pointer;display:block;width:100%;min-height:50px">
                    $buttonText
                </button>
            """.trimIndent()
        }

        if (extension == "pdf") {
            val openPdf = "window.location.href='appstudio-pdf://open/$safePath'"
            val onclick = if (cleanConfirmation.isBlank()) openPdf
                else "if(window.confirm('$cleanConfirmation')){$openPdf}"
            return """
                <button type="button" class="appstudio-pdf-button" id="pdf-button-$safeId"
                    data-appstudio-pdf="$safePath" onclick="$onclick"
                    style="$style;border:0;cursor:pointer;display:flex;align-items:center;justify-content:center;gap:10px;width:100%;min-height:52px;padding:14px 18px;border-radius:12px">
                    <span aria-hidden="true">📄</span><span>$buttonText</span>
                </button>
            """.trimIndent()
        }

        val summaryClickHandler = buildString {
            if (cleanConfirmation.isNotBlank()) {
                append("if(!window.confirm('$cleanConfirmation'))return false;")
            }
            append("var d=this.parentElement;setTimeout(function(){")
            append("var image=d.querySelector('img[data-appstudio-image-src]');")
            append("if(image&&!image.getAttribute('src')){")
            append("image.src=new URL(image.getAttribute('data-appstudio-image-src'),document.baseURI).toString();")
            append("}},0)")
        }
        val viewer = when (extension) {
            "jpg", "jpeg", "png", "webp", "gif" ->
                """<img data-appstudio-image-src="$safePath" alt="$safeName" style="display:block;width:auto;max-width:100%;max-height:65vh;height:auto;object-fit:contain;margin:12px auto;border-radius:10px" onerror="this.style.display='none';this.insertAdjacentHTML('afterend','<p style=&quot;text-align:center;color:#b91c1c&quot;>بارگذاری تصویر ناموفق بود.</p>')">"""
            "mp3", "m4a", "wav", "ogg" ->
                """<audio controls preload="none" style="display:block;width:100%;max-width:560px;margin:12px auto"><source src="$safePath"></audio>"""
            "pdf" ->
                """<a class="appstudio-pdf-link" href="appstudio-pdf://open/$safePath">📄 مشاهده فایل PDF: $safeName</a>"""
            else ->
                """<a href="$safePath" download="$safeName" rel="noopener">دریافت فایل: $safeName</a>"""
        }
        return """
            <details class="appstudio-button-menu" id="media-menu-$safeId" style="margin:10px 0">
              <summary onclick="$summaryClickHandler" style="$style;border:0;cursor:pointer;list-style:none;display:block">
                $buttonText
              </summary>
              <div class="appstudio-button-submenu" style="margin-top:8px;padding:12px;border:1px solid #dbe3ee;border-radius:12px;background:#fff;overflow:hidden">
                $viewer
              </div>
            </details>
        """.trimIndent()
    }

    /** Inject once into generated HTML so both preview and exported APK share the same video page. */
    fun runtimeScript(): String = """
        <script>
        (function () {
          if (window.__appStudioMediaRuntimeLoaded) return;
          window.__appStudioMediaRuntimeLoaded = true;
          var mediaPage = null;
          var activeVideo = null;

          function closeMediaPage(fromBrowserBack) {
            if (!mediaPage) return;
            var oldPage = mediaPage;
            mediaPage = null;
            if (activeVideo) {
              try { activeVideo.pause(); activeVideo.removeAttribute('src'); activeVideo.load(); } catch (e) {}
              activeVideo = null;
            }
            oldPage.remove();
            if (!fromBrowserBack && window.history.state && window.history.state.appStudioMediaPage) {
              window.history.back();
            }
          }

          window.addEventListener('popstate', function () {
            if (mediaPage) closeMediaPage(true);
          });

          window.appStudioOpenVideo = function (trigger) {
            if (!trigger) return;
            var src = trigger.getAttribute('data-media-src');
            var title = trigger.getAttribute('data-media-title') || 'پخش ویدیو';
            if (!src) return;
            if (mediaPage) closeMediaPage(true);

            window.history.pushState({ appStudioMediaPage: true }, '', window.location.pathname + window.location.search + '#appstudio-video');

            var page = document.createElement('section');
            page.setAttribute('role', 'dialog');
            page.setAttribute('aria-modal', 'true');
            page.setAttribute('aria-label', title);
            page.style.cssText = 'position:fixed;inset:0;z-index:2147483647;display:flex;flex-direction:column;background:#05070b;color:#fff;padding:env(safe-area-inset-top) 0 env(safe-area-inset-bottom);';

            var header = document.createElement('header');
            header.style.cssText = 'height:56px;min-height:56px;display:flex;align-items:center;gap:12px;padding:0 16px;background:#111827;border-bottom:1px solid #263244;';
            var back = document.createElement('button');
            back.type = 'button';
            back.textContent = '‹';
            back.setAttribute('aria-label', 'بازگشت');
            back.style.cssText = 'width:42px;height:42px;border:0;border-radius:12px;background:#263244;color:#fff;font-size:30px;line-height:1;cursor:pointer;';
            back.addEventListener('click', function () { closeMediaPage(false); });
            var heading = document.createElement('div');
            heading.textContent = title;
            heading.style.cssText = 'font:16px Tahoma,Arial,sans-serif;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;flex:1;';
            header.appendChild(back);
            header.appendChild(heading);

            var video = document.createElement('video');
            video.controls = true;
            video.autoplay = true;
            video.playsInline = true;
            video.preload = 'auto';
            video.style.cssText = 'display:block;width:100%;height:100%;min-height:0;flex:1;object-fit:contain;background:#000;';
            var status = document.createElement('div');
            status.textContent = 'برای شروع پخش، دکمهٔ پخش را لمس کنید.';
            status.style.cssText = 'display:none;padding:12px 16px;text-align:center;color:#e5e7eb;font:13px Tahoma,Arial,sans-serif;';
            video.addEventListener('error', function () {
              status.textContent = 'پخش این فایل ممکن نشد. فرمت ویدیو را بررسی کنید.';
              status.style.display = 'block';
            });

            page.appendChild(header);
            page.appendChild(video);
            page.appendChild(status);
            document.body.appendChild(page);
            mediaPage = page;
            activeVideo = video;
            var resolvedSource;
            try {
              resolvedSource = new URL(src, document.baseURI).toString();
            } catch (e) {
              status.textContent = 'مسیر فایل ویدیو معتبر نیست.';
              status.style.display = 'block';
              return;
            }
            video.addEventListener('canplay', function () { status.style.display = 'none'; }, { once: true });
            video.addEventListener('loadedmetadata', function () { status.style.display = 'none'; }, { once: true });
            video.addEventListener('error', function () {
              var mediaError = video.error;
              var code = mediaError ? mediaError.code : 'unknown';
              var message = mediaError && mediaError.message ? mediaError.message : 'بدون توضیح از WebView';
              var details = 'کد=' + code +
                '، networkState=' + video.networkState +
                '، readyState=' + video.readyState +
                '، duration=' + (Number.isFinite(video.duration) ? video.duration : 'نامشخص') +
                '، نوع=' + (video.currentSrc ? video.currentSrc.split('.').pop().split(/[?#]/)[0] : 'نامشخص') +
                '، پیام=' + message;
              status.textContent = 'پخش ویدیو ناموفق بود. ' + details + '. مسیر: ' + resolvedSource;
              status.style.display = 'block';
            });
            ['loadstart', 'loadedmetadata', 'loadeddata', 'canplay', 'stalled', 'suspend', 'abort'].forEach(function (eventName) {
              video.addEventListener(eventName, function () {
                console.info('AppStudio video ' + eventName +
                  ' networkState=' + video.networkState +
                  ' readyState=' + video.readyState +
                  ' currentSrc=' + video.currentSrc);
              });
            });
            video.src = resolvedSource;
            video.load();
            var playback = video.play();
            if (playback && typeof playback.catch === 'function') {
              playback.catch(function () { status.style.display = 'block'; });
            }
          };
        })();
        </script>
    """.trimIndent()

    private fun String.escapeMenuHtml(): String = replace("&", "&amp;")
        .replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&#39;")
}
