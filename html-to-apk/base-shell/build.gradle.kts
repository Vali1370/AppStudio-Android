plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
 namespace="com.htmltoapk.generated"; compileSdk=35
 defaultConfig { applicationId="com.htmltoapk.generated"; minSdk=26; targetSdk=35; versionCode=1; versionName="1.0" }
 buildTypes { release { isMinifyEnabled=false; signingConfig=signingConfigs.getByName("debug") } }
 lint { checkReleaseBuilds=false }
 compileOptions { sourceCompatibility=JavaVersion.VERSION_17; targetCompatibility=JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget="17" }
}
dependencies { implementation("androidx.webkit:webkit:1.12.1") }
