# Jetpack Glance & Widget Receivers
-keep class androidx.glance.** { *; }
-keepclassmembers class androidx.glance.** { *; }
-keep class com.viknikux.belltime.widget.** { *; }
-keepclassmembers class com.viknikux.belltime.widget.** { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidget { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { *; }

# Room & Serialization State
-keep class androidx.room.** { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase { *; }
-keep class com.viknikux.belltime.data.entity.** { *; }
-keep class com.viknikux.belltime.data.model.** { *; }
-keepclassmembers class com.viknikux.belltime.data.dao.** { *; }
-keep class com.viknikux.belltime.data.** { *; }
-dontwarn com.viknikux.belltime.data.**

# WorkManager
-keep class androidx.work.** { *; }
-keepclassmembers class androidx.work.** { *; }

# Receivers & Services
-keep class com.viknikux.belltime.receiver.** { *; }
-keepclassmembers class com.viknikux.belltime.receiver.** { *; }
-keep class com.viknikux.belltime.service.** { *; }
-keepclassmembers class com.viknikux.belltime.service.** { *; }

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

# Coroutines
-keepclassmembers class kotlinx.coroutines.** { *; }
-keep class kotlinx.coroutines.** { *; }
-dontwarn kotlinx.coroutines.**

# Retrofit / Moshi (if used)
-keep class retrofit2.** { *; }
-keep class com.squareup.moshi.** { *; }
-keepattributes Signature, InnerClasses, EnclosingMethod
