package com.htmltoapk.generated
import android.app.Activity
import android.os.Bundle
import android.webkit.*
import androidx.webkit.WebViewAssetLoader
class MainActivity:Activity(){
 private lateinit var web:WebView
 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState)
  val loader=WebViewAssetLoader.Builder().addPathHandler("/assets/",WebViewAssetLoader.AssetsPathHandler(this)).build()
  web=WebView(this).apply {
   settings.javaScriptEnabled=true; settings.domStorageEnabled=true
   settings.allowFileAccess=false; settings.allowContentAccess=false
   settings.mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
   webViewClient=object:WebViewClient(){
    override fun shouldInterceptRequest(view:WebView,request:WebResourceRequest)=loader.shouldInterceptRequest(request.url)
    override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest):Boolean {
     val uri=request.url
     return uri.scheme != "https" || uri.host != "appassets.androidplatform.net"
    }
   }
   webChromeClient=WebChromeClient()
   loadUrl("https://appassets.androidplatform.net/assets/index.html")
  }
  setContentView(web)
 }
 override fun onDestroy(){ if(::web.isInitialized) web.destroy(); super.onDestroy() }
}
