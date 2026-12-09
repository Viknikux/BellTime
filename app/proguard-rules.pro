# Room entities, DAOs, repositories, models
-keep class com.viknikux.belltime.data.** { *; }
-dontwarn com.viknikux.belltime.data.**

# Room Database
-keep class * extends androidx.room.RoomDatabase

# Kotlinx Serialization
-keepattributes *Annotation*,ElementValueAttribute
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
    @kotlinx.serialization.Serializable <fields>;
}
-keepclassmembers class * {
    *** Companion;
}
-keepclassmembers class * {
    *** serializer(...);
}
-keep class kotlinx.serialization.** { *; }

# Jetpack Glance
-keep class androidx.glance.** { *; }
-keepclassmembers class * extends androidx.glance.appwidget.GlanceAppWidget { *; }
-keepclassmembers class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { *; }

# Coroutines
-keepclassmembers class kotlinx.coroutines.** { *; }
-keep class kotlinx.coroutines.** { *; }
-dontwarn kotlinx.coroutines.**

# Retrofit / Moshi (if used)
-keep class retrofit2.** { *; }
-keep class com.squareup.moshi.** { *; }
-keepattributes Signature, InnerClasses, EnclosingMethod
