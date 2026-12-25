# ============================================================
# إعدادات عامة
# ============================================================

# إبقاء معلومات التتبع (مفيد لتحليل الأعطال في الإصدار النهائي)
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ============================================================
# OkHttp - تجاهل مزوّدي TLS الاختياريين (سبب فشل البناء)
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

# Retrofit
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
# Gson (إن كنت تستخدمه)
# ============================================================
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.google.gson.** { *; }
-keep class * implements com.google.gson.TypeAdapterFactory
-keep class * implements com.google.gson.JsonSerializer
-keep class * implements com.google.gson.JsonDeserializer

# ============================================================
# أبقِ نماذج البيانات (data classes) الخاصة بالشبكة
# عدّل اسم الحزمة حسب مشروعك
# ============================================================
-keep class gamalprojects.autosavecontactscrm.akramalahmadi.network.** { *; }
-keep class gamalprojects.autosavecontactscrm.akramalahmadi.database.** { *; }

# ═══════════════════════════════════════════════════════════
# ✅ إضافات جديدة — ضرورية للخدمات الجديدة والأسرار
# ═══════════════════════════════════════════════════════════

# ============================================================
# BuildConfig — الحفاظ على الحقول المولّدة (DATABASE_URL, إلخ)
# ============================================================
-keep class gamalprojects.autosavecontactscrm.akramalahmadi.BuildConfig { *; }

# ============================================================
# Secrets Gradle Plugin — الحفاظ على الموارد المولّدة
# ============================================================
-keep class com.google.android.libraries.secrets.** { *; }
-keep class androidx.secrets.** { *; }

# ============================================================
# الخدمات (Services) — R8 قد يحذفها إن لم تُستخدم مباشرة
# ============================================================

# CallScreeningService — بديل READ_CALL_LOG
-keep class * extends android.telecom.CallScreeningService { *; }
-keepclassmembers class * extends android.telecom.CallScreeningService {
    public void onScreenCall(android.telecom.Call$Details);
}

# NotificationListenerService — لالتقاط واتساب و SMS
-keep class * extends android.service.notification.NotificationListenerService { *; }
-keepclassmembers class * extends android.service.notification.NotificationListenerService {
    public void onNotificationPosted(android.service.notification.StatusBarNotification);
    public void onNotificationRemoved(android.service.notification.StatusBarNotification);
}

# Foreground Service — للعمل في الخلفية
-keep class * extends android.app.Service { *; }
-keepclassmembers class * extends android.app.Service {
    public int onStartCommand(android.content.Intent, int, int);
    public android.os.IBinder onBind(android.content.Intent);
}

# BroadcastReceiver — إن وُجدت مستقبلاً
-keep class * extends android.content.BroadcastReceiver { *; }

# ============================================================
# ContactRepository — الحفاظ على دوال الحفظ
# ============================================================
-keep class gamalprojects.autosavecontactscrm.akramalahmadi.data.** { *; }

# ============================================================
# Moshi — الحفاظ على المحوّلات (إن كنت تستخدم Moshi بدلاً من Gson)
# ============================================================
-keep class * { @com.squareup.moshi.Json <fields>; }
-keep class * extends com.squareup.moshi.JsonAdapter { *; }
-dontwarn com.squareup.moshi.**

# ============================================================
# AndroidX Lifecycle / ViewModel — الحفاظ على ViewModels
# ============================================================
-keep class * extends androidx.lifecycle.ViewModel { *; }
-keep class * extends androidx.lifecycle.AndroidViewModel { *; }

# ============================================================
# Navigation Compose — الحفاظ على المسارات
# ============================================================
-keep class * extends androidx.navigation.NavGraphBuilder { *; }

# ============================================================
# منع تحذيرات R8 الشائعة
# ============================================================
-dontwarn javax.annotation.**
-dontwarn org.jetbrains.annotations.**
