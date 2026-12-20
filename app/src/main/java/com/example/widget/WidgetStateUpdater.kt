package com.example.widget

import android.content.Context
import androidx.glance.appwidget.updateAll

object WidgetStateUpdater {
    suspend fun updateAllWidgets(context: Context) {
        runCatching {
            ResonaGlanceWidget().updateAll(context)
        }
    }
}
