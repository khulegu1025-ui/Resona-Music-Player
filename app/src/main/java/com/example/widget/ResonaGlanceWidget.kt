package com.example.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.MainActivity
import com.example.R
import com.example.ResonaApplication
import com.example.data.local.WidgetSnapshot
import kotlinx.coroutines.flow.first

class ResonaGlanceWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as ResonaApplication
        val snapshot = app.preferencesRepository.widgetSnapshot.first()
        val coverBitmap = loadWidgetCoverBitmap(context, snapshot)

        provideContent {
            ResonaWidgetContent(
                context = context,
                snapshot = snapshot,
                coverBitmap = coverBitmap,
            )
        }
    }

    private fun loadWidgetCoverBitmap(context: Context, snapshot: WidgetSnapshot): Bitmap? {
        if (snapshot.coverUri.isNotBlank()) {
            runCatching {
                val uri = Uri.parse(snapshot.coverUri)
                val stream = if (uri.scheme == "file") {
                    java.io.FileInputStream(uri.path)
                } else {
                    context.contentResolver.openInputStream(uri)
                }
                stream?.use {
                    return BitmapFactory.decodeStream(it)?.let { bmp ->
                        Bitmap.createScaledBitmap(bmp, 160, 160, true)
                    }
                }
            }
        }
        val resId = when (snapshot.coverKey) {
            "midnight" -> R.drawable.img_cover_midnight_1797764662288
            "analog" -> R.drawable.img_cover_analog_1797764662620
            "horizon" -> R.drawable.img_cover_horizon_1797764662960
            else -> R.drawable.img_cover_amber_1797764662224
        }
        return runCatching {
            BitmapFactory.decodeResource(context.resources, resId)?.let { bmp ->
                Bitmap.createScaledBitmap(bmp, 160, 160, true)
            }
        }.getOrNull()
    }
}

@Composable
private fun ResonaWidgetContent(
    context: Context,
    snapshot: WidgetSnapshot,
    coverBitmap: Bitmap?,
) {
    val openIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(MainActivity.EXTRA_OPEN_NOW_PLAYING, true)
        putExtra(MainActivity.EXTRA_TRACK_ID, snapshot.trackId)
    }

    val prevIntent = Intent(context, ResonaWidgetActionReceiver::class.java).apply {
        action = ResonaWidgetActionReceiver.ACTION_PREVIOUS
    }
    val playPauseIntent = Intent(context, ResonaWidgetActionReceiver::class.java).apply {
        action = ResonaWidgetActionReceiver.ACTION_PLAY_PAUSE
    }
    val nextIntent = Intent(context, ResonaWidgetActionReceiver::class.java).apply {
        action = ResonaWidgetActionReceiver.ACTION_NEXT
    }

    val obsidianBg = Color(0xFF141210)
    val amber = Color(0xFFF5A623)
    val alabaster = Color(0xFFF5F1EB)
    val stone = Color(0xFFABA296)
    val bronzePill = Color(0xFF3B2910)

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(20.dp)
            .background(obsidianBg)
            .padding(10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Album cover tapping opens Now Playing & Track Details
            Box(
                modifier = GlanceModifier
                    .size(52.dp)
                    .cornerRadius(12.dp)
                    .clickable(actionStartActivity(openIntent)),
            ) {
                if (coverBitmap != null) {
                    Image(
                        provider = ImageProvider(coverBitmap),
                        contentDescription = "Album art",
                        contentScale = ContentScale.Crop,
                        modifier = GlanceModifier.fillMaxSize(),
                    )
                } else {
                    Image(
                        provider = ImageProvider(R.drawable.img_cover_amber_1797764662224),
                        contentDescription = "Album art",
                        contentScale = ContentScale.Crop,
                        modifier = GlanceModifier.fillMaxSize(),
                    )
                }
            }

            Spacer(modifier = GlanceModifier.width(12.dp))

            Column(
                modifier = GlanceModifier
                    .defaultWeight()
                    .clickable(actionStartActivity(openIntent)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (snapshot.isPlaying) "NOW PLAYING" else "RESONA",
                    style = TextStyle(
                        color = ColorProvider(amber),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                Spacer(modifier = GlanceModifier.height(1.dp))
                Text(
                    text = snapshot.title.ifBlank { "Amber Echoes" },
                    style = TextStyle(
                        color = ColorProvider(alabaster),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                Text(
                    text = snapshot.artist.ifBlank { "Resona Studio" },
                    style = TextStyle(
                        color = ColorProvider(stone),
                        fontSize = 12.sp,
                    ),
                    maxLines = 1,
                )
            }

            Spacer(modifier = GlanceModifier.width(6.dp))

            // Previous
            Box(
                modifier = GlanceModifier
                    .size(38.dp)
                    .cornerRadius(19.dp)
                    .clickable(actionSendBroadcast(prevIntent)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_prev),
                    contentDescription = "Previous track",
                    colorFilter = ColorFilter.tint(ColorProvider(alabaster)),
                    modifier = GlanceModifier.size(20.dp),
                )
            }

            Spacer(modifier = GlanceModifier.width(4.dp))

            // Play / Pause primary amber button
            Box(
                modifier = GlanceModifier
                    .size(44.dp)
                    .cornerRadius(22.dp)
                    .background(if (snapshot.isPlaying) amber else bronzePill)
                    .clickable(actionSendBroadcast(playPauseIntent)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(
                        if (snapshot.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
                    ),
                    contentDescription = if (snapshot.isPlaying) "Pause" else "Play",
                    colorFilter = ColorFilter.tint(
                        ColorProvider(if (snapshot.isPlaying) Color(0xFF1A1102) else amber)
                    ),
                    modifier = GlanceModifier.size(22.dp),
                )
            }

            Spacer(modifier = GlanceModifier.width(4.dp))

            // Next
            Box(
                modifier = GlanceModifier
                    .size(38.dp)
                    .cornerRadius(19.dp)
                    .clickable(actionSendBroadcast(nextIntent)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_next),
                    contentDescription = "Next track",
                    colorFilter = ColorFilter.tint(ColorProvider(alabaster)),
                    modifier = GlanceModifier.size(20.dp),
                )
            }
        }
    }
}

class ResonaGlanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ResonaGlanceWidget()
}
