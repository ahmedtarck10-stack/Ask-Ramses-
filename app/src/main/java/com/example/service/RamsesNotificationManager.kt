package com.example.service

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.AppLanguage
import java.util.Calendar

object RamsesNotificationManager {

    const val CHANNEL_AI_RESPONSES = "ramses_ai_responses"
    const val CHANNEL_DAILY_WISDOM = "ramses_daily_wisdom"

    private const val NOTIF_ID_RESPONSE = 2001
    private const val NOTIF_ID_CLOUD_SYNC = 2002
    private const val NOTIF_ID_DAILY_WISDOM = 2003
    private const val NOTIF_ID_TEST = 2004

    private const val DAILY_WISDOM_REQUEST_CODE = 3101

    private val arabicWisdoms = listOf(
        "«الحكمة ليست في كثرة الكلام، بل في بناء أثرٍ يخلّده الزمن كما خُلِّدت معابد أبو سمبل.»",
        "«معاهدة قادش عام 1259 ق.م كانت أول ميثاق سلام مكتوب في التاريخ البشري، والسلام الحقيقي يبدأ من القوة والعقل.»",
        "«تتعامد أشعة الشمس على قدس أقداس أبو سمبل مرتين كل عام بدقة فلكية مذهلة: 22 فبراير و22 أكتوبر.»",
        "«في بر-رعمسيس، اجتمعت الفنون والعلوم والعمارة لتصنع عاصمة تليق بحضارة السبعة آلاف عام.»",
        "«اسأل رمسيس الآن عن أي نقش هيروغليفي، كتاب أثري، أو مشروع تقني حديث.»"
    )

    private val englishWisdoms = listOf(
        "\"True legacy is carved not in haste, but in precision and vision—just as Abu Simbel greets the sun twice a year.\"",
        "\"The Treaty of Kadesh (1259 BCE) stands as humanity's earliest recorded peace accord between great empires.\"",
        "\"At Pi-Ramesses, architecture, science, and diplomacy converged into a radiant capital of the ancient world.\"",
        "\"Ask Ramses anytime to explore 18 indexed Egyptology volumes, 3D relics, or modern coding and ideas.\""
    )

    fun ensureChannelsCreated(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val responseChannel = NotificationChannel(
            CHANNEL_AI_RESPONSES,
            "ردود رمسيس والمزامنة • AI Responses",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "إشعارات اكتمال ردود رمسيس ومزامنة المكتبة السحابية"
            enableLights(true)
        }

        val wisdomChannel = NotificationChannel(
            CHANNEL_DAILY_WISDOM,
            "حكمة رمسيس اليومية • Daily Royal Wisdom",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "تذكير يومي بحقائق وحِكم الحضارة المصرية القديمة"
            enableLights(true)
        }

        manager.createNotificationChannel(responseChannel)
        manager.createNotificationChannel(wisdomChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun hasMicrophonePermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun openAppNotificationSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openAppPermissionSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun createLaunchPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            100,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun showResponseReadyNotification(
        context: Context,
        previewText: String,
        isArabic: Boolean,
        persona: String = "RAMSES"
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannelsCreated(context)

        val isGemini = persona == "GEMINI_DEFAULT" || persona == "CODE" || persona == "WRITER"
        val title = when {
            isGemini && isArabic -> "✨ رد Gemini جاهز الآن"
            isGemini -> "✨ Gemini response is ready"
            isArabic -> "👑 رد الملك رمسيس جاهز"
            else -> "👑 King Ramses replied"
        }
        val cleanPreview = previewText.replace(Regex("\\s+"), " ").trim().take(240)
        return postNotification(
            context = context,
            channelId = CHANNEL_AI_RESPONSES,
            notificationId = NOTIF_ID_RESPONSE,
            title = title,
            body = cleanPreview.ifBlank {
                if (isArabic) "اضغط لفتح المحادثة وقراءة الرد الكامل." else "Tap to open the chat and read the full reply."
            }
        )
    }

    fun showCloudSyncNotification(
        context: Context,
        title: String,
        body: String
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannelsCreated(context)
        return postNotification(
            context = context,
            channelId = CHANNEL_AI_RESPONSES,
            notificationId = NOTIF_ID_CLOUD_SYNC,
            title = title,
            body = body
        )
    }

    fun showDailyWisdomNotification(
        context: Context,
        language: AppLanguage = AppLanguage.ARABIC
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannelsCreated(context)

        val isArabic = language == AppLanguage.ARABIC
        val title = if (isArabic) "🏛️ حكمة رمسيس اليومية" else "🏛️ Daily Royal Wisdom"
        val pool = if (isArabic) arabicWisdoms else englishWisdoms
        val dayIndex = Calendar.getInstance().get(Calendar.DAY_OF_YEAR) % pool.size
        val body = pool[dayIndex]

        return postNotification(
            context = context,
            channelId = CHANNEL_DAILY_WISDOM,
            notificationId = NOTIF_ID_DAILY_WISDOM,
            title = title,
            body = body
        )
    }

    fun showTestNotification(
        context: Context,
        language: AppLanguage = AppLanguage.ARABIC
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannelsCreated(context)

        val isArabic = language == AppLanguage.ARABIC
        val title = if (isArabic) "🔔 تم تفعيل إشعارات اسأل رمسيس" else "🔔 Ask Ramses Notifications Active"
        val body = if (isArabic) {
            "الإشعارات تعمل بنجاح! ستصلك تنبيهات عند اكتمال الردود في الخلفية وحِكم رمسيس اليومية."
        } else {
            "Notifications are working! You'll be notified when background AI replies finish and for daily royal wisdom."
        }

        return postNotification(
            context = context,
            channelId = CHANNEL_AI_RESPONSES,
            notificationId = NOTIF_ID_TEST,
            title = title,
            body = body
        )
    }

    private fun postNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String
    ): Boolean {
        return try {
            val largeIcon = runCatching {
                BitmapFactory.decodeResource(context.resources, R.drawable.ramses_user_photo)
            }.getOrNull()

            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(createLaunchPendingIntent(context))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)

            if (largeIcon != null) {
                builder.setLargeIcon(largeIcon)
            }

            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Throwable) {
            false
        }
    }

    fun scheduleDailyWisdomAlarm(context: Context, enabled: Boolean) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, DailyWisdomReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            DAILY_WISDOM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (!enabled) {
            runCatching { alarmManager.cancel(pendingIntent) }
            return
        }

        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        runCatching {
            alarmManager.setInexactRepeating(
                AlarmManager.RTC_WAKEUP,
                cal.timeInMillis,
                AlarmManager.INTERVAL_DAY,
                pendingIntent
            )
        }
    }
}
