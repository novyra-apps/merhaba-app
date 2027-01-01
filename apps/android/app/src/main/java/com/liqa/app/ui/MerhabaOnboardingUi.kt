package com.liqa.app.ui

import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.scale
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.MerhabaConfig
import com.liqa.app.Str
import com.liqa.app.R

/** Launch screen: brand, a spinner while the backend is checked, and a retry when it does not answer. */
@Composable
fun MerhabaSplashScreen(offline: Boolean, onRetry: () -> Unit) {
    // Animated brand while the sign-in check runs: a breathing glow ring around the mark.
    val pulse = rememberInfiniteTransition(label = "splash")
    val scale by pulse.animateFloat(1f, 1.08f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "sc")
    val glow by pulse.animateFloat(0.25f, 0.6f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "gl")
    MerhabaCanvas {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center) {
                Box(Modifier.size(150.dp).scale(scale).clip(CircleShape).background(Brush.radialGradient(listOf(MerhabaPrimary.copy(alpha = glow), Color.Transparent))))
                MerhabaBrandMark(tagline = Str.s(R.string.merhabaonboard_053), large = true)
            }
            Spacer(Modifier.height(28.dp))
            if (offline) {
                Text(Str.s(R.string.merhabaonboard_054), textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                MerhabaPrimaryButton(Str.s(R.string.commonui_003), onRetry)
            } else CircularProgressIndicator(color = MerhabaPrimary)
        }
    }
}

/** Welcome plus the three acceptances. Continue stays disabled until all three are ticked. */
@Composable
fun MerhabaConsentScreen(onAccept: () -> Unit) {
    var tos by remember { mutableStateOf(false) }; var privacy by remember { mutableStateOf(false) }; var rules by remember { mutableStateOf(false) }
    MerhabaCanvas {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
            MerhabaScreenHeader(Str.s(R.string.merhabaauthui_002), subtitle = Str.s(R.string.merhabaonboard_055))
            Spacer(Modifier.height(16.dp))
            FeatureRow(Icons.Filled.PlayArrow, Str.s(R.string.merhabaonboard_056), Str.s(R.string.merhabaonboard_057))
            FeatureRow(Icons.Filled.Lock, Str.s(R.string.merhabaonboard_058), Str.s(R.string.merhabaonboard_059))
            FeatureRow(Icons.Filled.Notifications, Str.s(R.string.merhabahomescr_005), Str.s(R.string.merhabaonboard_060))
            Spacer(Modifier.height(16.dp))
            GlassCard {
                Check(Str.s(R.string.merhabaonboard_061), tos) { tos = it }
                Check(Str.s(R.string.merhabaonboard_062), privacy) { privacy = it }
                Check(Str.s(R.string.merhabaonboard_063), rules) { rules = it }
            }
            Spacer(Modifier.height(10.dp))
            Text(MerhabaConfig.LEGAL_DRAFT_NOTE, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            MerhabaPrimaryButton(Str.s(R.string.merhabaonboard_064), onAccept, enabled = tos && privacy && rules)
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun FeatureRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, body: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(MerhabaPrimary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = MerhabaPrimary, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(body, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Check(label: String, on: Boolean, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox, onValueChange = set), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(on, null); Spacer(Modifier.width(8.dp)); Text(label, fontSize = 15.sp)
    }
}

/** Support: one contact address from config. Opens the mail app; nothing is sent from here. */
@Composable
fun MerhabaSupportScreen(onMail: (String) -> Unit, onBack: () -> Unit) {
    MerhabaScreen(Str.s(R.string.merhabahomescr_001), onBack = onBack) {
        MerhabaEmptyState(Icons.Filled.MailOutline, Str.s(R.string.merhabaonboard_065), Str.s(R.string.merhabaonboard_066))
        GlassCard {
            Text(Str.s(R.string.merhabaonboard_067), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(MerhabaConfig.SUPPORT_EMAIL, fontWeight = FontWeight.SemiBold, color = MerhabaPrimary)
        }
        Spacer(Modifier.height(14.dp))
        MerhabaPrimaryButton(Str.s(R.string.merhabaonboard_068), { onMail(MerhabaConfig.SUPPORT_EMAIL) }, icon = Icons.Filled.Email)
    }
}
