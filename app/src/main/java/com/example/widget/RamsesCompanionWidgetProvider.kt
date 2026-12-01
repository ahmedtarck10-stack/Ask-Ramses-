package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.R

class RamsesCompanionWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (id in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, id)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        val appPrefs = context.getSharedPreferences("ramses_ai_prefs", Context.MODE_PRIVATE)

        when (action) {
            ACTION_CYCLE_PERSONA -> {
                val cur = appPrefs.getString("selected_gem", "RAMSES") ?: "RAMSES"
                val idx = personas.indexOf(cur)
                val next = personas[(idx + 1).coerceAtLeast(0) % personas.size]
                appPrefs.edit().putString("selected_gem", next).apply()
                updateAllInstances(context)
            }
            ACTION_CYCLE_MODEL -> {
                val cur = appPrefs.getString("selected_gemini_model", "gemini-3.1-flash-lite") ?: "gemini-3.1-flash-lite"
                val idx = models.indexOf(cur)
                val next = models[(idx + 1).coerceAtLeast(0) % models.size]
                appPrefs.edit().putString("selected_gemini_model", next).apply()
                updateAllInstances(context)
            }
            ACTION_TOGGLE_SEARCH -> {
                val cur = appPrefs.getBoolean("search_grounding_v2", true)
                appPrefs.edit()
                    .putBoolean("search_grounding_v2", !cur)
                    .putBoolean("search_grounding", !cur)
                    .apply()
                updateAllInstances(context)
            }
        }
    }

    companion object {
        const val ACTION_CYCLE_PERSONA = "com.example.widget.ACTION_CYCLE_PERSONA"
        const val ACTION_CYCLE_MODEL = "com.example.widget.ACTION_CYCLE_MODEL"
        const val ACTION_TOGGLE_SEARCH = "com.example.widget.ACTION_TOGGLE_SEARCH"

        private val personas = listOf("RAMSES", "GEMINI_DEFAULT", "CODE", "WRITER")
        private val models = listOf(
            "gemini-4-hydrogen",
            "gemini-3.1-flash-lite",
            "gemini-3.8-flash",
            "gemini-2.5-flash"
        )

        private fun updateAllInstances(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, RamsesCompanionWidgetProvider::class.java))
            for (id in ids) updateAppWidget(context, manager, id)
        }

        fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val appPrefs = context.getSharedPreferences("ramses_ai_prefs", Context.MODE_PRIVATE)
            val isArabic = appPrefs.getString("app_language", "AR") != "EN"
            val gem = appPrefs.getString("selected_gem", "RAMSES") ?: "RAMSES"
            val model = appPrefs.getString("selected_gemini_model", "gemini-3.1-flash-lite") ?: "gemini-3.1-flash-lite"
            val searchOn = appPrefs.getBoolean("search_grounding_v2", true)

            val personaLabel = when (gem) {
                "GEMINI_DEFAULT" -> "✦ Gemini Blue"
                "CODE" -> if (isArabic) "💻 برمجة" else "💻 Code"
                "WRITER" -> if (isArabic) "✍️ كاتب" else "✍️ Writer"
                else -> if (isArabic) "👑 رمسيس" else "👑 Ramses"
            }

            val modelLabel = when (model) {
                "gemini-4-hydrogen" -> "⚛️ Gemini 4 Hydrogen"
                "gemini-3.8-flash" -> "🧠 Gemini 3.8 Flash"
                "gemini-2.5-flash" -> "💎 Gemini 2.5 Flash"
                else -> "⚡ Gemini 3.1 Lite"
            }

            val views = RemoteViews(context.packageName, R.layout.ramses_companion_widget)
            views.setTextViewText(
                R.id.companion_widget_title,
                if (isArabic) "مركز رمسيس التفاعلي" else "Ramses AI Controls"
            )
            views.setTextViewText(
                R.id.companion_search_toggle_btn,
                if (searchOn) (if (isArabic) "🔍 بحث: ON" else "🔍 Search: ON")
                else (if (isArabic) "🔍 بحث: OFF" else "🔍 Search: OFF")
            )
            views.setTextViewText(R.id.companion_cycle_persona_btn, personaLabel)
            views.setTextViewText(R.id.companion_cycle_model_btn, modelLabel)
            views.setTextViewText(R.id.companion_open_3d_btn, if (isArabic) "🏺 آثار 3D" else "🏺 3D Relics")
            views.setTextViewText(R.id.companion_open_hub_btn, if (isArabic) "🎛️ كل الويدجتس" else "🎛️ All Widgets")

            views.setOnClickPendingIntent(R.id.companion_search_toggle_btn, createBroadcastPi(context, ACTION_TOGGLE_SEARCH, 801))
            views.setOnClickPendingIntent(R.id.companion_cycle_persona_btn, createBroadcastPi(context, ACTION_CYCLE_PERSONA, 802))
            views.setOnClickPendingIntent(R.id.companion_cycle_model_btn, createBroadcastPi(context, ACTION_CYCLE_MODEL, 803))
            views.setOnClickPendingIntent(
                R.id.companion_open_3d_btn,
                RamsesWidgetProvider.createActionPendingIntent(context, RamsesWidgetProvider.WIDGET_ACTION_OPEN_3D, 804)
            )
            views.setOnClickPendingIntent(
                R.id.companion_open_hub_btn,
                RamsesWidgetProvider.createActionPendingIntent(context, RamsesWidgetProvider.WIDGET_ACTION_OPEN_WIDGETS, 805)
            )

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun createBroadcastPi(context: Context, action: String, code: Int): PendingIntent {
            val intent = Intent(context, RamsesCompanionWidgetProvider::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                code,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
