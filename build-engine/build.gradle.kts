plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.vibe.build.engine"
    compileSdk = 35

    defaultConfig {
        minSdk = 29
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    kotlinOptions {
        jvmTarget = "11"
    }
}

// VibeApp's legacy sdklib 25.3.0 brings com.intellij:annotations:12.0,
// while manifest-merger already supplies org.jetbrains:annotations:23.0.0.
// Both jars contain the same annotation classes and break Android duplicate-class checks.
configurations.configureEach {
    exclude(group = "com.intellij", module = "annotations")
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation(project(":build-tools:common"))
    implementation(project(":build-tools:build-logic"))
    implementation(project(":build-tools:javac"))
    implementation(project(":build-tools:logging"))
    implementation("com.android.tools.build:apksig:8.7.3")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
}
