# ============================================================
# إعدادات عامة
# ============================================================
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ============================================================
# OkHttp
# ============================================================
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**

# ============================================================
# OkHttp / Retrofit
# ============================================================
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-keep class okio.** { *; }

-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn retrofit2.**
-dontwarn javax.annotation.**
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation

# ============================================================
# Kotlin Coroutines
# ============================================================
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
-dontwarn kotlinx.coroutines.**

# ============================================================
# Room Database
# ============================================================
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# ============================================================
# Jetpack Compose
# ============================================================
-dontwarn androidx.compose.**
-keep class androidx.compose.runtime.** { *; }

# ============================================================
# Moshi (بدلاً من Gson)
# ============================================================
-keep class * { @com.squareup.moshi.Json <fields>; }
-keep class * extends com.squareup.moshi.JsonAdapter { *; }
-dontwarn com.squareup.moshi.**

# ============================================================
# نماذج البيانات
# ============================================================
-keep class gamalsolutions.gamalprojects.autosavecontactscrm.network.** { *; }
-keep class gamalsolutions.gamalprojects.autosavecontactscrm.database.** { *; }
-keep class gamalsolutions.gamalprojects.autosavecontactscrm.data.** { *; }

# ============================================================
# BuildConfig — الحفاظ على DATABASE_URL
# ============================================================
-keep class gamalsolutions.gamalprojects.autosavecontactscrm.BuildConfig { *; }

# ============================================================
# Secrets Gradle Plugin
# ============================================================
-keep class com.google.android.libraries.secrets.** { *; }
-keep class androidx.secrets.** { *; }

# ============================================================
# الخدمات (Services)
# ============================================================
-keep class * extends android.telecom.CallScreeningService { *; }
-keepclassmembers class * extends android.telecom.CallScreeningService {
    public void onScreenCall(android.telecom.Call$Details);
}

-keep class * extends android.service.notification.NotificationListenerService { *; }
-keepclassmembers class * extends android.service.notification.NotificationListenerService {
    public void onNotificationPosted(android.service.notification.StatusBarNotification);
    public void onNotificationRemoved(android.service.notification.StatusBarNotification);
}

-keep class * extends android.app.Service { *; }
-keepclassmembers class * extends android.app.Service {
    public int onStartCommand(android.content.Intent, int, int);
    public android.os.IBinder onBind(android.content.Intent);
}

-keep class * extends android.content.BroadcastReceiver { *; }

# ============================================================
# Lifecycle / ViewModel
# ============================================================
-keep class * extends androidx.lifecycle.ViewModel { *; }
-keep class * extends androidx.lifecycle.AndroidViewModel { *; }

# ============================================================
# منع تحذيرات R8
# ============================================================
-dontwarn javax.annotation.**
-dontwarn org.jetbrains.annotations.**
