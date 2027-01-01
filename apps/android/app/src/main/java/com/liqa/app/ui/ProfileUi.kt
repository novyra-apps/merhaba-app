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
import com.liqa.app.Str
import com.liqa.app.R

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
    var interests by remember { mutableStateOf(initialInterests.joinToString(Str.s(R.string.list_sep))) }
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
        OutlinedTextField(value = name, onValueChange = { name = it.take(24) }, label = { Text(Str.s(R.string.profileui_001)) }, singleLine = true, modifier = Modifier.fillMaxWidth())

        Text(Str.s(R.string.profileui_002), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val kb = KeyboardOptions(keyboardType = KeyboardType.Number)
            OutlinedTextField(value = day, onValueChange = { if (!birthLocked) day = it.filter(Char::isDigit).take(2) }, label = { Text(Str.s(R.string.merhabaonboard_035)) }, singleLine = true, enabled = !birthLocked, keyboardOptions = kb, modifier = Modifier.weight(1f))
            OutlinedTextField(value = month, onValueChange = { if (!birthLocked) month = it.filter(Char::isDigit).take(2) }, label = { Text(Str.s(R.string.merhabaonboard_036)) }, singleLine = true, enabled = !birthLocked, keyboardOptions = kb, modifier = Modifier.weight(1f))
            OutlinedTextField(value = year, onValueChange = { if (!birthLocked) year = it.filter(Char::isDigit).take(4) }, label = { Text(Str.s(R.string.merhabaonboard_037)) }, singleLine = true, enabled = !birthLocked, keyboardOptions = kb, modifier = Modifier.weight(1.3f))
        }
        if (birthLocked) Text(Str.s(R.string.social_005), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Text(Str.s(R.string.matchingui_009), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = gender == "male", onClick = { gender = "male" }, label = { Text(Str.s(R.string.peerinfo_001)) })
            FilterChip(selected = gender == "female", onClick = { gender = "female" }, label = { Text(Str.s(R.string.peerinfo_002)) })
        }

        OutlinedTextField(value = interests, onValueChange = { interests = it.take(300) }, label = { Text(Str.s(R.string.profileui_003)) }, modifier = Modifier.fillMaxWidth())

        SectionCard {
            Text(Str.s(R.string.profileui_004), fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = { pick = "country" }, modifier = Modifier.fillMaxWidth()) { Text(Str.s(R.string.profileui_005) + countryName(country)) }
            InferredNote(countrySource)
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = { pick = "lang" }, modifier = Modifier.fillMaxWidth()) { Text(Str.s(R.string.profileui_006) + (language?.let { LocaleInference.languageName(it) } ?: Str.s(R.string.profileui_007))) }
            InferredNote(languageSource)
        }

        if (error != null) Text(error, color = MaterialTheme.colorScheme.tertiary, fontSize = 14.sp)
        Button(
            onClick = { onSubmit(name.trim(), birth, gender, interests.split(Str.s(R.string.list_sep_nospace), ",", "\n").map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(12), country, countrySource, language, languageSource) },
            enabled = ready, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
        ) { Text(if (saving) Str.s(R.string.profileui_008) else submitLabel, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
    }
    if (pick == "country") SinglePickDialog(Str.s(R.string.merhabaauthui_031), LocaleInference.countries(), country, { country = it; countrySource = "user"; pick = "" }, { pick = "" })
    if (pick == "lang") SinglePickDialog(Str.s(R.string.merhabaauthui_032), LocaleInference.CommonLanguages.map { it to LocaleInference.languageName(it) }, language, { language = it; languageSource = "user"; pick = "" }, { pick = "" })
}

@Composable
fun SinglePickDialog(title: String, options: List<Pair<String, String>>, selected: String?, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, confirmButton = {}, dismissButton = { TextButton(onClick = onDismiss) { Text(Str.s(R.string.callui_050)) } },
        text = {
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(options) { (k, label) ->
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
        ScreenTitle(Str.s(R.string.callui_023), onBack)
        Column(Modifier.padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Avatar(me?.displayName ?: localName, avatar, 96.dp)
            TextButton(onClick = onPickPhoto) { Text(Str.s(R.string.profileui_009)) }
            Text(me?.displayName ?: localName, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (me != null) {
                Text(Str.f(R.string.fmt_profile_line, genderName(me.gender), Str.f(R.string.fmt_years, me.age), countryName(me.country)), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SectionCard {
                    Text(Str.s(R.string.merhabaauthui_025), fontWeight = FontWeight.SemiBold)
                    Text(if (me.interests.isEmpty()) Str.s(R.string.profileui_010) else me.interests.joinToString(Str.s(R.string.list_sep)), fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(Str.f(R.string.fmt_country_line, countryName(me.country)), fontSize = 14.sp); InferredNote(me.countrySource)
                    Spacer(Modifier.height(4.dp))
                    Text(Str.s(R.string.profileui_006) + (me.language?.let { LocaleInference.languageName(it) } ?: Str.s(R.string.profileui_007)), fontSize = 14.sp); InferredNote(me.languageSource)
                }
            } else Text(Str.s(R.string.profileui_011), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = onEdit, enabled = me != null, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text(Str.s(R.string.merhabamyprofi_007)) }
            OutlinedButton(onClick = onSettings, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text(Str.s(R.string.merhabaauthui_028)) }
            OutlinedButton(onClick = { confirm = true }, enabled = me != null, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text(Str.s(R.string.profileui_012)) }
            Text(Str.s(R.string.profileui_013), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text(Str.s(R.string.profileui_014)) },
        text = { Text(Str.s(R.string.profileui_015)) },
        confirmButton = { TextButton(onClick = { confirm = false; onDeleteData() }) { Text(Str.s(R.string.merhabaauthui_035)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(Str.s(R.string.callui_050)) } })
}

@Composable
fun CoinsView(coins: Int, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        ScreenTitle(Str.s(R.string.merhabahomescr_003), onBack)
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("$coins", fontSize = 56.sp, fontWeight = FontWeight.Bold, color = LiqaGold)
            Text(Str.s(R.string.profileui_016), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SectionCard {
                Text(Str.s(R.string.profileui_017), fontWeight = FontWeight.SemiBold)
                Text(Str.s(R.string.profileui_018), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun NotificationsView(notices: Notices, state: Load, images: Map<String, ImageBitmap>, onBack: () -> Unit, onRefresh: () -> Unit, onNeedAvatar: (String) -> Unit) {
    var tab by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        ScreenTitle(Str.s(R.string.merhabahomescr_005), onBack)
        SubTabs(listOf(Str.s(R.string.profileui_019), Str.s(R.string.profileui_020)), tab) { tab = it }
        if (tab == 0) {
            StateBox(state, notices.items.isEmpty(), Str.s(R.string.profileui_021), onRefresh) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(notices.items) { n ->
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
            StateBox(state, notices.developer.isEmpty(), Str.s(R.string.profileui_022), onRefresh) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(notices.developer) { d -> SectionCard { Text(d.title, fontWeight = FontWeight.SemiBold); Text(d.body, fontSize = 13.sp) } }
                }
            }
        }
    }
}

fun noticeText(n: Notice): String {
    val who = n.actor?.displayName ?: Str.s(R.string.merhabasocials_004)
    return when (n.kind) {
        "friend_request" -> Str.f(R.string.fmt_notice_friend_request, who)
        "friend_accepted" -> Str.f(R.string.fmt_notice_friend_accept, who)
        "like" -> Str.f(R.string.fmt_notice_like, who)
        "comment" -> Str.f(R.string.fmt_notice_comment, who)
        else -> Str.s(R.string.profileui_023)
    }
}
