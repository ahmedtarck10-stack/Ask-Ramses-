package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews
import com.example.R

class RamsesGuestOAuthWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (id in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, id)
        }
    }

    companion object {
        fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val appPrefs = context.getSharedPreferences("ramses_ai_prefs", Context.MODE_PRIVATE)
            val isArabic = appPrefs.getString("app_language", "AR") != "EN"
            val isAuthorized = appPrefs.getBoolean("widget_oauth_authorized", false)
            val userEmail = appPrefs.getString("widget_oauth_email", "").orEmpty()

            val views = RemoteViews(context.packageName, R.layout.ramses_oauth_widget)
            views.setTextViewText(
                R.id.oauth_widget_title,
                if (isArabic) "مفتاح Gemini الشخصي" else "Personal Gemini Key"
            )
            views.setTextViewText(
                R.id.oauth_widget_status_badge,
                if (isAuthorized) {
                    if (isArabic) "✅ 1.5M توكن/يوم" else "✅ 1.5M/day Active"
                } else {
                    if (isArabic) "🔑 أضف مفتاحك" else "🔑 Add Free Key"
                }
            )
            views.setTextViewText(
                R.id.oauth_widget_subtitle,
                when {
                    isAuthorized && userEmail.isNotBlank() ->
                        if (isArabic) "مفتاحك الشخصي نشط • $userEmail (1.5M توكن يومياً)." else "Personal AI Studio key active • $userEmail (1.5M/day)."
                    isAuthorized ->
                        if (isArabic) "مفتاح Google AI Studio الشخصي مفعّل — 1.5M توكن يومياً على حسابك." else "Personal Google AI Studio key active — 1.5M daily tokens."
                    else ->
                        if (isArabic) "احصل على مفتاح مجاني من Google AI Studio لتحصل على 1.5 مليون توكن يومياً." else "Get your free Google AI Studio key for 1.5M daily personal tokens."
                }
            )
            views.setTextViewText(
                R.id.oauth_widget_signin_btn,
                if (isAuthorized) (if (isArabic) "💬 اسأل الآن" else "💬 Chat Now")
                else (if (isArabic) "🔑 إضافة المفتاح" else "🔑 Add Key")
            )
            views.setTextViewText(R.id.oauth_widget_deep_btn, if (isArabic) "🔬 بحث عميق" else "🔬 Deep")
            views.setTextViewText(R.id.oauth_widget_rag_btn, if (isArabic) "📚 الكتب" else "📚 Books")

            views.setOnClickPendingIntent(
                R.id.oauth_widget_root,
                RamsesWidgetProvider.createActionPendingIntent(
                    context,
                    if (isAuthorized) RamsesWidgetProvider.WIDGET_ACTION_OPEN else RamsesWidgetProvider.WIDGET_ACTION_SIGN_IN,
                    900
                )
            )
            views.setOnClickPendingIntent(
                R.id.oauth_widget_signin_btn,
                RamsesWidgetProvider.createActionPendingIntent(
                    context,
                    if (isAuthorized) RamsesWidgetProvider.WIDGET_ACTION_NEW_CHAT else RamsesWidgetProvider.WIDGET_ACTION_SIGN_IN,
                    901
                )
            )
            views.setOnClickPendingIntent(
                R.id.oauth_widget_deep_btn,
                RamsesWidgetProvider.createActionPendingIntent(
                    context,
                    RamsesWidgetProvider.WIDGET_ACTION_DEEP_RESEARCH,
                    902
                )
            )
            views.setOnClickPendingIntent(
                R.id.oauth_widget_rag_btn,
                RamsesWidgetProvider.createActionPendingIntent(
                    context,
                    RamsesWidgetProvider.WIDGET_ACTION_OPEN_RAG,
                    903
                )
            )

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
