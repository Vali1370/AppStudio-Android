package com.htmltoapk.converter

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.apksig.ApkVerifier
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.ZipFile

@RunWith(AndroidJUnit4::class)
class HtmlToApkDeviceSmokeTest {
 @Test fun convertsHtmlIntoSignedInstallableApk() {
  val context=InstrumentationRegistry.getInstrumentation().targetContext
  val project=File(context.cacheDir,"smoke-html").apply { deleteRecursively(); mkdirs() }
  File(project,"index.html").writeText(
   """<!doctype html><html><head><meta charset="utf-8"><title>Smoke</title></head><body><h1>HTML to APK works</h1></body></html>"""
  )
  val output=File(context.filesDir,"html-to-apk-smoke.apk")
  output.delete()
  LocalApkBuilder(context).build(project,output)
  assertTrue("Generated APK missing",output.isFile && output.length()>0)
  val verification=ApkVerifier.Builder(output).build().verify()
  assertTrue("APK signature verification failed: ${verification.errors}",verification.isVerified)
  ZipFile(output).use { zip ->
   assertTrue("Injected HTML asset missing",zip.getEntry("assets/index.html")!=null)
  }
 }
}
