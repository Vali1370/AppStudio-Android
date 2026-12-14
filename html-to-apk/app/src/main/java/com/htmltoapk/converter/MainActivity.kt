package com.htmltoapk.converter
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebSettings
import android.widget.*
import androidx.webkit.WebViewAssetLoader
import java.io.File
import java.util.concurrent.Executors

class MainActivity:Activity(){
 private val worker=Executors.newSingleThreadExecutor()
 private lateinit var status:TextView
 private lateinit var preview:WebView
 private lateinit var previewLoader:WebViewAssetLoader
 private var project:File?=null
 private var pending:File?=null
 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState)
  previewLoader=WebViewAssetLoader.Builder()
   .addPathHandler("/project/",WebViewAssetLoader.InternalStoragePathHandler(this,File(filesDir,"html-project")))
   .build()
  val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(20,20,20,16);setBackgroundColor(0xFFF3F5F9.toInt())}
  root.addView(TextView(this).apply{text="HTML به APK";textSize=26f;gravity=Gravity.CENTER;setTextColor(0xFF18263D.toInt())},ViewGroup.LayoutParams(-1,60))
  root.addView(button("انتخاب فایل HTML یا ZIP"){choose()})
  root.addView(button("پیش‌نمایش"){showPreview()})
  root.addView(button("ساخت APK و ذخیره"){build()})
  status=TextView(this).apply{text="ابتدا فایل HTML یا ZIP را انتخاب کنید.";textSize=14f;setPadding(4,12,4,12)}
  root.addView(status,ViewGroup.LayoutParams(-1,60))
  preview=WebView(this).apply{
   settings.javaScriptEnabled=true;settings.domStorageEnabled=true
   settings.allowFileAccess=false;settings.allowContentAccess=false
   settings.mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
   webViewClient=object:WebViewClient(){
    override fun shouldInterceptRequest(view:WebView,request:WebResourceRequest)=previewLoader.shouldInterceptRequest(request.url)
    override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest):Boolean {
     val uri=request.url
     return uri.scheme != "https" || uri.host != "appassets.androidplatform.net"
    }
   }
  }
  root.addView(preview,LinearLayout.LayoutParams(-1,0,1f));setContentView(root)
 }
 private fun button(label:String,action:()->Unit)=Button(this).apply{text=label;isAllCaps=false;setOnClickListener{action()}}
 private fun choose(){startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{addCategory(Intent.CATEGORY_OPENABLE);type="*/*";putExtra(Intent.EXTRA_MIME_TYPES,arrayOf("text/html","application/zip","application/x-zip-compressed"))},10)}
 @Deprecated("Deprecated in Android")
 override fun onActivityResult(req:Int,result:Int,data:Intent?){
  super.onActivityResult(req,result,data)
  if(req==10&&result==RESULT_OK){
   val uri=data?.data?:return
   status.text="فایل در حال ورود است..."
   worker.execute{try{val dir=File(filesDir,"html-project").apply{deleteRecursively();mkdirs()};ProjectImporter.import(this,uri,dir);project=dir;runOnUiThread{status.text="پروژه وارد شد؛ تعداد فایل: ${dir.walkTopDown().count{it.isFile}}"}}
    catch(e:Exception){runOnUiThread{status.text="خطا: ${e.message}"}}}
  }else if(req==11&&result==RESULT_OK){
   val uri=data?.data?:return;val apk=pending?:return
   try {
    val destination = contentResolver.openOutputStream(uri)
     ?: error("امکان نوشتن در محل انتخاب‌شده وجود ندارد")
    destination.use { output ->
     apk.inputStream().use { input ->
      val buffer = ByteArray(32 * 1024)
      while (true) {
       val count = input.read(buffer)
       if (count < 0) break
       output.write(buffer, 0, count)
      }
      output.flush()
     }
    }
    status.text = "APK ذخیره شد؛ حجم فایل: ${apk.length()} بایت"
    pending = null
   } catch(e:Exception) {
    status.text = "خطا در ذخیره: ${e.message}"
   }
  }
 }
 private fun showPreview(){if(project==null){status.text="ابتدا فایل را انتخاب کنید.";return};preview.loadUrl("https://appassets.androidplatform.net/project/index.html")}
 private fun build(){
  val dir=project?:run{status.text="ابتدا فایل را انتخاب کنید.";return}
  status.text="در حال بسته‌بندی و امضای محلی APK..."
  worker.execute{try{val out=File(cacheDir,"html-web-app.apk");LocalApkBuilder(this).build(dir,out);pending=out
   runOnUiThread{status.text="ساخت تمام شد؛ محل ذخیره را انتخاب کنید.";startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply{addCategory(Intent.CATEGORY_OPENABLE);type="application/vnd.android.package-archive";putExtra(Intent.EXTRA_TITLE,"html-web-app.apk")},11)}}
   catch(e:Exception){runOnUiThread{status.text="ساخت ناموفق: ${e.message}"}}}
 }
 override fun onDestroy(){worker.shutdown();preview.destroy();super.onDestroy()}
}
