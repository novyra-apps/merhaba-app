package com.liqa.app.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.ConnPhase
import com.liqa.app.ConnState
import com.liqa.app.Str
import com.liqa.app.R

/** Title and hint shown while a search is in progress, by connection phase. */
fun searchTitle(s: ConnState): String = when {
    s.reconnecting -> Str.s(R.string.connectionui_001)
    s.phase == ConnPhase.Connecting -> Str.s(R.string.connectionui_002)
    s.phase == ConnPhase.Waking -> Str.s(R.string.connectionui_003)
    s.phase == ConnPhase.Searching || s.phase == ConnPhase.Queued -> Str.s(R.string.connectionui_004)
    else -> Str.s(R.string.connectionui_005)
}

fun searchHint(s: ConnState): String = when {
    s.reconnecting ->
        "انقطع الاتصال. نعيد المحاولة لحالنا (محاولة ${s.reconnectAttempt}) — ما تحتاج تعمل شي."
    s.phase == ConnPhase.Waking ->
        "الخادم التجريبي المجاني ينام عند عدم الاستخدام، وقد يحتاج حتى دقيقة ليستيقظ. نعيد المحاولة تلقائياً (${s.attempt} من ${s.maxAttempts})."
    s.phase == ConnPhase.Connecting -> Str.s(R.string.connectionui_006)
    s.phase == ConnPhase.Queued -> Str.s(R.string.connectionui_007)
    s.phase == ConnPhase.Searching -> Str.s(R.string.connectionui_008)
    else -> ""
}

@Composable
fun SearchingContent(state: ConnState, myName: String = "", avatar: androidx.compose.ui.graphics.ImageBitmap? = null, selfView: (@Composable () -> Unit)? = null, filtersLine: String? = null, onCancel: () -> Unit) {
    WaitingScreen(searchTitle(state), searchHint(state), myName, avatar, selfView, onCancel, stateLine = filtersLine)
}

@Composable
fun ConnectionNotice(state: ConnState, otherMessage: String?, onRetry: () -> Unit, onDismiss: () -> Unit) {
    val failure = state.failure
    if (state.phase == ConnPhase.Failed && failure != null) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(10.dp))
                    Text(failure.message, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (failure.retryable) {
                        Button(onClick = onRetry, shape = RoundedCornerShape(12.dp)) { Text(Str.s(R.string.connectionui_009)) }
                    }
                    OutlinedButton(onClick = onDismiss, shape = RoundedCornerShape(12.dp)) { Text(Str.s(R.string.mainactivity_003)) }
                }
            }
        }
    } else if (otherMessage != null) {
        Text(otherMessage, fontSize = 13.sp, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}
