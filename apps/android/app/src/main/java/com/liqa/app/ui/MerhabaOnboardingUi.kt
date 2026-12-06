package com.liqa.app.ui

import androidx.compose.foundation.layout.*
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
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        MerhabaBrandMark(tagline = "مكالمات فيديو مع ناس جدد", large = true)
        Spacer(Modifier.height(28.dp))
        if (offline) {
            Text("ما قدرنا نتصل بالسيرفر. تأكد من الإنترنت وجرّب مرة ثانية.", textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            MerhabaPrimaryButton("إعادة المحاولة", onRetry)
        } else CircularProgressIndicator(color = MerhabaPrimary)
    }
}

/** Welcome plus the three acceptances. Continue stays disabled until all three are ticked. */
@Composable
fun MerhabaConsentScreen(onAccept: () -> Unit) {
    var tos by remember { mutableStateOf(false) }; var privacy by remember { mutableStateOf(false) }; var rules by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MerhabaScreenHeader("أهلاً بك في مرحبا", subtitle = "دردشة فيديو عشوائية مع أشخاص جدد. للبالغين فقط (18+).")
        Text("تُستخدم الكاميرا والميكروفون فقط أثناء المكالمة، ولا نسجّل المكالمات.")
        Text("نحتاج إذن الإشعارات لنخبرك بقرارات الإشراف على حسابك.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        MerhabaCard {
            Check("أوافق على شروط الاستخدام", tos) { tos = it }
            Check("أوافق على سياسة الخصوصية", privacy) { privacy = it }
            Check("ألتزم بإرشادات المجتمع: لا تحرش، لا عري، لا قاصرين، لا احتيال", rules) { rules = it }
        }
        Text(MerhabaConfig.LEGAL_DRAFT_NOTE, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        MerhabaPrimaryButton("متابعة", onAccept, enabled = tos && privacy && rules)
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
        MerhabaCard {
            Text("لأي مشكلة أو سؤال راسلنا على:")
            Spacer(Modifier.height(6.dp))
            Text(MerhabaConfig.SUPPORT_EMAIL, fontWeight = FontWeight.SemiBold, color = MerhabaPrimary)
        }
        Spacer(Modifier.height(12.dp))
        MerhabaPrimaryButton("إرسال بريد", { onMail(MerhabaConfig.SUPPORT_EMAIL) })
    }
}
