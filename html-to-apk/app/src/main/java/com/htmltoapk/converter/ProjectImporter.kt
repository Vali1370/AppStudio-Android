package com.htmltoapk.converter
import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream
object ProjectImporter{
 fun import(context:Context,uri:Uri,target:File){
  val name=context.contentResolver.query(uri,arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),null,null,null)?.use{if(it.moveToFirst())it.getString(0)else null}?: "index.html"
  if(name.endsWith(".zip",true)){
   var total=0L;val seen=HashSet<String>()
   context.contentResolver.openInputStream(uri)?.use{raw->ZipInputStream(raw).use{zip->
    while(true){val e=zip.nextEntry?:break;val p=e.name.replace('\\\\','/')
     require(!p.startsWith("/")&&p.split('/').none{it==".."||it.isBlank()}){"مسیر ZIP نامعتبر است"}
     if(e.isDirectory)continue
     require(seen.add(p)){"فایل تکراری: $p"}
     val out=File(target,p);require(out.canonicalPath.startsWith(target.canonicalPath+File.separator)){"مسیر خارج از پروژه"}
     out.parentFile?.mkdirs();var size=0L
     FileOutputStream(out).use{s->val b=ByteArray(8192);while(true){val n=zip.read(b);if(n<0)break;size+=n;total+=n;require(size<=40L*1024*1024&&total<=150L*1024*1024){"حجم ZIP بیش از حد مجاز"};s.write(b,0,n)}}
    }
   }}?:error("فایل قابل خواندن نیست")
  }else{
   require(name.endsWith(".html",true)||name.endsWith(".htm",true)){"فقط HTML یا ZIP پشتیبانی می‌شود"}
   context.contentResolver.openInputStream(uri)?.use{input->FileOutputStream(File(target,"index.html")).use{out->val b=ByteArray(8192);var total=0L;while(true){val n=input.read(b);if(n<0)break;total+=n;require(total<=40L*1024*1024){"HTML خیلی بزرگ است"};out.write(b,0,n)}}}?:error("فایل قابل خواندن نیست")
  }
  if(!File(target,"index.html").exists()){
   val html=target.walkTopDown().firstOrNull{it.isFile&&it.name.equals("index.html",true)}?:target.walkTopDown().firstOrNull{it.isFile&&it.extension.equals("html",true)}
   require(html!=null){"در ZIP فایل HTML پیدا نشد"}
   if(html!!.parentFile!=target||html.name!="index.html")html.copyTo(File(target,"index.html"),overwrite=true)
  }
 }
}
