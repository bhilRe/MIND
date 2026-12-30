package com.mindspace.app

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews

class ThinkingWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val prompts = listOf(
            "What idea deserves ten more minutes of your attention?",
            "What did you learn recently that changed your mind?",
            "Which two unrelated ideas might connect?",
            "What question are you avoiding because it is interesting?"
        )
        val day = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR)
        val prompt = prompts[day % prompts.size]
        ids.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_thinking)
            views.setTextViewText(R.id.widget_prompt, prompt)
            manager.updateAppWidget(id, views)
        }
    }
}
