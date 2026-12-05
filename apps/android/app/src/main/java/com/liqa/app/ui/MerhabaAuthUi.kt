package com.liqa.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.MProfile
import org.json.JSONObject

/** Google-only sign-in with the 18+ declaration. The button stays disabled until the box is ticked. */
@Composable
fun MerhabaSignInScreen(busy: Boolean, error: String?, onGoogle: (age18: Boolean) -> Unit) {
    var age by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("مرحبا", fontSize = 34.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("تعرّف على ناس جدد بمكالمة فيديو", textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(28.dp))
        Row(Modifier.toggleable(value = age, role = Role.Checkbox, onValueChange = { age = it }), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = age, onCheckedChange = null)
            Spacer(Modifier.width(8.dp))
            Text("أؤكد أن عمري 18 سنة أو أكثر", fontSize = 15.sp)
        }
        Spacer(Modifier.height(12.dp))
        Button(onClick = { onGoogle(age) }, enabled = age && !busy, modifier = Modifier.fillMaxWidth()) {
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("المتابعة بحساب Google")
        }
        if (error != null) { Spacer(Modifier.height(12.dp)); Text(error, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }
        Spacer(Modifier.height(20.dp))
        Text("هذه مسودة سياسات لم تُراجع قانونيا. تسجيل الدخول بحساب Google فقط.", fontSize = 12.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Edit profile. Sends only what is valid; the server re-validates everything. */
@Composable
fun MerhabaProfileScreen(profile: MProfile, error: String?, firstTime: Boolean, onSave: (JSONObject) -> Unit, onSignOut: () -> Unit, onDelete: () -> Unit, onBack: (() -> Unit)? = null, onInterests: (List<String>) -> Unit = {}) {
    var interests by remember { mutableStateOf(profile.prefs?.interests?.joinToString("، ") ?: "") }
    var name by remember { mutableStateOf(profile.displayName) }
    var bio by remember { mutableStateOf(profile.bio ?: "") }
    var country by remember { mutableStateOf(profile.country ?: "") }
    var language by remember { mutableStateOf(profile.language ?: "") }
    var gender by remember { mutableStateOf(profile.gender) }
    var visible by remember { mutableStateOf(profile.genderVisible) }
    var confirmDelete by remember { mutableStateOf(false) }
    val valid = name.isNotBlank() && country.length == 2 && language.length in 2..3 && gender != null
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(if (firstTime) "أكمل ملفك الشخصي" else "ملفي الشخصي", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(name, { name = it.take(40) }, label = { Text("الاسم") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(bio, { bio = it.take(280) }, label = { Text("نبذة (اختياري)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(country, { country = it.take(2).uppercase() }, label = { Text("رمز البلد (مثل TR)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(language, { language = it.take(3).lowercase() }, label = { Text("اللغة (مثل ar)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("male" to "ذكر", "female" to "أنثى", "other" to "آخر").forEach { (k, l) ->
                FilterChip(selected = gender == k, onClick = { gender = k }, label = { Text(l) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = visible, onCheckedChange = { visible = it })
            Spacer(Modifier.width(8.dp)); Text("أظهر جنسي للآخرين", fontSize = 14.sp)
        }
        OutlinedTextField(interests, { interests = it.take(200) }, label = { Text("الاهتمامات (مفصولة بفاصلة)") }, modifier = Modifier.fillMaxWidth())
        if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
        Button(onClick = {
            onInterests(interests.split(',', '،').map { it.trim() }.filter { it.isNotEmpty() })
            onSave(JSONObject().put("displayName", name.trim()).put("bio", if (bio.isBlank()) JSONObject.NULL else bio.trim())
                .put("country", country).put("language", language).put("gender", gender).put("genderVisible", visible))
        }, enabled = valid, modifier = Modifier.fillMaxWidth()) { Text("حفظ") }
        if (onBack != null) TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("رجوع") }
        if (!firstTime) {
            OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) { Text("تسجيل الخروج") }
            TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) { Text("حذف حسابي", color = MaterialTheme.colorScheme.error) }
        }
    }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false },
        title = { Text("حذف الحساب؟") }, text = { Text("سيتوقف حسابك فوراً. عندك 14 يوماً ليرجع إذا سجّلت الدخول بجوجل، وبعدها تُمسح بياناتك نهائياً.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("احذف") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("إلغاء") } })
}
