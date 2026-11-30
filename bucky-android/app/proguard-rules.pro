# Vosk talks to native code through JNA: keep what JNA reaches by reflection
-keep class com.sun.jna.** { *; }
-keep class org.vosk.** { *; }
-dontwarn java.awt.*

