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
        Text("مرحبا", fontSize = 40.sp, fontWeight = FontWeight.Bold)
        Text("MERHABA", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        if (offline) {
            Text("ما قدرنا نتصل بالسيرفر. تأكد من الإنترنت وجرّب مرة ثانية.", textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onRetry) { Text("إعادة المحاولة") }
        } else CircularProgressIndicator()
    }
}

/** Welcome plus the three acceptances. Continue stays disabled until all three are ticked. */
@Composable
fun MerhabaConsentScreen(onAccept: () -> Unit) {
    var tos by remember { mutableStateOf(false) }; var privacy by remember { mutableStateOf(false) }; var rules by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("أهلاً بك في مرحبا", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text("دردشة فيديو عشوائية مع أشخاص جدد. للبالغين فقط (18+). تُستخدم الكاميرا والميكروفون فقط أثناء المكالمة، ولا نسجّل المكالمات.")
        Text("نحتاج إذن الإشعارات لنخبرك بقرارات الإشراف على حسابك.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Check("أوافق على شروط الاستخدام", tos) { tos = it }
        Check("أوافق على سياسة الخصوصية", privacy) { privacy = it }
        Check("ألتزم بإرشادات المجتمع: لا تحرش، لا عري، لا قاصرين، لا احتيال", rules) { rules = it }
        Text(MerhabaConfig.LEGAL_DRAFT_NOTE, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = onAccept, enabled = tos && privacy && rules, modifier = Modifier.fillMaxWidth()) { Text("متابعة") }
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
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("الدعم", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("لأي مشكلة أو سؤال راسلنا على:")
        Text(MerhabaConfig.SUPPORT_EMAIL, fontWeight = FontWeight.SemiBold)
        Button(onClick = { onMail(MerhabaConfig.SUPPORT_EMAIL) }, modifier = Modifier.fillMaxWidth()) { Text("إرسال بريد") }
        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("رجوع") }
    }
}
