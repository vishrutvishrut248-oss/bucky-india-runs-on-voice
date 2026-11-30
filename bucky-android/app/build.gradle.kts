plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("io.github.takahirom.roborazzi")
}

android {
    namespace = "com.bucky.companion"

    // A release keystore (not the debug one: Play Protect flags "Android Debug" builds).
    signingConfigs {
        create("release") {
            storeFile = file(System.getenv("BUCKY_KEYSTORE") ?: "/home/user/keys/bucky-release.jks")
            storePassword = System.getenv("BUCKY_STOREPASS") ?: "bucky2026"
            keyAlias = System.getenv("BUCKY_KEYALIAS") ?: "bucky"
            keyPassword = System.getenv("BUCKY_KEYPASS") ?: "bucky2026"
        }
    }
    compileSdk = 34

    defaultConfig {
        applicationId = "com.bucky.companion"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        // The circle server new accounts join automatically (Instagram-style: name + username, nothing else). Change it in gradle.properties (bucky.server / bucky.signupCode).
        val server = (project.findProperty("bucky.server") as String?) ?: ""
        val signupCode = (project.findProperty("bucky.signupCode") as String?) ?: ""
        buildConfigField("String", "DEFAULT_SERVER", "\"" + server.trim() + "\"")
        buildConfigField("String", "DEFAULT_SIGNUP_CODE", "\"" + signupCode.trim().replace("\"", "") + "\"")        // the phones people have: x86 is for emulators and doubles the Vosk libraries
    }

    buildTypes {
        debug { isMinifyEnabled = false; isDebuggable = false }
        release {
            // Signed with the release keystore and NOT minified: Play Protect's "unknown app" prompt comes from
            // debug signing + missing verifiable provenance. Same code, clean signature, nothing stripped.
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            isDebuggable = false
        }
    }

    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    // Kotlin 2.x: the compiler options DSL (kotlinOptions was removed)
    kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
    packaging { resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/INDEX.LIST", "/META-INF/DEPENDENCIES") }
    testOptions {
        unitTests {
            isReturnDefaultValues = true
            isIncludeAndroidResources = true                                     // Robolectric reads the app's real resources and manifest
            all {
                it.maxHeapSize = "1100m"
                it.systemProperties["robolectric.pixelCopyRenderMode"] = "hardware"
                it.systemProperty("bucky.shots", rootProject.file("../docs/ui").absolutePath)          // where the screenshots of the screens are written
            }
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.alphacephei:vosk-android:0.3.47")                    // the wake word: a small recogniser with a grammar of a few words
    implementation("net.java.dev.jna:jna:5.13.0@aar")                        // Vosk's native bridge
    implementation(platform("com.google.firebase:firebase-bom:33.1.2"))
    implementation("com.google.firebase:firebase-messaging")                 // push: set up at run time from the person's own Firebase project (no google-services.json)

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("org.robolectric:robolectric:4.13")                   // the real Android framework on the JVM
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.20.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.20.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-junit-rule:1.20.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
