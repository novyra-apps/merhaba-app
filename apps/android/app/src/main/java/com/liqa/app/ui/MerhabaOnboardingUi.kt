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
                MerhabaBrandMark(tagline = "مكالمات فيديو مع ناس جدد", large = true)
            }
            Spacer(Modifier.height(28.dp))
            if (offline) {
                Text("ما قدرنا نتصل بالسيرفر. تأكد من الإنترنت وجرّب مرة ثانية.", textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                MerhabaPrimaryButton("إعادة المحاولة", onRetry)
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
            MerhabaScreenHeader("أهلاً بك في مرحبا", subtitle = "دردشة فيديو عشوائية مع أشخاص جدد. للبالغين فقط (18+).")
            Spacer(Modifier.height(16.dp))
            FeatureRow(Icons.Filled.PlayArrow, "الكاميرا والمايك بس أثناء المكالمة", "ولا نسجّل المكالمات أبداً")
            FeatureRow(Icons.Filled.Lock, "أمان أولاً", "إبلاغ وحظر بأي لحظة، وإشراف على المخالفات")
            FeatureRow(Icons.Filled.Notifications, "الإشعارات", "نحتاج إذنها لنخبرك بطلبات الصداقة وقرارات الإشراف")
            Spacer(Modifier.height(16.dp))
            GlassCard {
                Check("أوافق على شروط الاستخدام", tos) { tos = it }
                Check("أوافق على سياسة الخصوصية", privacy) { privacy = it }
                Check("ألتزم بإرشادات المجتمع: لا تحرش، لا عري، لا قاصرين، لا احتيال", rules) { rules = it }
            }
            Spacer(Modifier.height(10.dp))
            Text(MerhabaConfig.LEGAL_DRAFT_NOTE, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            MerhabaPrimaryButton("متابعة", onAccept, enabled = tos && privacy && rules)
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
    MerhabaScreen("الدعم", onBack = onBack) {
        MerhabaEmptyState(Icons.Filled.MailOutline, "نحنا هون للمساعدة", "لأي مشكلة أو سؤال راسلنا على البريد، ومنرد بأقرب وقت.")
        GlassCard {
            Text("بريد الدعم", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(MerhabaConfig.SUPPORT_EMAIL, fontWeight = FontWeight.SemiBold, color = MerhabaPrimary)
        }
        Spacer(Modifier.height(14.dp))
        MerhabaPrimaryButton("إرسال بريد", { onMail(MerhabaConfig.SUPPORT_EMAIL) }, icon = Icons.Filled.Email)
    }
}
