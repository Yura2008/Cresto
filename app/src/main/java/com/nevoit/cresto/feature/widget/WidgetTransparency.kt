// Personal V4: change only widget background opacity, not its content.
package com.nevoit.cresto.feature.widget

import android.content.Context
import android.content.res.ColorStateList
import android.widget.SeekBar
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.glance.appwidget.updateAll
import com.nevoit.cresto.R
import com.nevoit.cresto.theme.AppColors
import com.nevoit.cresto.theme.AppSpecs
import com.nevoit.glasense.core.component.Text
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException

object WidgetTransparency {
    private fun preferences(context: Context) = context.getSharedPreferences("personal_widget", Context.MODE_PRIVATE)
    fun get(context: Context): Int = preferences(context).getInt("transparency", 0).coerceIn(0, 100)
    fun set(context: Context, value: Int) {
        preferences(context).edit().putInt("transparency", value.coerceIn(0, 100)).apply()
    }
}

@Composable
fun WidgetTransparencyControl() {
    val context = LocalContext.current
    var transparency by remember { mutableIntStateOf(WidgetTransparency.get(context)) }
    val tint = AppColors.primary.toArgb()
    val description = stringResource(R.string.personal_widget_transparency)
    LaunchedEffect(transparency) {
        delay(200)
        try {
            TodayTodoWidget.updateAll(context.applicationContext)
        } catch (e: CancellationException) { throw e } catch (_: Exception) { }
    }
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
            .background(AppColors.cardBackground, AppSpecs.cardShape).padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(description)
            Spacer(Modifier.weight(1f))
            Text("$transparency%")
        }
        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { ctx ->
                SeekBar(ctx).apply {
                    max = 100
                    progress = transparency
                    contentDescription = description
                    progressTintList = ColorStateList.valueOf(tint)
                    thumbTintList = ColorStateList.valueOf(tint)
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                            if (fromUser) {
                                transparency = progress
                                WidgetTransparency.set(context, progress)
                            }
                        }
                        override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                        override fun onStopTrackingTouch(seekBar: SeekBar?) {}
                    })
                }
            },
            update = { if (it.progress != transparency) it.progress = transparency }
        )
        Text(stringResource(R.string.personal_widget_transparency_hint))
    }
}
