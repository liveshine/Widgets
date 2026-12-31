package com.liveshine.linkwidget

import androidx.glance.appwidget.GlanceAppWidgetReceiver

class GlanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = LinkGlanceWidget()
}
