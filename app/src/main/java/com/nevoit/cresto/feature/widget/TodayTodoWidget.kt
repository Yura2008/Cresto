package com.nevoit.cresto.feature.widget

import android.content.Context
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
    override val sizeMode = SizeMode.Responsive(
        setOf(
            DpSize(70.dp, 110.dp),
            DpSize(110.dp, 110.dp),
            DpSize(150.dp, 160.dp),
            DpSize(250.dp, 180.dp),
            DpSize(250.dp, 250.dp)
        )
    )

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

// Personal widget: black background, blue title, white count, circle controls.
@Composable
private fun TodayTodoWidgetContent(
    context: Context,
    state: TodayTodoWidgetState
) {
    val size = LocalSize.current
    val narrow = size.width < 145.dp
    val tiny = size.width < 95.dp
    val titleSize = if (tiny) 15 else if (narrow) 20 else if (size.width >= 230.dp) 30 else 24
    val blue = ColorProvider(Color(0xFF247CD1))
    val white = ColorProvider(Color.White)
    val black = ColorProvider(Color.Black)
    val titleContext = com.nevoit.cresto.feature.settings.util.personalLocaleContext(context)
    Column(
        modifier = GlanceModifier.fillMaxSize()
            .background(black).cornerRadius(24.dp)
            .clickable(actionStartActivity<MainActivity>())
            .padding(if (tiny) 7.dp else 12.dp),
        verticalAlignment = Alignment.Vertical.Top
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            Text(
                text = titleContext.getString(R.string.personal_tasks),
                style = TextStyle(color = blue, fontSize = titleSize.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.defaultWeight(),
                maxLines = 1
            )
            if (!narrow) {
                Text(
                    text = state.remainingCount.toString(),
                    style = TextStyle(color = white, fontSize = titleSize.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
            }
        }
        Spacer(GlanceModifier.height(if (tiny) 5.dp else 10.dp))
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
                        modifier = GlanceModifier.fillMaxWidth().padding(vertical = if (tiny) 2.dp else 4.dp),
                        verticalAlignment = Alignment.Vertical.CenterVertically
                    ) {
                        val circle = GlanceModifier.size(if (tiny) 23.dp else 30.dp)
                        Image(
                            provider = ImageProvider(if (pending) R.drawable.personal_circle_checked else R.drawable.personal_circle_open),
                            contentDescription = titleContext.getString(R.string.reminder_notification_action_complete),
                            modifier = if (pending) circle else circle.clickable(
                                actionRunCallback<CompleteTodayTodoAction>(actionParametersOf(TodoIdKey to todo.id))
                            )
                        )
                        Spacer(GlanceModifier.width(if (tiny) 4.dp else 8.dp))
                        Text(
                            text = todo.title,
                            style = TextStyle(color = white, fontSize = (if (tiny) 11 else 13).sp),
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
