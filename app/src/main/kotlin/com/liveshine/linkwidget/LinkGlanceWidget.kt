package com.liveshine.linkwidget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class LinkGlanceWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(140.dp, 90.dp),
            DpSize(190.dp, 130.dp),
            DpSize(250.dp, 170.dp),
            DpSize(330.dp, 220.dp)
        )
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val savedDesign = WidgetPreferences.getForWidget(context, appWidgetId)
        val selectedDesign = savedDesign ?: WidgetPreferences.getLatest(context)
        if (savedDesign == null && selectedDesign != null) {
            WidgetPreferences.saveForWidget(context, appWidgetId, selectedDesign)
        }
        val bitmap = selectedDesign?.let { loadWidgetImage(context, it) }
        provideContent {
            if (selectedDesign == null) EmptyWidget() else AdaptiveWidgetContent(context, selectedDesign, bitmap)
        }
    }

    override suspend fun onDelete(context: Context, glanceId: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
        WidgetPreferences.removeWidgets(context, intArrayOf(appWidgetId))
        super.onDelete(context, glanceId)
    }

    private fun loadWidgetImage(context: Context, design: WidgetDesign): Bitmap? {
        val source = design.imageUri.ifBlank { design.imageUrl }
        if (source.isBlank()) return null
        return try {
            val bytes = if (source.startsWith("content://") || source.startsWith("file://")) {
                context.contentResolver.openInputStream(Uri.parse(source))?.use { readLimited(it, 8 * 1024 * 1024) }
            } else {
                val connection = URL(source).openConnection() as HttpURLConnection
                try {
                    connection.connectTimeout = 5_000
                    connection.readTimeout = 7_000
                    connection.setRequestProperty("User-Agent", "Mozilla/5.0 LinkWidgetStudio/1.0")
                    connection.inputStream.use { readLimited(it, 8 * 1024 * 1024) }
                } finally {
                    connection.disconnect()
                }
            } ?: return null

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val sample = calculateSampleSize(bounds.outWidth, bounds.outHeight, 520, 420)
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        } catch (_: Exception) {
            null
        }
    }

    private fun readLimited(input: InputStream, limit: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > limit) throw IllegalArgumentException("Widget image is larger than 8 MB.")
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private fun calculateSampleSize(width: Int, height: Int, reqWidth: Int, reqHeight: Int): Int {
        if (width <= 0 || height <= 0) return 1
        var sample = 1
        while (width / (sample * 2) >= reqWidth && height / (sample * 2) >= reqHeight) sample *= 2
        return sample
    }
}

@Composable
private fun EmptyWidget() {
    Box(
        modifier = GlanceModifier.fillMaxSize().appWidgetBackground()
            .background(Color(0xFF171A1F)).padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text("Open LinkWidget Studio and create a widget.",
            style = TextStyle(color = ColorProvider(Color.White), fontSize = 14.sp))
    }
}

@Composable
private fun AdaptiveWidgetContent(context: Context, design: WidgetDesign, bitmap: Bitmap?) {
    val size = LocalSize.current
    val compact = size.width < 190.dp || size.height < 105.dp
    val background = composeColor(design.background())
    val foreground = composeColor(design.foreground())
    val accent = composeColor(design.accent())
    val openIntent = if (design.url.isBlank()) {
        Intent(context, MainActivity::class.java)
    } else {
        Intent(Intent.ACTION_VIEW, Uri.parse(design.url))
    }

    Column(
        modifier = GlanceModifier.fillMaxSize().appWidgetBackground()
            .background(background).padding(if (compact) 11.dp else 15.dp)
            .clickable(actionStartActivity(openIntent)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.Start
    ) {
        if (design.eyebrow.isNotBlank()) {
            Text(design.eyebrow.uppercase(),
                style = TextStyle(color = ColorProvider(accent), fontSize = 9.sp, fontWeight = FontWeight.Bold),
                maxLines = 1)
            Spacer(GlanceModifier.height(3.dp))
        }
        when (design.kind) {
            "image" -> ImageWidget(design, bitmap, foreground, compact)
            "media" -> MediaWidget(design, bitmap, foreground, compact)
            "metric" -> MetricWidget(design, foreground, accent, compact)
            "progress" -> ProgressWidget(design, foreground, accent, compact)
            "list" -> ListWidget(design, foreground, compact)
            "actions" -> ActionsWidget(design, foreground, accent, compact)
            "clock" -> ClockWidget(design, foreground, accent, compact)
            "calendar" -> CalendarWidget(design, foreground, accent, compact)
            else -> TextWidget(design, foreground, compact)
        }

        if (design.kind !in setOf("actions", "clock") && design.actions.isEmpty()) {
            Spacer(GlanceModifier.height(if (compact) 5.dp else 8.dp))
            ActionPill(design.buttonLabel, openIntent, accent, background)
        } else if (design.kind != "actions" && design.actions.isNotEmpty()) {
            Spacer(GlanceModifier.height(5.dp))
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                design.actions.take(3).forEach { action ->
                    Box(
                        modifier = GlanceModifier.padding(end = 5.dp)
                            .background(accent).padding(horizontal = 8.dp, vertical = 6.dp)
                            .clickable(actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse(action.url))))
                    ) {
                        Text(action.label,
                            style = TextStyle(color = ColorProvider(background), fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun TextWidget(design: WidgetDesign, foreground: Color, compact: Boolean) {
    Text(design.title,
        style = TextStyle(color = ColorProvider(foreground), fontSize = if (compact) 17.sp else 22.sp, fontWeight = FontWeight.Bold),
        maxLines = 2)
    if (design.subtitle.isNotBlank()) {
        Spacer(GlanceModifier.height(4.dp))
        Text(design.subtitle,
            style = TextStyle(color = ColorProvider(foreground.copy(alpha = 0.78f)), fontSize = if (compact) 10.sp else 12.sp),
            maxLines = if (compact) 1 else 2)
    }
}

@Composable
private fun ImageWidget(design: WidgetDesign, bitmap: Bitmap?, foreground: Color, compact: Boolean) {
    if (bitmap != null && !compact) {
        Image(provider = ImageProvider(bitmap), contentDescription = design.title,
            modifier = GlanceModifier.fillMaxWidth().height(88.dp))
        Spacer(GlanceModifier.height(7.dp))
    }
    Text(design.title,
        style = TextStyle(color = ColorProvider(foreground), fontSize = 18.sp, fontWeight = FontWeight.Bold),
        maxLines = 2)
    if (design.subtitle.isNotBlank()) {
        Text(design.subtitle,
            style = TextStyle(color = ColorProvider(foreground.copy(alpha = 0.78f)), fontSize = 11.sp),
            maxLines = 2)
    }
}

@Composable
private fun MediaWidget(design: WidgetDesign, bitmap: Bitmap?, foreground: Color, compact: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (bitmap != null) {
            Image(provider = ImageProvider(bitmap), contentDescription = design.title,
                modifier = GlanceModifier.width(if (compact) 46.dp else 76.dp)
                    .height(if (compact) 46.dp else 76.dp))
        }
        Column(modifier = GlanceModifier.padding(start = 9.dp)) {
            Text(design.title, style = TextStyle(color = ColorProvider(foreground), fontSize = 15.sp, fontWeight = FontWeight.Bold), maxLines = 2)
            if (design.subtitle.isNotBlank()) {
                Text(design.subtitle, style = TextStyle(color = ColorProvider(foreground.copy(alpha = 0.78f)), fontSize = 10.sp), maxLines = 2)
            }
        }
    }
}

@Composable
private fun MetricWidget(design: WidgetDesign, foreground: Color, accent: Color, compact: Boolean) {
    Text(design.metricLabel.ifBlank { design.title },
        style = TextStyle(color = ColorProvider(foreground.copy(alpha = 0.72f)), fontSize = 11.sp), maxLines = 1)
    Text(design.metricValue.ifBlank { "—" },
        style = TextStyle(color = ColorProvider(accent), fontSize = if (compact) 31.sp else 42.sp, fontWeight = FontWeight.Bold),
        maxLines = 1)
    if (design.subtitle.isNotBlank()) {
        Text(design.subtitle, style = TextStyle(color = ColorProvider(foreground), fontSize = 11.sp), maxLines = 1)
    }
}

@Composable
private fun ProgressWidget(design: WidgetDesign, foreground: Color, accent: Color, compact: Boolean) {
    Text(design.title, style = TextStyle(color = ColorProvider(foreground), fontSize = 15.sp, fontWeight = FontWeight.Bold), maxLines = 1)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(design.progressPercent.toString() + "%",
            style = TextStyle(color = ColorProvider(accent), fontSize = if (compact) 26.sp else 34.sp, fontWeight = FontWeight.Bold))
        Text(design.metricLabel.ifBlank { design.subtitle },
            modifier = GlanceModifier.padding(start = 8.dp),
            style = TextStyle(color = ColorProvider(foreground), fontSize = 11.sp), maxLines = 2)
    }
    LinearProgressIndicator(
        progress = design.progressPercent / 100f,
        modifier = GlanceModifier.fillMaxWidth().height(8.dp),
        color = ColorProvider(accent),
        backgroundColor = ColorProvider(foreground.copy(alpha = 0.18f))
    )
}

@Composable
private fun ListWidget(design: WidgetDesign, foreground: Color, compact: Boolean) {
    Text(design.title, style = TextStyle(color = ColorProvider(foreground), fontSize = 16.sp, fontWeight = FontWeight.Bold), maxLines = 1)
    design.items.take(if (compact) 2 else 5).forEach { item ->
        Row(modifier = GlanceModifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("•", style = TextStyle(color = ColorProvider(foreground.copy(alpha = 0.7f)), fontSize = 12.sp))
            Text(item, modifier = GlanceModifier.padding(start = 6.dp),
                style = TextStyle(color = ColorProvider(foreground), fontSize = if (compact) 10.sp else 12.sp), maxLines = 1)
        }
    }
}

@Composable
private fun ActionsWidget(design: WidgetDesign, foreground: Color, accent: Color, compact: Boolean) {
    Text(design.title, style = TextStyle(color = ColorProvider(foreground), fontSize = 16.sp, fontWeight = FontWeight.Bold), maxLines = 1)
    val actions = design.actions.ifEmpty {
        if (design.url.isNotBlank()) listOf(WidgetAction(design.buttonLabel, design.url)) else emptyList()
    }
    actions.take(if (compact) 2 else 3).forEach { action ->
        Box(
            modifier = GlanceModifier.fillMaxWidth().padding(top = 5.dp)
                .background(accent).padding(9.dp)
                .clickable(actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse(action.url))))
        ) {
            Text(action.label,
                style = TextStyle(color = ColorProvider(Color(0xFF101218)), fontSize = 12.sp, fontWeight = FontWeight.Bold),
                maxLines = 1)
        }
    }
}

@Composable
private fun ClockWidget(design: WidgetDesign, foreground: Color, accent: Color, compact: Boolean) {
    val now = LocalTime.now()
    val today = LocalDate.now()
    Text(now.format(DateTimeFormatter.ofPattern("HH:mm")),
        style = TextStyle(color = ColorProvider(accent), fontSize = if (compact) 34.sp else 48.sp, fontWeight = FontWeight.Bold),
        maxLines = 1)
    Text(today.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy")),
        style = TextStyle(color = ColorProvider(foreground), fontSize = 12.sp), maxLines = 1)
    if (design.subtitle.isNotBlank()) {
        Text(design.subtitle, style = TextStyle(color = ColorProvider(foreground.copy(alpha = 0.72f)), fontSize = 10.sp), maxLines = 1)
    }
}

@Composable
private fun CalendarWidget(design: WidgetDesign, foreground: Color, accent: Color, compact: Boolean) {
    val today = LocalDate.now()
    Text(today.format(DateTimeFormatter.ofPattern("MMMM")),
        style = TextStyle(color = ColorProvider(accent), fontSize = 11.sp, fontWeight = FontWeight.Bold))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(today.dayOfMonth.toString(),
            style = TextStyle(color = ColorProvider(accent), fontSize = if (compact) 34.sp else 44.sp, fontWeight = FontWeight.Bold))
        Column(modifier = GlanceModifier.padding(start = 10.dp)) {
            Text(today.format(DateTimeFormatter.ofPattern("EEEE")),
                style = TextStyle(color = ColorProvider(foreground), fontSize = 13.sp, fontWeight = FontWeight.Bold))
            Text(today.year.toString(),
                style = TextStyle(color = ColorProvider(foreground.copy(alpha = 0.7f)), fontSize = 10.sp))
        }
    }
    design.items.take(if (compact) 1 else 3).forEach { item ->
        Text("•  " + item, style = TextStyle(color = ColorProvider(foreground), fontSize = 10.sp), maxLines = 1)
    }
}

@Composable
private fun ActionPill(label: String, intent: Intent, accent: Color, background: Color) {
    Box(
        modifier = GlanceModifier.background(accent).padding(horizontal = 13.dp, vertical = 7.dp)
            .clickable(actionStartActivity(intent))
    ) {
        Text(label.uppercase(),
            style = TextStyle(color = ColorProvider(background), fontSize = 10.sp, fontWeight = FontWeight.Bold),
            maxLines = 1)
    }
}

private fun composeColor(value: Int): Color = Color(
    red = android.graphics.Color.red(value) / 255f,
    green = android.graphics.Color.green(value) / 255f,
    blue = android.graphics.Color.blue(value) / 255f,
    alpha = 1f
)
