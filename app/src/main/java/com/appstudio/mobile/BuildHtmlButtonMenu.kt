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

        if (extension in setOf("jpg", "jpeg", "png", "webp", "gif")) {
            val onclick = if (cleanConfirmation.isBlank()) {
                "window.appStudioOpenImage(this)"
            } else {
                "if(window.confirm('$cleanConfirmation')){window.appStudioOpenImage(this)}"
            }
            return """
                <button type="button" class="appstudio-image-page-trigger" id="image-menu-$safeId"
                    data-media-src="$safePath" data-media-title="$safeName"
                    onclick="$onclick"
                    style="$style;border:0;cursor:pointer;display:block;width:100%;min-height:50px">
                    $buttonText
                </button>
            """.trimIndent()
        }

        if (extension in setOf("mp3", "m4a", "wav", "ogg")) {
            val onclick = if (cleanConfirmation.isBlank()) {
                "window.appStudioOpenAudio(this)"
            } else {
                "if(window.confirm('$cleanConfirmation')){window.appStudioOpenAudio(this)}"
            }
            return """
                <button type="button" class="appstudio-audio-page-trigger" id="audio-menu-$safeId"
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

        val summaryClickHandler = if (cleanConfirmation.isBlank()) {
            ""
        } else {
            "if(!window.confirm('$cleanConfirmation'))return false;"
        }
        val viewer = when (extension) {
            "jpg", "jpeg", "png", "webp", "gif" ->
                """<img src="$safePath" alt="$safeName" loading="eager" decoding="async" style="display:block;width:auto;max-width:100%;max-height:65vh;height:auto;object-fit:contain;margin:12px auto;border-radius:10px" onerror="this.insertAdjacentHTML('afterend','<p style=&quot;text-align:center;color:#b91c1c&quot;>بارگذاری تصویر ناموفق بود.</p>')">"""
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
          var activeAudio = null;
          var activeImage = null;

          function closeMediaPage(fromBrowserBack) {
            if (!mediaPage) return;
            var oldPage = mediaPage;
            mediaPage = null;
            if (activeVideo) {
              try { activeVideo.pause(); activeVideo.removeAttribute('src'); activeVideo.load(); } catch (e) {}
              activeVideo = null;
            }
            if (activeAudio) {
              try { activeAudio.pause(); activeAudio.removeAttribute('src'); activeAudio.load(); } catch (e) {}
              activeAudio = null;
            }
            if (activeImage) {
              try { activeImage.removeAttribute('src'); } catch (e) {}
              activeImage = null;
            }
            oldPage.remove();
            window.dispatchEvent(new Event('appstudio:media-closed'));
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

            window.dispatchEvent(new Event('appstudio:media-open'));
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

          function openDedicatedMediaPage(trigger, kind) {
            if (!trigger) return;
            var src = trigger.getAttribute('data-media-src');
            var title = trigger.getAttribute('data-media-title') || (kind === 'image' ? 'نمایش تصویر' : 'پخش موسیقی');
            if (!src) return;
            if (mediaPage) closeMediaPage(true);
            window.dispatchEvent(new Event('appstudio:media-open'));
            window.history.pushState({ appStudioMediaPage: true, appStudioMediaKind: kind }, '', window.location.pathname + window.location.search + '#appstudio-' + kind);

            var page = document.createElement('section');
            page.setAttribute('role', 'dialog');
            page.setAttribute('aria-modal', 'true');
            page.setAttribute('aria-label', title);
            page.style.cssText = 'position:fixed;inset:0;z-index:2147483647;display:flex;flex-direction:column;background:#05070b;color:#fff;padding:env(safe-area-inset-top) 0 env(safe-area-inset-bottom);';

            var header = document.createElement('header');
            header.style.cssText = 'height:56px;min-height:56px;display:flex;align-items:center;gap:12px;padding:0 16px;background:#111827;border-bottom:1px solid #263244;direction:rtl;';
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

            var status = document.createElement('div');
            status.textContent = 'در حال بارگذاری…';
            status.style.cssText = 'padding:12px 16px;text-align:center;color:#e5e7eb;font:13px Tahoma,Arial,sans-serif;';
            page.appendChild(header);

            if (kind === 'image') {
              var image = document.createElement('img');
              image.alt = title;
              image.style.cssText = 'display:block;width:100%;height:100%;min-height:0;flex:1;object-fit:contain;background:#000;';
              image.addEventListener('load', function () { status.style.display = 'none'; });
              image.addEventListener('error', function () {
                status.textContent = 'بارگذاری تصویر ناموفق بود. مسیر فایل یا فرمت آن را بررسی کنید.';
                status.style.display = 'block';
              });
              page.appendChild(image);
              page.appendChild(status);
              activeImage = image;
              mediaPage = page;
              document.body.appendChild(page);
              try {
                image.src = new URL(src, document.baseURI).toString();
              } catch (e) {
                status.textContent = 'مسیر تصویر معتبر نیست.';
              }
              return;
            }

            var audio = document.createElement('audio');
            audio.controls = true;
            audio.autoplay = true;
            audio.preload = 'auto';
            audio.setAttribute('aria-label', title);
            audio.style.cssText = 'display:block;width:calc(100% - 32px);max-width:680px;margin:32px auto 16px;';
            audio.addEventListener('canplay', function () { status.style.display = 'none'; }, { once: true });
            audio.addEventListener('error', function () {
              var code = audio.error ? audio.error.code : 'unknown';
              status.textContent = 'پخش موسیقی ناموفق بود (کد خطا: ' + code + '). فرمت و مسیر فایل را بررسی کنید.';
              status.style.display = 'block';
            });
            var hint = document.createElement('div');
            hint.textContent = 'برای پخش یا مکث از کنترل‌های موسیقی استفاده کنید.';
            hint.style.cssText = 'padding:8px 16px;text-align:center;color:#cbd5e1;font:13px Tahoma,Arial,sans-serif;';
            page.appendChild(audio);
            page.appendChild(status);
            page.appendChild(hint);
            mediaPage = page;
            activeAudio = audio;
            document.body.appendChild(page);
            try {
              audio.src = new URL(src, document.baseURI).toString();
            } catch (e) {
              status.textContent = 'مسیر فایل موسیقی معتبر نیست.';
              return;
            }
            audio.load();
            var playback = audio.play();
            if (playback && typeof playback.catch === 'function') {
              playback.catch(function () {
                status.textContent = 'برای شروع پخش، دکمهٔ پخش را لمس کنید.';
                status.style.display = 'block';
              });
            }
          }

          window.appStudioOpenImage = function (trigger) { openDedicatedMediaPage(trigger, 'image'); };
          window.appStudioOpenAudio = function (trigger) { openDedicatedMediaPage(trigger, 'audio'); };
        })();
        </script>
    """.trimIndent()

    private fun String.escapeMenuHtml(): String = replace("&", "&amp;")
        .replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&#39;")
}
