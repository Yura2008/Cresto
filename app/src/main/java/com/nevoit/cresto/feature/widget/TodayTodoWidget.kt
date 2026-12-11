package com.nevoit.cresto.feature.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.LocalSize
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.itemsIndexed
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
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
import com.nevoit.cresto.MainActivity
import com.nevoit.cresto.R
import com.nevoit.cresto.data.todo.EXTRA_TODO_ID
import com.nevoit.cresto.data.todo.TodoItem
import com.nevoit.cresto.data.todo.TodoItemWithSubTodos
import com.nevoit.cresto.data.todo.TodoRepository
import com.nevoit.cresto.feature.detail.DetailActivity
import com.nevoit.cresto.feature.settings.util.SettingsManager
import com.nevoit.cresto.theme.getFlagColor
import com.nevoit.cresto.theme.resolveAppColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import org.koin.core.context.GlobalContext
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.time.Duration.Companion.milliseconds
import androidx.glance.color.ColorProvider as DayNightColorProvider

private val TodoIdKey = ActionParameters.Key<Int>(EXTRA_TODO_ID)
private val PendingTodoIdsKey = stringSetPreferencesKey("pending_todo_ids")
private const val CHECKBOX_ANIMATION_MILLIS = 300L

private data class TodayTodoWidgetState(
    val todos: List<TodoItem>,
    val remainingCount: Int,
    val pendingTodoIds: Set<Int>
)

private data class TodayTodoWidgetColors(
    val background: ColorProvider,
    val content: ColorProvider,
    val scrimBold: ColorProvider,
    val primary: ColorProvider
)

/** Modified for Cresto personal: incomplete tasks due today, overdue or undated. */
object TodayTodoWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repository = GlobalContext.get().get<TodoRepository>()
        val todayTodos = repository.allTodos
        val initialTodos = todayTodos.first()

        provideContent {
            val todos by todayTodos.collectAsState(initial = initialTodos)
            val pendingTodoIds = currentState(PendingTodoIdsKey)
                .orEmpty()
                .mapNotNull(String::toIntOrNull)
                .toSet()
            TodayTodoWidgetContent(
                context = context,
                state = todos.toWidgetState(pendingTodoIds)
            )
        }
    }
}

private fun List<TodoItemWithSubTodos>.toWidgetState(
    pendingTodoIds: Set<Int> = emptySet()
): TodayTodoWidgetState {
    val todos = asSequence()
        .map { it.todoItem }
        .filter { !it.isCompleted && it.deletedAt == null && (it.dueDate == null || !it.dueDate.isAfter(LocalDate.now())) }
        .sortedWith(compareByDescending<TodoItem> { it.isPinned }
            .thenBy { it.dueDate ?: LocalDate.MAX }.thenByDescending { it.creationDateTime })
        .toList()
    return TodayTodoWidgetState(
        todos = todos,
        remainingCount = todos.size,
        pendingTodoIds = pendingTodoIds
    )
}

// Personal widget V3: proportional layout based on the supplied black/blue reference.
// Rendering the heading separately lets us fit a real extra-heavy typeface instead of
// relying on Glance's normal bold font weight.
private fun referenceHeader(label: String, count: String?, width: Int, height: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.create("sans-serif-black", Typeface.NORMAL), 900, false)
        style = Paint.Style.FILL_AND_STROKE
        strokeJoin = Paint.Join.ROUND
    }
    fun drawFitted(text: String, left: Float, right: Float, color: Int, alignRight: Boolean) {
        paint.textSize = 100f
        val bounds = Rect()
        paint.getTextBounds(text, 0, text.length, bounds)
        if (bounds.width() <= 0 || bounds.height() <= 0) return
        val scale = minOf((right - left) / (bounds.width() + 5f), height * .91f / (bounds.height() + 5f))
        paint.textSize = 100f * scale
        paint.strokeWidth = paint.textSize * .032f
        paint.color = color
        paint.getTextBounds(text, 0, text.length, bounds)
        val x = if (alignRight) right - bounds.right - paint.strokeWidth else left - bounds.left + paint.strokeWidth
        val y = (height - bounds.height()) / 2f - bounds.top
        canvas.drawText(text, x, y, paint)
    }
    if (count == null) {
        drawFitted(label, 1f, width - 1f, 0xFF2479CB.toInt(), false)
    } else {
        drawFitted(label, 1f, width * .79f, 0xFF2479CB.toInt(), false)
        drawFitted(count, width * .82f, width - 1f, android.graphics.Color.WHITE, true)
    }
    return bitmap
}

@Composable
private fun TodayTodoWidgetContent(
    context: Context,
    state: TodayTodoWidgetState
) {
    val size = LocalSize.current
    val width = size.width.value.coerceAtLeast(65f)
    val height = size.height.value.coerceAtLeast(100f)
    val narrow = width / height < .72f || width < 105f
    val horizontalPadding = (width * .064f).coerceAtLeast(5f)
    val verticalPadding = height * .075f
    val headingHeight = (height * .158f).coerceIn(17f, 64f)
    val headerGap = height * .07f
    val rowHeight = (height * .18f).coerceAtLeast(23f)
    val circleSize = minOf(width * (if (narrow) .215f else .119f), rowHeight * .75f).coerceAtLeast(16f)
    val titleContext = com.nevoit.cresto.feature.settings.util.personalLocaleContext(context)
    val title = titleContext.getString(R.string.personal_tasks)
    val count = if (narrow) null else state.remainingCount.toString()
    val headerWidthPx = ((width - horizontalPadding * 2f) * 3f).toInt().coerceIn(1, 1200)
    val headerHeightPx = (headingHeight * 3f).toInt().coerceIn(1, 300)
    val header = remember(title, count, headerWidthPx, headerHeightPx) {
        referenceHeader(title, count, headerWidthPx, headerHeightPx)
    }
    val white = ColorProvider(Color.White)
    Column(
        modifier = GlanceModifier.fillMaxSize()
            .background(ColorProvider(Color.Black.copy(alpha = 1f - WidgetTransparency.get(context) / 100f)))
            .cornerRadius((minOf(width, height) * .085f).coerceIn(10f, 28f).dp)
            .clickable(actionStartActivity<MainActivity>())
            .padding(horizontal = horizontalPadding.dp, vertical = verticalPadding.dp),
        verticalAlignment = Alignment.Vertical.Top
    ) {
        Image(
            provider = ImageProvider(header),
            contentDescription = if (count == null) title else "$title $count",
            contentScale = ContentScale.FillBounds,
            modifier = GlanceModifier.fillMaxWidth().height(headingHeight.dp)
        )
        Spacer(GlanceModifier.height(headerGap.dp))
        if (state.todos.isEmpty()) {
            Text(
                text = titleContext.getString(R.string.personal_empty),
                style = TextStyle(color = white, fontSize = 12.sp),
                maxLines = 2
            )
        } else {
            LazyColumn(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                itemsIndexed(items = state.todos, itemId = { _, todo -> todo.id.toLong() }) { _, todo ->
                    val pending = todo.id in state.pendingTodoIds
                    Row(
                        modifier = GlanceModifier.fillMaxWidth().height(rowHeight.dp),
                        verticalAlignment = Alignment.Vertical.CenterVertically
                    ) {
                        val circle = GlanceModifier.size(circleSize.dp)
                        Image(
                            provider = ImageProvider(if (pending) R.drawable.personal_circle_checked else R.drawable.personal_circle_open),
                            contentDescription = titleContext.getString(R.string.reminder_notification_action_complete),
                            modifier = if (pending) circle else circle.clickable(
                                actionRunCallback<CompleteTodayTodoAction>(actionParametersOf(TodoIdKey to todo.id))
                            )
                        )
                        Spacer(GlanceModifier.width((width * .04f).coerceAtLeast(4f).dp))
                        Text(
                            text = todo.title,
                            style = TextStyle(color = white, fontSize = (rowHeight * .29f).coerceIn(10f, 17f).sp),
                            maxLines = if (narrow) 2 else 1,
                            modifier = GlanceModifier.defaultWeight().clickable(
                                actionStartActivity<DetailActivity>(actionParametersOf(TodoIdKey to todo.id))
                            )
                        )
                    }
                }
            }
        }
    }
}

class CompleteTodayTodoAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val todoId = parameters[TodoIdKey] ?: return
        val pendingId = todoId.toString()
        updateAppWidgetState(context, glanceId) { preferences ->
            preferences[PendingTodoIdsKey] = preferences[PendingTodoIdsKey].orEmpty() + pendingId
        }

        var completed = false
        try {
            delay(CHECKBOX_ANIMATION_MILLIS.milliseconds)
            GlobalContext.get().get<TodoRepository>().updateCompletedStatusByIds(
                ids = listOf(todoId),
                isCompleted = true,
                completedDateTime = LocalDateTime.now()
            )
            TodayTodoWidget.update(context, glanceId)
            completed = true
        } finally {
            updateAppWidgetState(context, glanceId) { preferences ->
                val remaining = preferences[PendingTodoIdsKey]
                    .orEmpty()
                    .filterNot { it == pendingId }
                    .toSet()
                if (remaining.isEmpty()) {
                    preferences.remove(PendingTodoIdsKey)
                } else {
                    preferences[PendingTodoIdsKey] = remaining
                }
            }
            if (!completed) {
                TodayTodoWidget.update(context, glanceId)
            }
        }
    }
}
