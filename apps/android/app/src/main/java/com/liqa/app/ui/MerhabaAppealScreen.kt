package com.liqa.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.MState

/** Shown after a sign-in is refused because the account is restricted. Lists the active restriction and takes one appeal. */
@Composable
fun MerhabaAppealScreen(state: MState.Restricted, error: String?, onAppeal: (sanctionId: String, reason: String) -> Unit, onBack: () -> Unit) {
    var why by remember { mutableStateOf("") }
    val s = state.sanctions.firstOrNull()
    Column(Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
        Text("حسابك مقيّد", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        if (s != null) {
            Text("السبب: ${s.reason}")
            if (s.expiresAt != null) Text("ينتهي: ${s.expiresAt.take(16).replace('T', ' ')}")
        } else Text("لا نقدر نعرض تفاصيل التقييد الآن.")
        Spacer(Modifier.height(16.dp))
        if (state.sent) Text("وصلنا اعتراضك وسنراجعه.")
        else if (s != null) {
            OutlinedTextField(why, { why = it.take(2000) }, label = { Text("لماذا تعتقد أن القرار خاطئ؟") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
            Spacer(Modifier.height(8.dp))
            Button(onClick = { onAppeal(s.id, why) }, enabled = why.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("إرسال الاعتراض") }
        }
        if (error != null) { Spacer(Modifier.height(8.dp)); Text(error, color = MaterialTheme.colorScheme.error) }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("رجوع") }
    }
}
