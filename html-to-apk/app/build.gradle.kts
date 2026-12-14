plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
 namespace="com.htmltoapk.converter"; compileSdk=35
 defaultConfig { applicationId="com.htmltoapk.converter"; minSdk=26; targetSdk=35; versionCode=1; versionName="0.1.0"; testInstrumentationRunner="androidx.test.runner.AndroidJUnitRunner" }
 buildTypes { release { isMinifyEnabled=false } }
 compileOptions { sourceCompatibility=JavaVersion.VERSION_17; targetCompatibility=JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget="17" }
}
val embedBaseShell by tasks.registering(Copy::class){
 dependsOn(":base-shell:assembleRelease")
 from(project(":base-shell").layout.buildDirectory.file("outputs/apk/release/base-shell-release.apk"))
 into(layout.projectDirectory.dir("src/main/assets")); rename { "base-shell.apk" }
}
tasks.named("preBuild").configure { dependsOn(embedBaseShell) }
dependencies {
 implementation("androidx.webkit:webkit:1.12.1")
 implementation("com.android.tools.build:apksig:8.7.3")
 testImplementation("junit:junit:4.13.2")
 androidTestImplementation("androidx.test:runner:1.6.2")
 androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
