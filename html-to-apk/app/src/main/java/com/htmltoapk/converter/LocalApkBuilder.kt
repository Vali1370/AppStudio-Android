package com.htmltoapk.converter
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import java.io.File
import java.io.FileOutputStream
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class LocalApkBuilder(private val context:Context){
 fun build(project:File,output:File){
  require(File(project,"index.html").isFile){"index.html وجود ندارد"}
  val base=File(context.cacheDir,"base-shell.apk")
  context.assets.open("base-shell.apk").use{i->base.outputStream().use{i.copyTo(it)}}
  val unsigned=File(context.cacheDir,"unsigned-html-app.apk")
  val staged=File(output.parentFile ?: context.cacheDir, output.name+".partial")
  try {
   output.parentFile?.mkdirs()
   unsigned.delete();staged.delete()
   inject(base,project,unsigned)
   sign(unsigned,staged)
   val verification=ApkVerifier.Builder(staged).build().verify()
   require(verification.isVerified){"امضای APK معتبر نیست: ${verification.errors.joinToString()}"}
   if(output.exists()) require(output.delete()){"فایل خروجی قبلی قابل جایگزینی نیست"}
   require(staged.renameTo(output)){"انتقال APK نهایی ناموفق بود"}
  } finally { unsigned.delete();staged.delete();base.delete() }
 }
 private fun inject(base:File,project:File,out:File){
  ZipInputStream(base.inputStream()).use{input->ZipOutputStream(FileOutputStream(out)).use{zip->
   val b=ByteArray(16384);var expanded=0L
   while(true){val e=input.nextEntry?:break;if(e.name.startsWith("assets/")||e.name.startsWith("META-INF/"))continue
    zip.putNextEntry(ZipEntry(e.name).apply{time=0L})
    while(true){val n=input.read(b);if(n<0)break;expanded+=n;require(expanded<=300L*1024*1024){"Base APK بیش از حد بزرگ است"};zip.write(b,0,n)}
    zip.closeEntry()
   }
   project.walkTopDown().filter{it.isFile}.forEach{f->val rel=f.relativeTo(project).invariantSeparatorsPath
    require(!rel.startsWith("../")&&!rel.contains("/../")){"مسیر فایل نامعتبر"}
    zip.putNextEntry(ZipEntry("assets/$rel").apply{time=0L});f.inputStream().use{it.copyTo(zip)};zip.closeEntry()
   }
  }}
 }
 private fun sign(input:File,output:File){
  val alias="html-to-apk-local-signing-v1";val ks=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
  if(!ks.containsAlias(alias)){
   val gen=KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA,"AndroidKeyStore")
   gen.initialize(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_SIGN).setKeySize(2048).setDigests(KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA512).setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1).build())
   gen.generateKeyPair()
  }
  val key=ks.getKey(alias,null) as PrivateKey
  val certs=ks.getCertificateChain(alias).map{it as X509Certificate}
  ApkSigner.Builder(listOf(ApkSigner.SignerConfig.Builder("HTML Converter",key,certs).build()))
   .setInputApk(input).setOutputApk(output).setV1SigningEnabled(true).setV2SigningEnabled(true).setV3SigningEnabled(true).build().sign()
  require(output.length()>0){"APK خروجی خالی است"}
 }
}
