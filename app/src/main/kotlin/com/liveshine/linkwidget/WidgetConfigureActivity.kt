package com.liveshine.linkwidget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class WidgetConfigureActivity : Activity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)

        widgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val design = WidgetPreferences.getLatest(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(24), dp(24), dp(24), dp(24))
            setBackgroundColor(Color.rgb(17, 21, 34))
        }

        root.addView(TextView(this).apply {
            text = "Add this LinkWidget"
            textSize = 23f
            setTextColor(Color.WHITE)
            setTypeface(null, android.graphics.Typeface.BOLD)
        })
        root.addView(TextView(this).apply {
            text = if (design == null) {
                "No saved design found. Open LinkWidget AI, generate a design, then add the widget."
            } else {
                "${design.title}\n${design.subtitle}\n\nPreset: ${design.sizePreset}"
            }
            textSize = 15f
            setTextColor(Color.rgb(194, 198, 216))
            setPadding(0, dp(12), 0, dp(18))
        })

        root.addView(Button(this).apply {
            text = "Add to home screen"
            isEnabled = design != null
            setOnClickListener {
                val selected = design ?: return@setOnClickListener
                WidgetPreferences.saveForWidget(this@WidgetConfigureActivity, widgetId, selected)
                LinkWidgetProvider.refresh(this@WidgetConfigureActivity, widgetId)
                val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                setResult(RESULT_OK, result)
                finish()
            }
        })

        root.addView(Button(this).apply {
            text = "Cancel"
            setOnClickListener { finish() }
        })
        setContentView(root)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
