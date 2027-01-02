# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.rk3326.carlauncher.**$$serializer { *; }
-keepclassmembers class com.rk3326.carlauncher.** {
    *** Companion;
}
-keepclasseswithmembers class com.rk3326.carlauncher.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep DTO packages
-keep class com.rk3326.carlauncher.core.yandex.dto.** { *; }
-keep class com.rk3326.carlauncher.core.lyrics.dto.** { *; }
-keep class com.rk3326.carlauncher.core.navigation.** { *; }
-keep class com.rk3326.carlauncher.core.weather.** { *; }
-keep class com.rk3326.carlauncher.core.radio.** { *; }

# MapLibre Native SDK & GeoJSON
-keep class org.maplibre.** { *; }
-keep class org.maplibre.geojson.** { *; }
-dontwarn org.maplibre.**
-dontwarn org.xmlpull.v1.**

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Media3
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Palette
-keep class androidx.palette.** { *; }

# Remote Phone Setup DTOs & ZXing QR
-keep class com.rk3326.carlauncher.core.remote.** { *; }
-keep class com.rk3326.carlauncher.core.video.** { *; }
-dontwarn com.google.zxing.**
