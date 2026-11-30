package com.cardash.ui.messages

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardash.R
import com.cardash.data.calls.CallState
import com.cardash.data.messages.IncomingMessage
import com.cardash.ui.components.CarButton
import com.cardash.ui.components.CarIconButton
import com.cardash.ui.home.WideLayoutMinWidth
import com.cardash.ui.theme.CarColors
import kotlinx.coroutines.delay

/** Avatar circular con la inicial (no leemos fotos de contactos). */
@Composable
fun InitialAvatar(name: String, size: androidx.compose.ui.unit.Dp = 48.dp) {
    val palette = listOf(CarColors.Accent, CarColors.Navigation, CarColors.Success, CarColors.Danger)
    val color = palette[(name.hashCode() and Int.MAX_VALUE) % palette.size]
    Box(Modifier.size(size).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        Text(
            name.trim().firstOrNull()?.uppercase() ?: "?",
            style = if (size >= 64.dp) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
            color = CarColors.OnAccent,
        )
    }
}

/**
 * Aviso del último mensaje recibido, encima de cualquier pantalla: leer, responder por voz,
 * respuesta rápida o descartar. La respuesta dictada se confirma antes de enviarse.
 */
@Composable
fun MessageBanner(modifier: Modifier = Modifier, viewModel: MessagesViewModel = hiltViewModel()) {
    val message by viewModel.latest.collectAsStateWithLifecycle()
    val count by viewModel.pendingCount.collectAsStateWithLifecycle()
    val result by viewModel.result.collectAsStateWithLifecycle()
    var dictated by remember { mutableStateOf<Pair<IncomingMessage, String>?>(null) }
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val text = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        val target = message
        if (!text.isNullOrBlank() && target != null) dictated = target to text
    }

    result?.let { BannerSurface(modifier) { Text(stringResource(if (it == ReplyResult.SENT) R.string.msg_sent else R.string.msg_failed), style = MaterialTheme.typography.titleMedium) } }
    if (result != null) return

    dictated?.let { (target, text) ->
        BannerSurface(modifier) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.msg_confirm_to, target.conversation), style = MaterialTheme.typography.bodyMedium, color = CarColors.OnSurfaceMuted)
                Text("«$text»", style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            CarIconButton(Icons.Filled.Close, stringResource(R.string.cancel), { dictated = null }, size = 64.dp)
            Spacer(Modifier.width(8.dp))
            CarIconButton(Icons.AutoMirrored.Filled.Send, stringResource(R.string.msg_send), {
                viewModel.reply(target, text)
                dictated = null
            }, size = 64.dp, emphasized = true)
        }
        return
    }

    val m = message ?: return
    val text: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        InitialAvatar(m.sender)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            val header = if (m.isGroup) "${m.sender} · ${m.conversation}" else m.sender
            Text(
                if (count > 1) "$header  (+${count - 1})" else header,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(m.text, style = MaterialTheme.typography.bodyMedium, color = CarColors.OnSurfaceMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
    val buttons: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CarIconButton(Icons.AutoMirrored.Filled.VolumeUp, stringResource(R.string.msg_read), { viewModel.read(m) }, size = 64.dp)
            if (m.canReply) {
                CarIconButton(Icons.Filled.Mic, stringResource(R.string.msg_reply_voice), {
                    runCatching {
                        speech.launch(
                            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                .putExtra(RecognizerIntent.EXTRA_PROMPT, m.conversation),
                        )
                    }
                }, size = 64.dp, emphasized = true)
                CarIconButton(Icons.AutoMirrored.Filled.Send, stringResource(R.string.msg_quick_reply), { viewModel.quickReply(m) }, size = 64.dp)
            }
            CarIconButton(Icons.Filled.Close, stringResource(R.string.dismiss), { viewModel.dismiss(m) }, size = 64.dp)
        }
    }
    BoxWithConstraints(modifier) {
        if (maxWidth < WideLayoutMinWidth) {
            // Panel estrecho junto a Maps: texto arriba y botones debajo
            Surface(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                shape = RoundedCornerShape(20.dp),
                color = CarColors.SurfaceHigh,
                contentColor = CarColors.OnSurface,
            ) {
                Column(Modifier.padding(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, content = text)
                    Spacer(Modifier.size(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { buttons() }
                }
            }
        } else {
            BannerSurface(Modifier) {
                text()
                Spacer(Modifier.width(8.dp))
                buttons()
            }
        }
    }
}

@Composable
private fun BannerSurface(modifier: Modifier, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
        shape = RoundedCornerShape(20.dp),
        color = CarColors.SurfaceHigh,
        contentColor = CarColors.OnSurface,
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, content = content)
    }
}

/** Llamada entrante (pantalla completa del panel) o en curso (franja). Devuelve true si ocupa el panel. */
@Composable
fun callOverlay(modifier: Modifier = Modifier, viewModel: MessagesViewModel = hiltViewModel()): Boolean {
    val call by viewModel.call.collectAsStateWithLifecycle()
    when (val c = call) {
        CallState.Idle -> return false
        is CallState.Ringing -> {
            Column(
                modifier.fillMaxSize().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val name = c.caller ?: stringResource(R.string.call_unknown)
                InitialAvatar(name, 88.dp)
                Spacer(Modifier.size(12.dp))
                Text(stringResource(R.string.call_incoming), style = MaterialTheme.typography.bodyLarge, color = CarColors.OnSurfaceMuted)
                Text(name, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.size(20.dp))
                if (viewModel.canControlCalls()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                        CarIconButton(Icons.Filled.CallEnd, stringResource(R.string.call_decline), viewModel::hangUp, size = 88.dp, containerColor = CarColors.Danger)
                        CarIconButton(Icons.Filled.Call, stringResource(R.string.call_answer), viewModel::answer, size = 88.dp, containerColor = CarColors.Success)
                    }
                } else {
                    Text(stringResource(R.string.call_no_permission), style = MaterialTheme.typography.bodyMedium, color = CarColors.OnSurfaceMuted)
                }
            }
            return true
        }
        is CallState.InCall -> {
            var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
            LaunchedEffect(c.sinceMillis) {
                while (true) {
                    now = System.currentTimeMillis()
                    delay(1_000)
                }
            }
            val seconds = ((now - c.sinceMillis) / 1000).coerceAtLeast(0)
            BannerSurface(modifier) {
                InitialAvatar(c.caller ?: "?")
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(c.caller ?: stringResource(R.string.call_ongoing), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("%d:%02d".format(seconds / 60, seconds % 60), style = MaterialTheme.typography.bodyMedium, color = CarColors.OnSurfaceMuted)
                }
                if (viewModel.canControlCalls()) {
                    CarButton(Icons.Filled.CallEnd, stringResource(R.string.call_hang_up), viewModel::hangUp, emphasized = true)
                }
            }
            return false
        }
    }
}
