// Personal V4: attach, view and share the original photo independently of AI capture.
package com.nevoit.cresto.feature.detail

import android.content.ClipData
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.nevoit.cresto.R
import com.nevoit.cresto.data.todo.TodoItem
import com.nevoit.cresto.data.todo.attachment.TaskAttachments
import com.nevoit.cresto.theme.AppColors
import com.nevoit.cresto.theme.AppSpecs
import com.nevoit.glasense.core.component.Text
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TaskAttachmentCard(todo: TodoItem) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var file by remember(todo.id, todo.creationDateTime) { mutableStateOf(TaskAttachments.file(todo)) }
    var revision by remember(todo.id) { mutableStateOf(0L) }
    var busy by remember(todo.id) { mutableStateOf(false) }
    var expanded by remember(todo.id) { mutableStateOf(false) }
    val failure = stringResource(R.string.personal_attachment_error)
    val shareLabel = stringResource(R.string.personal_attachment_share)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && !busy) {
            scope.launch {
                busy = true
                try {
                    file = TaskAttachments.attach(context, todo, uri)
                    revision++
                } catch (e: CancellationException) { throw e } catch (_: Exception) {
                    Toast.makeText(context, failure, Toast.LENGTH_LONG).show()
                } finally { busy = false }
            }
        }
    }
    fun choose() {
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    fun share() {
        val current = file ?: return
        scope.launch {
            try {
                val (mime, name) = withContext(Dispatchers.IO) {
                    TaskAttachments.contentType(current) to TaskAttachments.displayName(current)
                }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", current, name)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = mime
                    putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = ClipData.newRawUri(name, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(send, shareLabel))
            } catch (e: CancellationException) { throw e } catch (_: Exception) {
                Toast.makeText(context, failure, Toast.LENGTH_LONG).show()
            }
        }
    }
    val imageModel = remember(file, revision) {
        ImageRequest.Builder(context).data(file)
            .memoryCachePolicy(CachePolicy.DISABLED).diskCachePolicy(CachePolicy.DISABLED).build()
    }

    Column(
        modifier = Modifier.fillMaxWidth().background(AppColors.cardBackground, AppSpecs.cardShape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(stringResource(R.string.personal_attachment_title))
        if (file != null) {
            AsyncImage(
                model = imageModel,
                contentDescription = stringResource(R.string.personal_attachment_title),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().height(180.dp)
                    .clip(RoundedCornerShape(12.dp)).clickable { expanded = true }
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.personal_attachment_replace),
                    color = AppColors.primary, modifier = Modifier.clickable(enabled = !busy) { choose() }.padding(5.dp))
                Text(shareLabel, color = AppColors.primary, modifier = Modifier.clickable(enabled = !busy) { share() }.padding(5.dp))
                Text(stringResource(R.string.personal_attachment_remove), color = AppColors.primary,
                    modifier = Modifier.clickable(enabled = !busy) {
                        TaskAttachments.remove(todo)
                        file = null
                        revision++
                        expanded = false
                    }.padding(5.dp))
            }
        } else {
            Text(if (busy) stringResource(R.string.personal_attachment_saving) else stringResource(R.string.personal_attachment_add),
                color = AppColors.primary,
                modifier = Modifier.fillMaxWidth().clickable(enabled = !busy) { choose() }.padding(vertical = 10.dp))
        }
    }
    if (expanded && file != null) {
        Dialog(onDismissRequest = { expanded = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(Modifier.fillMaxSize().background(Color.Black).padding(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.back), color = Color.White, modifier = Modifier.clickable { expanded = false }.padding(12.dp))
                    Spacer(Modifier.weight(1f))
                    Text(shareLabel, color = Color.White, modifier = Modifier.clickable { share() }.padding(12.dp))
                }
                AsyncImage(
                    model = imageModel, contentDescription = stringResource(R.string.personal_attachment_title),
                    contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().weight(1f)
                )
            }
        }
    }
}
