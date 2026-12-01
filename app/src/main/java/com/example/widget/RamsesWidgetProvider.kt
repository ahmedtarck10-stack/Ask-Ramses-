package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import java.util.Calendar

class RamsesWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val prefs = context.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE)
        val offset = prefs.getInt(KEY_WISDOM_OFFSET, 0)
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId, offset)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_WISDOM) {
            val prefs = context.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE)
            val nextOffset = (prefs.getInt(KEY_WISDOM_OFFSET, 0) + 1) % 100
            prefs.edit().putInt(KEY_WISDOM_OFFSET, nextOffset).apply()

            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, RamsesWidgetProvider::class.java))
            for (id in ids) {
                updateAppWidget(context, manager, id, nextOffset)
            }
        }
    }

    companion object {
        const val EXTRA_WIDGET_ACTION = "extra_widget_action"
        const val EXTRA_WIDGET_PROMPT = "extra_widget_prompt"
        const val WIDGET_ACTION_OPEN = "open_app"
        const val WIDGET_ACTION_NEW_CHAT = "new_chat"
        const val WIDGET_ACTION_LIVE_CALL = "live_call"
        const val WIDGET_ACTION_OPEN_QUIZ = "open_quiz"
        const val WIDGET_ACTION_ASK_PROMPT = "ask_prompt"
        const val WIDGET_ACTION_VOICE_TYPING = "voice_typing"
        const val WIDGET_ACTION_OPEN_3D = "open_3d"
        const val WIDGET_ACTION_OPEN_RAG = "open_rag"
        const val WIDGET_ACTION_DEEP_RESEARCH = "deep_research"
        const val WIDGET_ACTION_SIGN_IN = "sign_in_oauth"
        const val WIDGET_ACTION_OPEN_WIDGETS = "open_widgets_hub"
        const val ACTION_REFRESH_WISDOM = "com.example.widget.ACTION_REFRESH_WISDOM"

        internal const val WIDGET_PREFS = "ramses_widget_prefs"
        private const val KEY_WISDOM_OFFSET = "wisdom_offset"

        private val arabicQuotes = listOf(
            "«الحكمة ليست في كثرة الكلام، بل في بناء أثرٍ يخلّده الزمن كما خُلِّدت معابد أبو سمبل.»",
            "«معاهدة قادش عام 1259 ق.م كانت أول ميثاق سلام مكتوب في التاريخ البشري.»",
            "«تتعامد الشمس على وجه رمسيس في أبو سمبل مرتين كل عام: 22 فبراير و22 أكتوبر.»",
            "«في بر-رعمسيس اجتمعت العمارة والعلوم لتصنع عاصمة تليق بحضارة السبعة آلاف عام.»"
        )

        private val englishQuotes = listOf(
            "\"True legacy is carved in precision and vision—just as Abu Simbel greets the sun twice a year.\"",
            "\"The Treaty of Kadesh (1259 BCE) stands as humanity's earliest recorded peace accord.\"",
            "\"At Pi-Ramesses, architecture, science, and diplomacy converged into an ancient capital.\"",
            "\"Ask Ramses anytime about Egyptian history, 3D relics, or modern coding & ideas.\""
        )

        fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            wisdomOffset: Int = 0
        ) {
            val appPrefs = context.getSharedPreferences("ramses_ai_prefs", Context.MODE_PRIVATE)
            val isArabic = appPrefs.getString("app_language", "AR") != "EN"
            val pool = if (isArabic) arabicQuotes else englishQuotes
            val daySeed = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
            val quote = pool[(daySeed + wisdomOffset) % pool.size]

            val views = RemoteViews(context.packageName, R.layout.ramses_home_widget)
            views.setTextViewText(
                R.id.widget_title,
                if (isArabic) "اسأل رمسيس • حكمة اليوم" else "Ask Ramses • Daily Wisdom"
            )
            views.setTextViewText(R.id.widget_wisdom_text, quote)
            views.setTextViewText(
                R.id.widget_btn_new_chat,
                if (isArabic) "💬 جديد" else "💬 New"
            )
            views.setTextViewText(
                R.id.widget_btn_live_call,
                if (isArabic) "🎙️ مباشر" else "🎙️ Live"
            )
            views.setTextViewText(
                R.id.widget_btn_quiz,
                if (isArabic) "🏺 مسابقة" else "🏺 Quiz"
            )

            views.setOnClickPendingIntent(
                R.id.widget_root,
                createActionPendingIntent(context, WIDGET_ACTION_OPEN, 500)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_new_chat,
                createActionPendingIntent(context, WIDGET_ACTION_NEW_CHAT, 501)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_live_call,
                createActionPendingIntent(context, WIDGET_ACTION_LIVE_CALL, 502)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_quiz,
                createActionPendingIntent(context, WIDGET_ACTION_OPEN_QUIZ, 503)
            )

            val refreshIntent = Intent(context, RamsesWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_WISDOM
            }
            val refreshPi = PendingIntent.getBroadcast(
                context,
                504,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPi)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        internal fun createActionPendingIntent(
            context: Context,
            widgetAction: String,
            requestCode: Int,
            promptExtra: String? = null
        ): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_WIDGET_ACTION, widgetAction)
                if (!promptExtra.isNullOrBlank()) {
                    putExtra(EXTRA_WIDGET_PROMPT, promptExtra)
                }
            }
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun refreshAllAppWidgets(context: Context) {
            runCatching {
                val appCtx = context.applicationContext ?: context
                val manager = AppWidgetManager.getInstance(appCtx) ?: return
                val wisdomOffset = appCtx.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE)
                    .getInt(KEY_WISDOM_OFFSET, 0)

                val wisdomIds = manager.getAppWidgetIds(ComponentName(appCtx, RamsesWidgetProvider::class.java))
                for (id in wisdomIds) updateAppWidget(appCtx, manager, id, wisdomOffset)

                val quickIds = manager.getAppWidgetIds(ComponentName(appCtx, RamsesQuickAskWidgetProvider::class.java))
                for (id in quickIds) RamsesQuickAskWidgetProvider.updateAppWidget(appCtx, manager, id)

                val quizIds = manager.getAppWidgetIds(ComponentName(appCtx, RamsesQuizWidgetProvider::class.java))
                for (id in quizIds) RamsesQuizWidgetProvider.updateAppWidget(appCtx, manager, id)

                val companionIds = manager.getAppWidgetIds(ComponentName(appCtx, RamsesCompanionWidgetProvider::class.java))
                for (id in companionIds) RamsesCompanionWidgetProvider.updateAppWidget(appCtx, manager, id)

                val oauthIds = manager.getAppWidgetIds(ComponentName(appCtx, RamsesGuestOAuthWidgetProvider::class.java))
                for (id in oauthIds) RamsesGuestOAuthWidgetProvider.updateAppWidget(appCtx, manager, id)
            }
        }
    }
}
