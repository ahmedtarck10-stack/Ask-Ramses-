package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.R
import com.example.data.model.PharaonicQuizBank

class RamsesQuizWidgetProvider : AppWidgetProvider() {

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
        val questions = PharaonicQuizBank.curatedQuestions
        if (questions.isEmpty()) return

        val prefs = context.getSharedPreferences(RamsesWidgetProvider.WIDGET_PREFS, Context.MODE_PRIVATE)
        val appPrefs = context.getSharedPreferences("ramses_ai_prefs", Context.MODE_PRIVATE)
        val isArabic = appPrefs.getString("app_language", "AR") != "EN"
        val qIdx = prefs.getInt(KEY_QUIZ_INDEX, 0).coerceIn(0, questions.lastIndex)
        val question = questions[qIdx]

        when (action) {
            ACTION_QUIZ_ANS_0, ACTION_QUIZ_ANS_1, ACTION_QUIZ_ANS_2 -> {
                val chosen = when (action) {
                    ACTION_QUIZ_ANS_0 -> 0
                    ACTION_QUIZ_ANS_1 -> 1
                    else -> 2
                }
                val isCorrect = chosen == (question.correctIndex.coerceIn(0, 2))
                val oldScore = prefs.getInt(KEY_QUIZ_SCORE, 0)
                val newScore = if (isCorrect) oldScore + 1 else oldScore
                val feedback = if (isCorrect) {
                    if (isArabic) "✅ إجابة صحيحة! أحسنت يا سليل الحضارة" else "✅ Correct! Royal wisdom awaits"
                } else {
                    val correctLabel = if (isArabic) {
                        question.optionsAr.getOrNull(question.correctIndex).orEmpty()
                    } else {
                        question.optionsEn.getOrNull(question.correctIndex).orEmpty()
                    }
                    if (isArabic) "❌ الإجابة الصحيحة: $correctLabel" else "❌ Answer: $correctLabel"
                }
                prefs.edit()
                    .putInt(KEY_QUIZ_SCORE, newScore)
                    .putString(KEY_QUIZ_FEEDBACK, feedback)
                    .apply()
                updateAllInstances(context)
            }
            ACTION_QUIZ_NEXT -> {
                val nextIdx = (qIdx + 1) % questions.size
                prefs.edit()
                    .putInt(KEY_QUIZ_INDEX, nextIdx)
                    .putString(KEY_QUIZ_FEEDBACK, "")
                    .apply()
                updateAllInstances(context)
            }
        }
    }

    companion object {
        const val ACTION_QUIZ_ANS_0 = "com.example.widget.ACTION_QUIZ_ANS_0"
        const val ACTION_QUIZ_ANS_1 = "com.example.widget.ACTION_QUIZ_ANS_1"
        const val ACTION_QUIZ_ANS_2 = "com.example.widget.ACTION_QUIZ_ANS_2"
        const val ACTION_QUIZ_NEXT = "com.example.widget.ACTION_QUIZ_NEXT"

        private const val KEY_QUIZ_INDEX = "widget_quiz_index"
        private const val KEY_QUIZ_SCORE = "widget_quiz_score"
        private const val KEY_QUIZ_FEEDBACK = "widget_quiz_feedback"

        private fun updateAllInstances(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, RamsesQuizWidgetProvider::class.java))
            for (id in ids) updateAppWidget(context, manager, id)
        }

        fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val appPrefs = context.getSharedPreferences("ramses_ai_prefs", Context.MODE_PRIVATE)
            val isArabic = appPrefs.getString("app_language", "AR") != "EN"
            val wPrefs = context.getSharedPreferences(RamsesWidgetProvider.WIDGET_PREFS, Context.MODE_PRIVATE)
            val questions = PharaonicQuizBank.curatedQuestions
            val qIdx = wPrefs.getInt(KEY_QUIZ_INDEX, 0).coerceIn(0, questions.lastIndex)
            val score = wPrefs.getInt(KEY_QUIZ_SCORE, 0)
            val feedback = wPrefs.getString(KEY_QUIZ_FEEDBACK, "").orEmpty()
            val q = questions[qIdx]

            val opts = (if (isArabic) q.optionsAr else q.optionsEn).take(3)
            val views = RemoteViews(context.packageName, R.layout.ramses_quiz_widget)
            views.setTextViewText(
                R.id.quiz_widget_title,
                if (isArabic) "🏺 تحدي رمسيس (${qIdx + 1}/${questions.size})" else "🏺 Ramses Quiz (${qIdx + 1}/${questions.size})"
            )
            views.setTextViewText(R.id.quiz_widget_score, "🏆 $score")
            views.setTextViewText(R.id.quiz_widget_question, if (isArabic) q.questionAr else q.questionEn)
            views.setTextViewText(
                R.id.quiz_widget_feedback,
                feedback.ifBlank {
                    if (isArabic) "اختر الإجابة الصحيحة مباشرة:" else "Tap an answer right here:"
                }
            )
            views.setTextViewText(R.id.quiz_widget_opt_0, opts.getOrElse(0) { "A" })
            views.setTextViewText(R.id.quiz_widget_opt_1, opts.getOrElse(1) { "B" })
            views.setTextViewText(R.id.quiz_widget_opt_2, opts.getOrElse(2) { "C" })

            views.setOnClickPendingIntent(R.id.quiz_widget_opt_0, createBroadcastPi(context, ACTION_QUIZ_ANS_0, 701))
            views.setOnClickPendingIntent(R.id.quiz_widget_opt_1, createBroadcastPi(context, ACTION_QUIZ_ANS_1, 702))
            views.setOnClickPendingIntent(R.id.quiz_widget_opt_2, createBroadcastPi(context, ACTION_QUIZ_ANS_2, 703))
            views.setOnClickPendingIntent(R.id.quiz_widget_next_btn, createBroadcastPi(context, ACTION_QUIZ_NEXT, 704))
            views.setOnClickPendingIntent(
                R.id.quiz_widget_title,
                RamsesWidgetProvider.createActionPendingIntent(context, RamsesWidgetProvider.WIDGET_ACTION_OPEN_QUIZ, 705)
            )

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun createBroadcastPi(context: Context, action: String, code: Int): PendingIntent {
            val intent = Intent(context, RamsesQuizWidgetProvider::class.java).apply {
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
