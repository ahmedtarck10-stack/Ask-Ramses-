package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.model.AppLanguage

class DailyWisdomReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val prefs = context.getSharedPreferences("ramses_ai_prefs", Context.MODE_PRIVATE)
        val notificationsEnabled = prefs.getBoolean("notifications_enabled", true)
        val dailyWisdomEnabled = prefs.getBoolean("daily_wisdom_enabled", false)
        if (!notificationsEnabled || !dailyWisdomEnabled) return

        val action = intent?.action
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            RamsesNotificationManager.ensureChannelsCreated(context)
            RamsesNotificationManager.scheduleDailyWisdomAlarm(context, true)
            return
        }

        val lang = if (prefs.getString("app_language", "AR") == "EN") {
            AppLanguage.ENGLISH
        } else {
            AppLanguage.ARABIC
        }
        RamsesNotificationManager.showDailyWisdomNotification(context, lang)
    }
}
