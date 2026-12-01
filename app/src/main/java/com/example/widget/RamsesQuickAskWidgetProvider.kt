package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.R

class RamsesQuickAskWidgetProvider : AppWidgetProvider() {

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
        if (action == ACTION_PREV_PROMPT || action == ACTION_NEXT_PROMPT) {
            val prefs = context.getSharedPreferences(RamsesWidgetProvider.WIDGET_PREFS, Context.MODE_PRIVATE)
            val total = promptsAr.size
            val cur = prefs.getInt(KEY_PROMPT_INDEX, 0)
            val next = if (action == ACTION_NEXT_PROMPT) (cur + 1) % total else (cur - 1 + total) % total
            prefs.edit().putInt(KEY_PROMPT_INDEX, next).apply()

            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, RamsesQuickAskWidgetProvider::class.java))
            for (id in ids) {
                updateAppWidget(context, manager, id)
            }
        }
    }

    companion object {
        const val ACTION_PREV_PROMPT = "com.example.widget.ACTION_PREV_PROMPT"
        const val ACTION_NEXT_PROMPT = "com.example.widget.ACTION_NEXT_PROMPT"
        private const val KEY_PROMPT_INDEX = "quick_ask_prompt_index"

        val promptsAr = listOf(
            "اشرح لي أسرار معبد أبو سمبل ومعجزة تعامد الشمس",
            "ما قصة أول معاهدة سلام في التاريخ مع الحيثيين؟",
            "اكتب لي خطة يومية ذكية للإنتاجية والتركيز",
            "لخّص أهم النصائح لكتابة كود Android نظيف بـ Kotlin",
            "ما أهم آثار الملك رمسيس الثاني في الأقصر والجيزة؟"
        )

        val promptsEn = listOf(
            "Explain Abu Simbel temple & the solar alignment miracle",
            "Tell me the story of humanity's first peace treaty at Kadesh",
            "Build a focused daily productivity schedule for me",
            "Summarize best practices for clean Jetpack Compose apps",
            "What are King Ramses II's greatest monuments in Egypt?"
        )

        fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val appPrefs = context.getSharedPreferences("ramses_ai_prefs", Context.MODE_PRIVATE)
            val isArabic = appPrefs.getString("app_language", "AR") != "EN"
            val wPrefs = context.getSharedPreferences(RamsesWidgetProvider.WIDGET_PREFS, Context.MODE_PRIVATE)
            val pool = if (isArabic) promptsAr else promptsEn
            val idx = wPrefs.getInt(KEY_PROMPT_INDEX, 0).coerceIn(0, pool.lastIndex)
            val currentPrompt = pool[idx]

            val views = RemoteViews(context.packageName, R.layout.ramses_quick_ask_widget)
            views.setTextViewText(
                R.id.quick_ask_widget_title,
                if (isArabic) "اسأل رمسيس السريع (${idx + 1}/${pool.size})" else "Quick Ask (${idx + 1}/${pool.size})"
            )
            views.setTextViewText(R.id.quick_ask_prompt_chip, currentPrompt)
            views.setTextViewText(R.id.quick_ask_send_btn, if (isArabic) "✨ اسأل الآن" else "✨ Ask Now")
            views.setTextViewText(R.id.quick_ask_mic_btn, if (isArabic) "🎙️ مايك" else "🎙️ Mic")
            views.setTextViewText(R.id.quick_ask_live_btn, if (isArabic) "📞 مباشر" else "📞 Live")

            views.setOnClickPendingIntent(
                R.id.quick_ask_prev_btn,
                createBroadcastPi(context, ACTION_PREV_PROMPT, 601)
            )
            views.setOnClickPendingIntent(
                R.id.quick_ask_next_btn,
                createBroadcastPi(context, ACTION_NEXT_PROMPT, 602)
            )
            views.setOnClickPendingIntent(
                R.id.quick_ask_prompt_chip,
                RamsesWidgetProvider.createActionPendingIntent(
                    context,
                    RamsesWidgetProvider.WIDGET_ACTION_ASK_PROMPT,
                    603,
                    currentPrompt
                )
            )
            views.setOnClickPendingIntent(
                R.id.quick_ask_send_btn,
                RamsesWidgetProvider.createActionPendingIntent(
                    context,
                    RamsesWidgetProvider.WIDGET_ACTION_ASK_PROMPT,
                    604,
                    currentPrompt
                )
            )
            views.setOnClickPendingIntent(
                R.id.quick_ask_mic_btn,
                RamsesWidgetProvider.createActionPendingIntent(
                    context,
                    RamsesWidgetProvider.WIDGET_ACTION_VOICE_TYPING,
                    605
                )
            )
            views.setOnClickPendingIntent(
                R.id.quick_ask_live_btn,
                RamsesWidgetProvider.createActionPendingIntent(
                    context,
                    RamsesWidgetProvider.WIDGET_ACTION_LIVE_CALL,
                    606
                )
            )

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun createBroadcastPi(context: Context, action: String, code: Int): PendingIntent {
            val intent = Intent(context, RamsesQuickAskWidgetProvider::class.java).apply {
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
