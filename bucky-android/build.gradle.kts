plugins {
    id("com.android.application") version "8.13.2" apply false
    id("org.jetbrains.kotlin.android") version "2.4.20" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.20" apply false    // the Compose compiler ships with Kotlin 2.x
    id("io.github.takahirom.roborazzi") version "1.20.0" apply false                  // screenshots of the real screens on the JVM, no phone or emulator (docs/real-build.md, "The screens")
}
