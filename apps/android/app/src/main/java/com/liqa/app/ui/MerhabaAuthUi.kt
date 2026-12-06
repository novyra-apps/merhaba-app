package com.liqa.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    MerhabaCanvas {
        Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(72.dp))
            MerhabaBrandMark(tagline = "تعرّف على ناس جدد بمكالمة فيديو عشوائية", large = true)
            Spacer(Modifier.weight(1f))
            GlassCard {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).toggleable(value = age, role = Role.Checkbox, onValueChange = { age = it }).padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = age, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = MerhabaPrimary, checkmarkColor = androidx.compose.ui.graphics.Color(0xFF06251D)))
                    Spacer(Modifier.width(8.dp))
                    Text("أؤكد أن عمري 18 سنة أو أكثر", fontSize = 15.sp)
                }
                Spacer(Modifier.height(12.dp))
                MerhabaPrimaryButton("المتابعة بحساب Google", { onGoogle(age) }, enabled = age, busy = busy)
                if (error != null) { Spacer(Modifier.height(10.dp)); Text(error, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
            }
            Spacer(Modifier.height(16.dp))
            Text("هذه مسودة سياسات لم تُراجع قانونيا. تسجيل الدخول بحساب Google فقط.", fontSize = 12.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))
        }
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
    MerhabaCanvas {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MerhabaScreenHeader(if (firstTime) "أكمل ملفك الشخصي" else "ملفي الشخصي", onBack = null)
            Spacer(Modifier.height(4.dp))
            // Hero: ring avatar + current facts
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                MerhabaRingAvatar(profile.displayName, null, 84)
                Spacer(Modifier.height(10.dp))
                Text(profile.displayName.ifBlank { "بدون اسم" }, style = MaterialTheme.typography.titleLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    profile.country?.let { MerhabaBadge(countryName(it), MerhabaPrimary) }
                    profile.language?.let { MerhabaBadge(it, MerhabaGold) }
                    profile.gender?.let { MerhabaBadge(genderName(it), MerhabaMuted) }
                }
            }
            Spacer(Modifier.height(8.dp))
            MerhabaSectionTitle("معلومات أساسية")
            OutlinedTextField(name, { name = it.take(40) }, label = { Text("الاسم") }, singleLine = true, leadingIcon = { Icon(Icons.Filled.Person, null) }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(bio, { bio = it.take(280) }, label = { Text("نبذة (اختياري)") }, leadingIcon = { Icon(Icons.Filled.Edit, null) }, modifier = Modifier.fillMaxWidth())
            MerhabaSectionTitle("الموقع واللغة")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(country, { country = it.take(2).uppercase() }, label = { Text("البلد (TR)") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(language, { language = it.take(3).lowercase() }, label = { Text("اللغة (ar)") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            MerhabaSectionTitle("الجنس والخصوصية")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("male" to "ذكر", "female" to "أنثى", "other" to "آخر").forEach { (k, l) ->
                    FilterChip(selected = gender == k, onClick = { gender = k }, label = { Text(l) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("أظهر جنسي للآخرين", fontSize = 14.sp)
                    Text("إذا أطفيتها ما بيشوفها أحد بملفك", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = visible, onCheckedChange = { visible = it }, colors = SwitchDefaults.colors(checkedTrackColor = MerhabaPrimary))
            }
            MerhabaSectionTitle("الاهتمامات")
            OutlinedTextField(interests, { interests = it.take(200) }, label = { Text("الاهتمامات (مفصولة بفاصلة)") }, leadingIcon = { Icon(Icons.Filled.Star, null) }, modifier = Modifier.fillMaxWidth())
            if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(4.dp))
            MerhabaPrimaryButton("حفظ", {
                onInterests(interests.split(',', '،').map { it.trim() }.filter { it.isNotEmpty() })
                onSave(JSONObject().put("displayName", name.trim()).put("bio", if (bio.isBlank()) JSONObject.NULL else bio.trim())
                    .put("country", country).put("language", language).put("gender", gender).put("genderVisible", visible))
            }, enabled = valid, icon = Icons.Filled.Check)
            if (onBack != null) TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("رجوع") }
            if (!firstTime) {
                MerhabaGhostButton("تسجيل الخروج", onSignOut, icon = Icons.Filled.ExitToApp)
                TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) { Text("حذف حسابي", color = MaterialTheme.colorScheme.error) }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false },
        title = { Text("حذف الحساب؟") }, text = { Text("سيتوقف حسابك فوراً. عندك 14 يوماً ليرجع إذا سجّلت الدخول بجوجل، وبعدها تُمسح بياناتك نهائياً.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("احذف") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("إلغاء") } })
}
