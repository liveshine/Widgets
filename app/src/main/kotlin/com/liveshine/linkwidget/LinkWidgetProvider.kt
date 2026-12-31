package com.liveshine.linkwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.TypedValue
import android.widget.RemoteViews
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class LinkWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pending = goAsync()
        EXECUTOR.execute {
            try {
                appWidgetIds.forEach { render(context.applicationContext, it) }
            } finally {
                pending.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle
    ) {
        refresh(context, appWidgetId)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        WidgetPreferences.removeWidgets(context, appWidgetIds)
        super.onDeleted(context, appWidgetIds)
    }

    companion object {
        private val EXECUTOR = Executors.newSingleThreadExecutor()

        fun refresh(context: Context, widgetId: Int) {
            EXECUTOR.execute { render(context.applicationContext, widgetId) }
        }

        private fun render(context: Context, widgetId: Int) {
            val design = WidgetPreferences.getForWidget(context, widgetId) ?: return
            val views = RemoteViews(context.packageName, R.layout.widget_link)
            views.setTextViewText(R.id.widget_title, design.title)
            views.setTextViewText(R.id.widget_subtitle, design.subtitle)
            views.setTextViewText(R.id.widget_cta, design.buttonLabel.uppercase())
            views.setInt(R.id.widget_root, "setBackgroundColor", design.background())
            views.setTextColor(R.id.widget_title, design.foreground())
            views.setTextColor(R.id.widget_subtitle, design.foreground())
            views.setTextColor(R.id.widget_cta, design.background())
            views.setInt(R.id.widget_cta, "setBackgroundColor", design.accent())

            val titleSize = when (design.sizePreset) {
                "wide" -> 17f
                "square" -> 15f
                else -> 13f
            }
            val subtitleSize = when (design.sizePreset) {
                "wide" -> 12f
                "square" -> 11f
                else -> 10f
            }
            views.setTextViewTextSize(R.id.widget_title, TypedValue.COMPLEX_UNIT_SP, titleSize)
            views.setTextViewTextSize(R.id.widget_subtitle, TypedValue.COMPLEX_UNIT_SP, subtitleSize)

            val openIntent = Intent(Intent.ACTION_VIEW, Uri.parse(design.url))
            val pendingIntent = PendingIntent.getActivity(
                context,
                widgetId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

            val manager = AppWidgetManager.getInstance(context)
            manager.updateAppWidget(widgetId, views)

            val bitmap = loadImage(context, design)
            if (bitmap != null) {
                views.setImageViewBitmap(R.id.widget_image, bitmap)
                manager.updateAppWidget(widgetId, views)
            }
        }

        private fun loadImage(context: Context, design: WidgetDesign): Bitmap? {
            val source = design.imageUri.ifBlank { design.imageUrl }
            if (source.isBlank()) return null
            return try {
                if (source.startsWith("content://") || source.startsWith("file://")) {
                    context.contentResolver.openInputStream(Uri.parse(source))?.use {
                        BitmapFactory.decodeStream(it)
                    }
                } else {
                    val connection = URL(source).openConnection() as HttpURLConnection
                    try {
                        connection.connectTimeout = 7000
                        connection.readTimeout = 7000
                        connection.setRequestProperty("User-Agent", "Mozilla/5.0 LinkWidgetAI/1.0")
                        connection.inputStream.use { BitmapFactory.decodeStream(it) }
                    } finally {
                        connection.disconnect()
                    }
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}
