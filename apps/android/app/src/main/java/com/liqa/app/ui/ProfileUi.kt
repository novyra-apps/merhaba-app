package com.liqa.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.*

/** Shared by first-run setup and "edit profile". Birth date is asked once and is locked on the server afterwards. */
@Composable
fun ProfileForm(
    title: String,
    subtitle: String,
    initialName: String,
    initialBirth: String,
    birthLocked: Boolean,
    initialGender: String,
    initialInterests: List<String>,
    initialCountry: String?, initialCountrySource: String,
    initialLanguage: String?, initialLanguageSource: String,
    error: String?, saving: Boolean, submitLabel: String,
    onSubmit: (name: String, birthDate: String, gender: String, interests: List<String>, country: String?, countrySource: String, language: String?, languageSource: String) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    val b = AgeRules.parse(initialBirth)
    var day by remember { mutableStateOf(b?.d?.toString() ?: "") }
    var month by remember { mutableStateOf(b?.m?.toString() ?: "") }
    var year by remember { mutableStateOf(b?.y?.toString() ?: "") }
    var gender by remember { mutableStateOf(initialGender.takeIf { it == "male" || it == "female" } ?: "") }
    var interests by remember { mutableStateOf(initialInterests.joinToString("، ")) }
    var country by remember { mutableStateOf(initialCountry) }
    var countrySource by remember { mutableStateOf(initialCountrySource) }
    var language by remember { mutableStateOf(initialLanguage) }
    var languageSource by remember { mutableStateOf(initialLanguageSource) }
    var pick by remember { mutableStateOf("") }
    val birth = if (day.isNotBlank() && month.isNotBlank() && year.length == 4) AgeRules.format(year.toIntOrNull() ?: 0, month.toIntOrNull() ?: 0, day.toIntOrNull() ?: 0) else ""
    val ready = name.isNotBlank() && birth.isNotEmpty() && gender.isNotEmpty() && !saving

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Spacer(Modifier.height(12.dp))
        Text(title, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(value = name, onValueChange = { name = it.take(24) }, label = { Text("الاسم المعروض") }, singleLine = true, modifier = Modifier.fillMaxWidth())

        Text("تاريخ الميلاد (للتحقق أنك +18، يظهر عمرك فقط)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val kb = KeyboardOptions(keyboardType = KeyboardType.Number)
            OutlinedTextField(value = day, onValueChange = { if (!birthLocked) day = it.filter(Char::isDigit).take(2) }, label = { Text("اليوم") }, singleLine = true, enabled = !birthLocked, keyboardOptions = kb, modifier = Modifier.weight(1f))
            OutlinedTextField(value = month, onValueChange = { if (!birthLocked) month = it.filter(Char::isDigit).take(2) }, label = { Text("الشهر") }, singleLine = true, enabled = !birthLocked, keyboardOptions = kb, modifier = Modifier.weight(1f))
            OutlinedTextField(value = year, onValueChange = { if (!birthLocked) year = it.filter(Char::isDigit).take(4) }, label = { Text("السنة") }, singleLine = true, enabled = !birthLocked, keyboardOptions = kb, modifier = Modifier.weight(1.3f))
        }
        if (birthLocked) Text("لا يمكن تغيير تاريخ الميلاد بعد حفظه.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Text("الجنس", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = gender == "male", onClick = { gender = "male" }, label = { Text("ذكر") })
            FilterChip(selected = gender == "female", onClick = { gender = "female" }, label = { Text("أنثى") })
        }

        OutlinedTextField(value = interests, onValueChange = { interests = it.take(300) }, label = { Text("الاهتمامات (افصل بفاصلة)") }, modifier = Modifier.fillMaxWidth())

        SectionCard {
            Text("البلد واللغة (لتحسين المطابقة)", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = { pick = "country" }, modifier = Modifier.fillMaxWidth()) { Text("البلد: " + countryName(country)) }
            InferredNote(countrySource)
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = { pick = "lang" }, modifier = Modifier.fillMaxWidth()) { Text("اللغة: " + (language?.let { LocaleInference.languageName(it) } ?: "غير محددة")) }
            InferredNote(languageSource)
        }

        if (error != null) Text(error, color = MaterialTheme.colorScheme.tertiary, fontSize = 14.sp)
        Button(
            onClick = { onSubmit(name.trim(), birth, gender, interests.split("،", ",", "\n").map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(12), country, countrySource, language, languageSource) },
            enabled = ready, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
        ) { Text(if (saving) "جارٍ الحفظ..." else submitLabel, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
    }
    if (pick == "country") SinglePickDialog("اختر بلدك", LocaleInference.countries(), country, { country = it; countrySource = "user"; pick = "" }, { pick = "" })
    if (pick == "lang") SinglePickDialog("اختر لغتك", LocaleInference.CommonLanguages.map { it to LocaleInference.languageName(it) }, language, { language = it; languageSource = "user"; pick = "" }, { pick = "" })
}

@Composable
fun SinglePickDialog(title: String, options: List<Pair<String, String>>, selected: String?, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, confirmButton = {}, dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
        text = {
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(options, key = { it.first }) { (k, label) ->
                    TextButton(onClick = { onPick(k) }, modifier = Modifier.fillMaxWidth()) { Text(if (k == selected) "✓ $label" else label, fontSize = 15.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start) }
                }
            }
        })
}

@Composable
fun ProfileView(
    me: MyProfile?, avatar: ImageBitmap?, localName: String,
    onBack: () -> Unit, onPickPhoto: () -> Unit, onEdit: () -> Unit, onSettings: () -> Unit, onDeleteData: () -> Unit,
) {
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        ScreenTitle("الملف الشخصي", onBack)
        Column(Modifier.padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Avatar(me?.displayName ?: localName, avatar, 96.dp)
            TextButton(onClick = onPickPhoto) { Text("تغيير الصورة") }
            Text(me?.displayName ?: localName, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (me != null) {
                Text("${genderName(me.gender)} · ${me.age} سنة · ${countryName(me.country)}", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SectionCard {
                    Text("الاهتمامات", fontWeight = FontWeight.SemiBold)
                    Text(if (me.interests.isEmpty()) "لم تضف اهتمامات" else me.interests.joinToString("، "), fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("البلد: ${countryName(me.country)}", fontSize = 14.sp); InferredNote(me.countrySource)
                    Spacer(Modifier.height(4.dp))
                    Text("اللغة: " + (me.language?.let { LocaleInference.languageName(it) } ?: "غير محددة"), fontSize = 14.sp); InferredNote(me.languageSource)
                }
            } else Text("تعذر تحميل ملفك من الخادم.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = onEdit, enabled = me != null, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("تعديل الملف") }
            OutlinedButton(onClick = onSettings, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("الإعدادات") }
            OutlinedButton(onClick = { confirm = true }, enabled = me != null, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("حذف بياناتي من الخادم") }
            Text("الحذف يزيل ملفك وصورك ومنشوراتك ورسائلك وصداقاتك. تبقى سجلات الإبلاغ والإيقاف لأسباب أمنية.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("حذف بياناتك؟") },
        text = { Text("سيُحذف ملفك وصورك ومنشوراتك ورسائلك وصداقاتك نهائياً من الخادم. لا يمكن التراجع.") },
        confirmButton = { TextButton(onClick = { confirm = false; onDeleteData() }) { Text("احذف") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("إلغاء") } })
}

@Composable
fun CoinsView(coins: Int, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        ScreenTitle("العملات", onBack)
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("$coins", fontSize = 56.sp, fontWeight = FontWeight.Bold, color = LiqaGold)
            Text("رصيدك الحالي على هذا الهاتف", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SectionCard {
                Text("لا توجد عمليات شراء", fontWeight = FontWeight.SemiBold)
                Text("شراء العملات غير متاح، ولا يوجد أي دفع في هذه النسخة. الرصيد المعروض تجريبي ومحلي ولا يُستخدم في أي ميزة حالياً.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun NotificationsView(notices: Notices, state: Load, images: Map<String, ImageBitmap>, onBack: () -> Unit, onRefresh: () -> Unit, onNeedAvatar: (String) -> Unit) {
    var tab by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        ScreenTitle("الإشعارات", onBack)
        SubTabs(listOf("النشاط", "المطوّر"), tab) { tab = it }
        if (tab == 0) {
            StateBox(state, notices.items.isEmpty(), "لا إشعارات بعد.", onRefresh) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(notices.items, key = { it.id }) { n ->
                        n.actor?.let { a -> LaunchedEffect(a.id) { onNeedAvatar(a.id) } }
                        SectionCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Avatar(n.actor?.displayName ?: "?", images["u:${n.actor?.id}"], 38.dp); Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(noticeText(n), fontSize = 14.sp, fontWeight = if (n.read) FontWeight.Normal else FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            StateBox(state, notices.developer.isEmpty(), "لا إشعارات من المطوّر حالياً.", onRefresh) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(notices.developer, key = { it.id }) { d -> SectionCard { Text(d.title, fontWeight = FontWeight.SemiBold); Text(d.body, fontSize = 13.sp) } }
                }
            }
        }
    }
}

fun noticeText(n: Notice): String {
    val who = n.actor?.displayName ?: "مستخدم"
    return when (n.kind) {
        "friend_request" -> "$who أرسل لك طلب صداقة"
        "friend_accepted" -> "$who قبل طلب الصداقة"
        "like" -> "$who أعجبه منشورك"
        "comment" -> "$who علّق على منشورك"
        else -> "إشعار جديد"
    }
}
