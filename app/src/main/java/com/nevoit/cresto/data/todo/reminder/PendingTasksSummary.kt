// Cresto personal modification: local pending-task notification and widget refresh.
package com.nevoit.cresto.data.todo.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nevoit.cresto.MainActivity
import com.nevoit.cresto.R
import com.nevoit.cresto.data.todo.TodoItem
import com.nevoit.cresto.data.todo.TodoRepository
import com.nevoit.cresto.feature.widget.TodayTodoWidget
import com.nevoit.cresto.util.NotificationPermissionCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext
import java.time.LocalDate
import java.util.concurrent.TimeUnit

object PendingTasksSummary {
    private const val CHANNEL = "pending_task_summary"
    private const val ID = 903120
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun pending(items: List<TodoItem>): List<TodoItem> {
        val today = LocalDate.now()
        return items.filter { !it.isCompleted && it.deletedAt == null &&
            (it.dueDate == null || !it.dueDate.isAfter(today)) }
            .sortedWith(compareByDescending<TodoItem> { it.isPinned }
                .thenBy { it.dueDate ?: LocalDate.MAX }
                .thenBy { it.creationDateTime })
    }

    fun start(context: Context) {
        val app = context.applicationContext
        val manager = app.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(
            CHANNEL, app.getString(R.string.personal_summary_channel),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply { description = app.getString(R.string.personal_widget_description) })
        WorkManager.getInstance(app).enqueueUniquePeriodicWork(
            "cresto_pending_summary", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<PendingTasksWorker>(15, TimeUnit.MINUTES).build()
        )
        scope.launch {
            GlobalContext.get().get<TodoRepository>().allTodos
                .map { list -> list.map { it.todoItem } }
                .distinctUntilChanged()
                .collect { items ->
                    show(app, pending(items))
                    try { TodayTodoWidget.updateAll(app) } catch (e: CancellationException) { throw e } catch (_: Exception) { }
                }
        }
    }

    fun refresh(context: Context) {
        val app = context.applicationContext
        scope.launch { refreshNow(app) }
    }

    suspend fun refreshNow(context: Context) {
        val items = GlobalContext.get().get<TodoRepository>().allTodos.first().map { it.todoItem }
        show(context, pending(items))
        TodayTodoWidget.updateAll(context)
    }

    private fun show(context: Context, tasks: List<TodoItem>) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (tasks.isEmpty() || !NotificationPermissionCompat.canPostNotifications(context)) {
            manager.cancel(ID)
            return
        }
        val localized = com.nevoit.cresto.feature.settings.util.personalLocaleContext(context)
        val title = localized.getString(R.string.personal_summary_title, tasks.size)
        val names = tasks.take(5).map { it.title }
        val style = NotificationCompat.InboxStyle().setBigContentTitle(title)
        names.forEach { style.addLine(it) }
        if (tasks.size > names.size) style.setSummaryText(localized.getString(R.string.personal_more, tasks.size - names.size))
        val open = PendingIntent.getActivity(context, ID,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(title)
            .setContentText(names.joinToString(" · "))
            .setStyle(style)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try { manager.notify(ID, notification) } catch (_: SecurityException) { }
    }
}

class PendingTasksWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        PendingTasksSummary.refreshNow(applicationContext)
        Result.success()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        Result.retry()
    }
}
