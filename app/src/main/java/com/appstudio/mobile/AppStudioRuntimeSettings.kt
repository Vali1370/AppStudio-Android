package com.appstudio.mobile

/** Project-specific runtime settings shared by preview and exported web apps. */
internal object AppStudioRuntimeSettings {
    private const val START_MARKER = "<!--APPSTUDIO_SETTINGS_START-->"
    private const val END_MARKER = "<!--APPSTUDIO_SETTINGS_END-->"

    fun inject(html: String, settings: StudioAppSettings, settingsKey: String = "app"): String {
        val clean = html.replace(Regex("(?s)" + Regex.escape(START_MARKER) + ".*?" + Regex.escape(END_MARKER)), "")
        val script = START_MARKER + runtimeScript(settings, settingsKey) + END_MARKER
        val bodyEnd = clean.lastIndexOf("</body>", ignoreCase = true)
        return if (bodyEnd >= 0) clean.substring(0, bodyEnd) + script + clean.substring(bodyEnd) else clean + script
    }

    /** Encodes a Kotlin string as a JSON string value without Android dependencies. */
    private fun jsonString(value: String): String = buildString {
        append('"')
        value.forEach { character ->
            when (character) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (character.code < 0x20) {
                    append("\\u")
                    append(character.code.toString(16).padStart(4, '0'))
                } else {
                    append(character)
                }
            }
        }
        append('"')
    }

    fun runtimeScript(settings: StudioAppSettings, settingsKey: String = "app"): String {
        val musicPath = if (ProjectAssets.isStoredAsset(settings.backgroundMusicRef)) {
            ProjectAssets.relativePath(settings.backgroundMusicRef)
        } else ""
        // Keep runtime JSON generation independent of Android org.json stubs so
        // this pure string-generation path is testable on the local JVM.
        val backgroundPath = if (ProjectAssets.isStoredAsset(settings.backgroundImageRef)) ProjectAssets.relativePath(settings.backgroundImageRef) else ""
        val config = """{"darkMode":${settings.darkMode},"fontScale":${settings.fontScale.coerceIn(0.8f, 1.4f).toDouble()},"appSoundEnabled":${settings.appSoundEnabled},"musicSrc":${jsonString(musicPath)},"musicEnabled":${settings.backgroundMusicEnabled && musicPath.isNotBlank()},"musicLoop":${settings.backgroundMusicLoop},"musicVolume":${settings.backgroundMusicVolume.coerceIn(0f, 1f).toDouble()},"showSettingsButton":${settings.showSettingsButton},"settingsKey":${jsonString(settingsKey)},"backgroundImage":${jsonString(backgroundPath)},"backgroundFit":${jsonString(settings.backgroundImageFit)},"buttonShape":${jsonString(settings.buttonShape)},"buttonEffect":${jsonString(settings.buttonEffect)},"buttonRadius":${settings.buttonRadius.coerceIn(0,48)},"buttonDepth":${settings.buttonDepth.coerceIn(0,16)},"buttonShadow":${settings.buttonShadowIntensity.coerceIn(0f,1f).toDouble()},"buttonLightAngle":${settings.buttonLightAngle.coerceIn(0,360)},"buttonGradient":${settings.buttonGradientEnabled},"buttonBorderWidth":${settings.buttonBorderWidth.coerceIn(0,8)},"buttonAnimation":${settings.buttonAnimationEnabled},"reduceEffects":${settings.reduceVisualEffects},"buttonFillColor":${jsonString(settings.buttonFillColor)},"buttonTextColor":${jsonString(settings.buttonTextColor)},"buttonBorderColor":${jsonString(settings.buttonBorderColor)}}"""


        return """
<script>
(function () {
  'use strict';
  if (window.__appStudioSettingsRuntime) return;
  window.__appStudioSettingsRuntime = true;
  var defaults = $config;
  var storageKey = 'appstudio-user-settings-v1:' + String(defaults.settingsKey || 'app');
  var saved = {};
  try { saved = JSON.parse(localStorage.getItem(storageKey) || '{}') || {}; } catch (e) {}
  var state = {
    darkMode: typeof saved.darkMode === 'boolean' ? saved.darkMode : defaults.darkMode,
    fontScale: Number.isFinite(Number(saved.fontScale)) ? Math.max(0.8, Math.min(1.4, Number(saved.fontScale))) : defaults.fontScale,
    appSoundEnabled: typeof saved.appSoundEnabled === 'boolean' ? saved.appSoundEnabled : defaults.appSoundEnabled,
    musicEnabled: typeof saved.musicEnabled === 'boolean' ? saved.musicEnabled : defaults.musicEnabled,
    musicLoop: typeof saved.musicLoop === 'boolean' ? saved.musicLoop : defaults.musicLoop,
    musicVolume: Number.isFinite(Number(saved.musicVolume)) ? Math.max(0, Math.min(1, Number(saved.musicVolume))) : defaults.musicVolume
  };
  function persist() { try { localStorage.setItem(storageKey, JSON.stringify(state)); } catch (e) {} }
  function applyAppearance() {
    document.documentElement.style.fontSize = (16 * state.fontScale) + 'px';
    if (defaults.backgroundImage) {
      document.body.style.backgroundImage = 'url("' + defaults.backgroundImage.replace(/["\\\\]/g, '') + '")';
      document.body.style.backgroundSize = defaults.backgroundFit === 'fill' ? '100% 100%' : defaults.backgroundFit;
      document.body.style.backgroundPosition = 'center';
      document.body.style.backgroundRepeat = defaults.backgroundFit === 'contain' ? 'no-repeat' : 'no-repeat';
      document.body.style.backgroundAttachment = 'fixed';
    }
    var shape = defaults.buttonShape || 'rounded', effect = defaults.reduceEffects ? 'flat' : (defaults.buttonEffect || 'raised');
    var radius = shape === 'pill' ? '999px' : shape === 'circle' ? '50%' : shape === 'rectangle' ? '0px' : defaults.buttonRadius + 'px';
    var depth = defaults.reduceEffects ? 0 : defaults.buttonDepth;
    var shadow = defaults.reduceEffects ? 0 : defaults.buttonShadow;
    var angle = Number.isFinite(Number(defaults.buttonLightAngle)) ? Number(defaults.buttonLightAngle) : 135;
    var buttonCss = document.getElementById('appstudio-button-style');
    if (!buttonCss) { buttonCss = document.createElement('style'); buttonCss.id = 'appstudio-button-style'; document.head.appendChild(buttonCss); }
    var shadowCss = effect === 'neumorphic'
      ? 'box-shadow:' + depth + 'px ' + depth + 'px ' + (depth * 2) + 'px rgba(15,23,42,' + shadow + '),-' + depth + 'px -' + depth + 'px ' + (depth * 2) + 'px rgba(255,255,255,' + shadow + ');'
      : effect === 'flat' ? 'box-shadow:none;' : 'box-shadow:' + (-Math.cos(angle * Math.PI / 180) * depth).toFixed(1) + 'px ' + (Math.sin(angle * Math.PI / 180) * depth).toFixed(1) + 'px ' + (depth * 2) + 'px rgba(15,23,42,' + shadow + ');';
    var gradientCss = defaults.buttonGradient && effect === 'glossy'
      ? 'background-image:linear-gradient(' + angle + 'deg,rgba(255,255,255,.42) 0%,rgba(255,255,255,.12) 34%,transparent 52%,rgba(0,0,0,.14) 100%);background-blend-mode:screen;'
      : '';
    var pressedShadow = effect === 'flat' ? 'box-shadow:none;' : 'box-shadow:inset 0 2px ' + Math.max(2, depth) + 'px rgba(15,23,42,' + Math.max(.12, shadow) + ');';
    var targetButtons = 'body button:not(#appstudio-settings-open):not(#appstudio-settings-close):not(#appstudio-settings-reset):not(#appstudio-theme-toggle):not(#appstudio-music-toggle),body .button,body .appstudio-button';
    buttonCss.textContent = targetButtons + '{box-sizing:border-box;border-radius:' + radius + ';background-color:' + (defaults.buttonFillColor || '#3267E8') + ';color:' + (defaults.buttonTextColor || '#FFFFFF') + ';border-color:' + (defaults.buttonBorderColor || '#7894C8') + ';border-style:solid;border-width:' + (defaults.buttonBorderWidth || 0) + 'px;' + shadowCss + gradientCss + 'transition:' + (defaults.buttonAnimation && !defaults.reduceEffects ? 'transform .14s ease,box-shadow .14s ease,filter .14s ease' : 'none') + ';}' +
      targetButtons + ':active{' + pressedShadow + 'transform:' + (defaults.buttonAnimation && !defaults.reduceEffects ? 'translateY(' + Math.max(1,Math.round(depth / 2)) + 'px)' : 'none') + ';filter:brightness(.94);}' +
      targetButtons + ':disabled{opacity:.55;filter:grayscale(.25);box-shadow:none;cursor:not-allowed;}' +
      '@media (prefers-reduced-motion:reduce){' + targetButtons + '{transition:none!important;}}';

    document.body.style.zoom = String(state.fontScale);
    document.body.style.backgroundColor = state.darkMode ? '#101827' : '';
    document.body.style.color = state.darkMode ? '#e5e7eb' : '';
    Array.prototype.forEach.call(document.querySelectorAll('main,.card,.appstudio-menu-group,.appstudio-button-submenu'), function (el) {
      el.style.backgroundColor = state.darkMode ? '#182235' : '';
      el.style.color = state.darkMode ? '#e5e7eb' : '';
      el.style.borderColor = state.darkMode ? '#334155' : '';
    });
    Array.prototype.forEach.call(document.querySelectorAll('audio,video'), function (el) { el.muted = !state.appSoundEnabled; });
  }
  var music = null, resumeAfterMedia = false;
  if (defaults.musicSrc) {
    music = new Audio(defaults.musicSrc);
    music.loop = state.musicLoop;
    music.volume = state.musicVolume;
    music.preload = 'auto';
  }
  function stopMusic() { if (music) music.pause(); }
  function startMusic() {
    if (!music || !state.musicEnabled || document.hidden) return;
    music.loop = state.musicLoop; music.volume = state.musicVolume;
    var result = music.play(); if (result && result.catch) result.catch(function () {});
  }
  var panel = document.createElement('section');
  panel.id = 'appstudio-settings-panel'; panel.hidden = true;
  panel.setAttribute('role', 'dialog'); panel.setAttribute('aria-label', 'تنظیمات برنامه');
  panel.style.cssText = 'position:fixed;z-index:2147483000;inset:auto 14px 14px 14px;max-width:420px;margin-left:auto;padding:16px;border:1px solid #cbd5e1;border-radius:18px;background:#fff;color:#172033;box-shadow:0 12px 40px #0003;font:14px Tahoma,Arial,sans-serif;direction:rtl;max-height:75vh;overflow:auto';
  panel.innerHTML = '<div style="display:flex;align-items:center;justify-content:space-between;gap:8px;margin-bottom:12px"><strong>تنظیمات برنامه</strong><button type="button" id="appstudio-settings-close">✕</button></div>' +
    '<div style="display:grid;gap:12px"><button type="button" id="appstudio-theme-toggle">حالت تاریک</button>' +
    '<label>اندازه نوشته <strong id="appstudio-font-value"></strong><input id="appstudio-font-size" type="range" min="80" max="140" step="5" style="width:100%"></label>' +
    '<label style="display:flex;gap:8px;align-items:center"><input id="appstudio-sound-toggle" type="checkbox"> صدای برنامه فعال باشد</label>' +
    (music ? '<button type="button" id="appstudio-music-toggle"></button><label>بلندی موسیقی<input id="appstudio-music-volume" type="range" min="0" max="1" step="0.05" style="width:100%"></label><label style="display:flex;gap:8px;align-items:center"><input id="appstudio-music-loop" type="checkbox"> تکرار خودکار موسیقی</label>' : '') +
    '<p style="margin:0;color:#64748b;font-size:12px">تنظیمات روی همین دستگاه ذخیره می‌شوند.</p><button type="button" id="appstudio-settings-reset">بازنشانی تنظیمات</button></div>';
  document.body.appendChild(panel);
  var openButton = null;
  if (defaults.showSettingsButton) {
    openButton = document.createElement('button'); openButton.type = 'button'; openButton.id = 'appstudio-settings-open';
    openButton.textContent = '⚙'; openButton.setAttribute('aria-label', 'تنظیمات برنامه');
    openButton.style.cssText = 'position:fixed;z-index:2147482999;right:14px;bottom:14px;width:48px;height:48px;border-radius:50%;padding:0;font-size:22px;box-shadow:0 5px 18px #0003';
    document.body.appendChild(openButton);
  }
  var $ = function (id) { return document.getElementById(id); };
  function updateUi() {
    applyAppearance(); persist();
    $('appstudio-theme-toggle').textContent = state.darkMode ? 'حالت روشن' : 'حالت تاریک';
    $('appstudio-font-size').value = String(Math.round(state.fontScale * 100));
    $('appstudio-font-value').textContent = Math.round(state.fontScale * 100) + '%';
    $('appstudio-sound-toggle').checked = state.appSoundEnabled;
    if ($('appstudio-music-toggle')) $('appstudio-music-toggle').textContent = state.musicEnabled ? 'موسیقی زمینه: روشن' : 'موسیقی زمینه: خاموش';
    if ($('appstudio-music-volume')) $('appstudio-music-volume').value = String(state.musicVolume);
    if ($('appstudio-music-loop')) $('appstudio-music-loop').checked = state.musicLoop;
    if (music) { music.loop = state.musicLoop; music.volume = state.musicVolume; if (state.musicEnabled) startMusic(); else stopMusic(); }
  }
  if (openButton) openButton.addEventListener('click', function () { panel.hidden = !panel.hidden; });
  $('appstudio-settings-close').addEventListener('click', function () { panel.hidden = true; });
  $('appstudio-theme-toggle').addEventListener('click', function () { state.darkMode = !state.darkMode; updateUi(); });
  $('appstudio-font-size').addEventListener('input', function (e) { state.fontScale = Number(e.target.value) / 100; updateUi(); });
  $('appstudio-sound-toggle').addEventListener('change', function (e) { state.appSoundEnabled = e.target.checked; updateUi(); });
  if ($('appstudio-music-toggle')) $('appstudio-music-toggle').addEventListener('click', function () { state.musicEnabled = !state.musicEnabled; updateUi(); });
  if ($('appstudio-music-volume')) $('appstudio-music-volume').addEventListener('input', function (e) { state.musicVolume = Number(e.target.value); updateUi(); });
  if ($('appstudio-music-loop')) $('appstudio-music-loop').addEventListener('change', function (e) { state.musicLoop = e.target.checked; updateUi(); });
  $('appstudio-settings-reset').addEventListener('click', function () {
    state = { darkMode: defaults.darkMode, fontScale: defaults.fontScale, appSoundEnabled: defaults.appSoundEnabled, musicEnabled: defaults.musicEnabled, musicLoop: defaults.musicLoop, musicVolume: defaults.musicVolume };
    updateUi();
  });
  updateUi();
  var firstGesture = false;
  function firstUserGesture() { if (!firstGesture) { firstGesture = true; startMusic(); } }
  document.addEventListener('pointerdown', firstUserGesture, { once: true, passive: true });
  document.addEventListener('keydown', firstUserGesture, { once: true });
  if (window.MutationObserver) {
    new MutationObserver(function (records) {
      records.forEach(function (record) {
        Array.prototype.forEach.call(record.addedNodes || [], function (node) {
          if (node.nodeType !== 1) return;
          if (node.matches && node.matches('audio,video')) node.muted = !state.appSoundEnabled;
          if (node.querySelectorAll) Array.prototype.forEach.call(node.querySelectorAll('audio,video'), function (el) { el.muted = !state.appSoundEnabled; });
        });
      });
    }).observe(document.documentElement, { childList: true, subtree: true });
  }
  document.addEventListener('visibilitychange', function () { if (document.hidden) stopMusic(); else startMusic(); });
  window.addEventListener('appstudio:media-open', function () { resumeAfterMedia = !!(music && !music.paused); stopMusic(); });
  window.addEventListener('appstudio:media-closed', function () { if (resumeAfterMedia && !document.hidden && state.musicEnabled) startMusic(); resumeAfterMedia = false; });
  window.AppStudioSettings = { get: function () { return Object.assign({}, state); }, set: function (patch) { Object.keys(patch || {}).forEach(function (key) { if (key in state) state[key] = patch[key]; }); updateUi(); } };
})();
</script>
""".trimIndent()
    }
}
