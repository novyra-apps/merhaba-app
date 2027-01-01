package com.liqa.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import kotlinx.coroutines.withContext
import com.liqa.app.loadProfilePhoto
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.MProfile
import com.liqa.app.flagEmoji
import org.json.JSONObject
import com.liqa.app.Str
import com.liqa.app.R

/** Google-only sign-in with the 18+ declaration. The button stays disabled until the box is ticked. */
@Composable
fun MerhabaSignInScreen(busy: Boolean, error: String?, notice: String? = null, onGoogle: (age18: Boolean) -> Unit) {
    var age by remember { mutableStateOf(false) }
    MerhabaCanvas {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(52.dp))
            MerhabaBrandMark(tagline = Str.s(R.string.merhabaauthui_001), large = true)
            Spacer(Modifier.height(30.dp))
            MerhabaCard {
                Text(
                    Str.s(R.string.merhabaauthui_002),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MerhabaInk,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    Str.s(R.string.merhabaauthui_003),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MerhabaInk.copy(alpha = 0.75f),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(14.dp))
                GooglePill(enabled = age && !busy, busy = busy) { onGoogle(age) }
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).toggleable(value = age, role = Role.Checkbox, onValueChange = { age = it }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = age, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = MerhabaPrimary, checkmarkColor = MerhabaInk))
                    Spacer(Modifier.width(6.dp))
                    Text(Str.s(R.string.merhabaauthui_004), fontSize = 14.sp, color = MerhabaInk)
                }
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error, color = MerhabaDanger, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(), fontSize = 13.sp)
                }
                if (notice != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(notice, color = MerhabaPrimary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(6.dp))
                // Which build is on the phone, so a tester never has to be asked.
                Text(
                    Str.s(R.string.merhabaauthui_005) + com.liqa.app.BuildConfig.VERSION_NAME,
                    fontSize = 11.sp, color = MerhabaInk.copy(alpha = 0.55f),
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    Str.s(R.string.merhabaauthui_006),
                    fontSize = 11.sp, color = MerhabaInk.copy(alpha = 0.6f),
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(1.5.dp).background(MerhabaInk.copy(alpha = 0.15f)))
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(Str.s(R.string.merhabaauthui_007), fontSize = 12.sp, color = MerhabaInk.copy(alpha = 0.75f))
                    Spacer(Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
                        listOf(MerhabaAccent, MerhabaPrimary, MerhabaDanger).forEach { c ->
                            Box(Modifier.size(26.dp).clip(CircleShape).background(c).border(2.dp, MerhabaCard, CircleShape))
                        }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Text(Str.s(R.string.merhabaauthui_008), color = MerhabaOnBg, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
        }
    }
}

/** The Google sign-in pill: cream, ink outline, hard shadow, the multicolour G. */
@Composable
private fun GooglePill(enabled: Boolean, busy: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp)) {
        if (enabled) Box(Modifier.matchParentSize().offset(x = 4.dp, y = 4.dp).background(MerhabaInk, shape))
        Row(
            Modifier.fillMaxWidth().height(56.dp).clip(shape).background(MerhabaCard)
                .border(2.5.dp, MerhabaInk, shape)
                .clickable(enabled = enabled, onClick = onClick),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MerhabaInk)
            else {
                Text(Str.s(R.string.merhabaauthui_009), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk)
                Spacer(Modifier.width(10.dp))
                Text("G", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF4285F4))
            }
        }
    }
}

/** Edit profile. Sends only what is valid; the server re-validates everything. */
@Composable
fun MerhabaProfileScreen(profile: MProfile, error: String?, firstTime: Boolean, onSave: (JSONObject) -> Unit, onSignOut: () -> Unit, onDelete: () -> Unit, onBack: (() -> Unit)? = null, onInterests: (List<String>) -> Unit = {}, onSettings: (() -> Unit)? = null, onUploadPhoto: ((ByteArray) -> Unit)? = null) {
    var interests by remember { mutableStateOf(profile.prefs?.interests?.joinToString(Str.s(R.string.list_sep)) ?: "") }
    var name by remember { mutableStateOf(profile.displayName) }
    var bio by remember { mutableStateOf(profile.bio ?: "") }
    var country by remember { mutableStateOf(profile.country ?: "") }
    var language by remember { mutableStateOf(profile.language ?: "") }
    var gender by remember { mutableStateOf(profile.gender) }
    var visible by remember { mutableStateOf(profile.genderVisible) }
    var confirmDelete by remember { mutableStateOf(false) }
    var pickCountry by remember { mutableStateOf(false) }
    // The photo comes from our server when one was uploaded, otherwise from Google.
    val photo by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, profile.profileImage) {
        value = withContext(kotlinx.coroutines.Dispatchers.IO) { loadProfilePhoto(profile.profileImage) }
    }
    var photoError by remember { mutableStateOf<String?>(null) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val pickPhoto = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && onUploadPhoto != null) {
            val bytes = try { ctx.contentResolver.openInputStream(uri)?.use { it.readNBytes(2_000_001) } } catch (t: Throwable) { null }
            when {
                bytes == null || bytes.isEmpty() -> photoError = Str.s(R.string.merhabaauthui_010)
                bytes.size > 2_000_000 -> photoError = Str.s(R.string.merhabaauthui_011)
                else -> { photoError = null; onUploadPhoto(bytes) }
            }
        }
    }
    var pickLang by remember { mutableStateOf(false) }
    val valid = name.isNotBlank() && country.length == 2 && language.length in 2..3 && gender != null
    MerhabaCanvas {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MerhabaScreenHeader(if (firstTime) Str.s(R.string.merhabaauthui_012) else Str.s(R.string.merhabaauthui_013), onBack = null)
            Spacer(Modifier.height(4.dp))
            // Hero card: avatar, name and the facts, as in the reference.
            MerhabaCard {
                // Centred hero: the photo is the person, so it gets the top of the card and the name
                // sits under it. The facts read as one quiet line, not as a paragraph.
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    MerhabaRingAvatar(profile.displayName, photo, 96)
                    Spacer(Modifier.height(10.dp))
                    Text(profile.displayName.ifBlank { Str.s(R.string.merhabaauthui_014) }, style = MaterialTheme.typography.headlineSmall, color = MerhabaInk, textAlign = TextAlign.Center)
                    val where = listOfNotNull(
                        profile.country?.let { countryName(it) },
                        profile.language?.let { langName(it) },
                    ).joinToString(" · ")
                    if (where.isNotBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Text(where, fontSize = 13.sp, color = MerhabaInk.copy(alpha = 0.7f), textAlign = TextAlign.Center)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        profile.country?.let { MerhabaBadge(flagEmoji(it) + " " + countryName(it), MerhabaPrimary) }
                        profile.gender?.let { MerhabaBadge(genderName(it), MerhabaCard) }
                        profile.birthYear?.let { y -> (java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) - y).takeIf { it in 18..120 }?.let { MerhabaBadge(Str.f(R.string.fmt_years, it), MerhabaCard) } }
                    }
                }
            }
            if (onUploadPhoto != null) {
                TextButton(onClick = { pickPhoto.launch("image/*") }, modifier = Modifier.fillMaxWidth()) { Text(Str.s(R.string.merhabaauthui_015), color = MerhabaPrimary) }
                photoError?.let { Text(it, color = MerhabaDanger, fontSize = 12.sp) }
            }
            Spacer(Modifier.height(4.dp))
            // The form lives on a cream card: text fields are transparent, so they need a light surface.
            MerhabaCard {
            MerhabaSectionTitle(Str.s(R.string.merhabaauthui_016), color = MerhabaInk)
            MerhabaFieldLabel(Str.s(R.string.merhabaauthui_017))
            OutlinedTextField(name, { name = it.take(40) }, singleLine = true, leadingIcon = { Icon(Icons.Filled.Person, null) }, modifier = Modifier.fillMaxWidth())
            MerhabaFieldLabel(Str.s(R.string.merhabaauthui_018))
            OutlinedTextField(bio, { bio = it.take(280) }, leadingIcon = { Icon(Icons.Filled.Edit, null) }, modifier = Modifier.fillMaxWidth())
            MerhabaSectionTitle(Str.s(R.string.merhabaauthui_019), color = MerhabaInk)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { pickCountry = true }, modifier = Modifier.weight(1f)) { Text(if (country.isBlank()) Str.s(R.string.merhabaauthui_020) else countryName(country)) }
                OutlinedButton(onClick = { pickLang = true }, modifier = Modifier.weight(1f)) { Text(if (language.isBlank()) Str.s(R.string.merhabaauthui_021) else langName(language)) }
            }
            MerhabaSectionTitle(Str.s(R.string.merhabaauthui_022), color = MerhabaInk)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("male" to Str.s(R.string.peerinfo_001), "female" to Str.s(R.string.peerinfo_002), "other" to Str.s(R.string.commonui_001)).forEach { (k, l) ->
                    FilterChip(selected = gender == k, onClick = { gender = k }, label = { Text(l) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(Str.s(R.string.merhabaauthui_023), fontSize = 14.sp, color = MerhabaInk)
                    Text(Str.s(R.string.merhabaauthui_024), fontSize = 12.sp, color = MerhabaInk.copy(alpha = 0.65f))
                }
                Switch(checked = visible, onCheckedChange = { visible = it }, colors = SwitchDefaults.colors(checkedTrackColor = MerhabaPrimary))
            }
            MerhabaSectionTitle(Str.s(R.string.merhabaauthui_025), color = MerhabaInk)
            MerhabaFieldLabel(Str.s(R.string.merhabaauthui_026))
            OutlinedTextField(interests, { interests = it.take(200) }, leadingIcon = { Icon(Icons.Filled.Star, null) }, modifier = Modifier.fillMaxWidth())
            }
            if (error != null) Text(error, color = MerhabaDanger, fontSize = 13.sp)
            Spacer(Modifier.height(4.dp))
            MerhabaPrimaryButton(Str.s(R.string.merhabaauthui_027), {
                onInterests(interests.split(',', '،').map { it.trim() }.filter { it.isNotEmpty() })
                onSave(JSONObject().put("displayName", name.trim()).put("bio", if (bio.isBlank()) JSONObject.NULL else bio.trim())
                    .put("country", country).put("language", language).put("gender", gender).put("genderVisible", visible))
            }, enabled = valid, icon = Icons.Filled.Check)
            if (onBack != null) TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text(Str.s(R.string.callui_012)) }
            if (!firstTime) {
                if (onSettings != null && !firstTime) {
                    MerhabaGhostButton(Str.s(R.string.merhabaauthui_028), onSettings, icon = Icons.Filled.Settings)
                }
                MerhabaGhostButton(Str.s(R.string.merhabaauthui_029), onSignOut, icon = Icons.Filled.ExitToApp)
                TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) { Text(Str.s(R.string.merhabaauthui_030), color = MaterialTheme.colorScheme.error) }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
    if (pickCountry) SinglePickDialog(Str.s(R.string.merhabaauthui_031), com.liqa.app.LocaleInference.countries(), country, { country = it; pickCountry = false }, { pickCountry = false })
    if (pickLang) SinglePickDialog(Str.s(R.string.merhabaauthui_032), com.liqa.app.LocaleInference.CommonLanguages.map { it to langName(it) }, language, { language = it; pickLang = false }, { pickLang = false })
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false },
        title = { Text(Str.s(R.string.merhabaauthui_033)) }, text = { Text(Str.s(R.string.merhabaauthui_034)) },
        confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text(Str.s(R.string.merhabaauthui_035)) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(Str.s(R.string.callui_050)) } })
}

/** Small caption above a field. The outlined fields here are drawn with no floating label, because the Arabic font's tall line box clips it. */
@Composable
fun MerhabaFieldLabel(text: String) {
    Text(text, fontSize = 12.sp, color = MerhabaInk.copy(alpha = 0.62f), modifier = Modifier.padding(top = 2.dp))
}
