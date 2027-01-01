package com.liqa.app.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.MProfile
import com.liqa.app.loadProfilePhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import com.liqa.app.Str
import com.liqa.app.R

/**
 * Interest cards, grouped by family. At most two from a family, so a profile cannot be five kinds of
 * sport: five interests means at least three different families.
 */
private val INTEREST_GROUPS: List<Pair<String, List<String>>> = listOf(
    Str.s(R.string.merhabaonboard_001) to listOf(Str.s(R.string.merhabaonboard_002), Str.s(R.string.merhabaonboard_003), Str.s(R.string.merhabaonboard_004), Str.s(R.string.merhabaonboard_005)),
    Str.s(R.string.merhabaonboard_006) to listOf(Str.s(R.string.merhabaonboard_007), Str.s(R.string.merhabaonboard_008), Str.s(R.string.merhabaonboard_009), Str.s(R.string.merhabaonboard_010)),
    Str.s(R.string.merhabaonboard_011) to listOf(Str.s(R.string.merhabaonboard_011), Str.s(R.string.merhabaonboard_012), Str.s(R.string.merhabaonboard_013), Str.s(R.string.merhabaonboard_014)),
    Str.s(R.string.merhabaonboard_015) to listOf(Str.s(R.string.merhabaonboard_016), Str.s(R.string.merhabaonboard_017), Str.s(R.string.merhabaonboard_018), Str.s(R.string.merhabaonboard_019)),
    Str.s(R.string.merhabaonboard_020) to listOf(Str.s(R.string.merhabaonboard_021), Str.s(R.string.merhabaonboard_022), Str.s(R.string.merhabaonboard_023), Str.s(R.string.merhabaonboard_024)),
)
private const val MAX_PER_GROUP = 2
private const val MIN_INTERESTS = 5

/** First-run onboarding: info (name/photo from Google, editable), birth date, gender, interest cards, permissions. */
@Composable
fun MerhabaOnboardingFlow(profile: MProfile, error: String?, onDone: (JSONObject, JSONObject) -> Unit, onSignOut: () -> Unit) {
    // Nothing is saved until the last tap: an unfinished onboarding starts over, which is what the
    // owner asked for.
    var step by remember { mutableStateOf(0) }
    var name by remember { mutableStateOf(profile.displayName) }
    var useGooglePhoto by remember { mutableStateOf(profile.profileImage != null) }
    var day by remember { mutableStateOf<Int?>(null) }
    var month by remember { mutableStateOf<Int?>(null) }
    var year by remember { mutableStateOf(profile.birthYear) }
    var gender by remember { mutableStateOf(profile.gender) }
    var genderVisible by remember { mutableStateOf(profile.genderVisible) }
    var interests by remember { mutableStateOf(profile.prefs?.interests?.toSet() ?: emptySet()) }
    val photo by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, profile.profileImage) {
        value = withContext(Dispatchers.IO) { loadProfilePhoto(profile.profileImage) }
    }
    val ctx = LocalContext.current
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    val steps = listOf(Str.s(R.string.merhabaonboard_025), Str.s(R.string.merhabaonboard_026), Str.s(R.string.merhabaonboard_027), Str.s(R.string.merhabaonboard_028), Str.s(R.string.merhabaonboard_029))
    val canNext = when (step) {
        0 -> name.isNotBlank()
        1 -> day != null && month != null && year != null && (java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) - year!!) >= 18
        2 -> gender != null
        3 -> interests.size >= MIN_INTERESTS
        else -> true
    }
    MerhabaCanvas {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
            // Progress
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                steps.forEachIndexed { i, _ ->
                    Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (i <= step) MerhabaPrimary else MaterialTheme.colorScheme.surfaceVariant))
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(Str.f(R.string.fmt_step_of, step + 1, steps.size, steps[step]), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            Spacer(Modifier.height(18.dp))

            when (step) {
                0 -> {
                    MerhabaScreenHeader(Str.s(R.string.merhabaonboard_030), subtitle = Str.s(R.string.merhabaonboard_031))
                    Spacer(Modifier.height(16.dp))
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        MerhabaRingAvatar(name, if (useGooglePhoto) photo else null, size = 92)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FilterChip(selected = useGooglePhoto, onClick = { useGooglePhoto = true }, label = { Text(Str.s(R.string.merhabaonboard_032)) })
                            FilterChip(selected = !useGooglePhoto, onClick = { useGooglePhoto = false }, label = { Text(Str.s(R.string.merhabaonboard_033)) })
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(name, { name = it.take(40) }, label = { Text(Str.s(R.string.merhabaauthui_017)) }, leadingIcon = { Icon(Icons.Filled.Person, null) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                }
                1 -> {
                    MerhabaScreenHeader(Str.s(R.string.merhabaonboard_026), subtitle = Str.s(R.string.merhabaonboard_034))
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DobPicker(Str.s(R.string.merhabaonboard_035), day, (1..31).toList(), Modifier.weight(1f)) { day = it }
                        DobPicker(Str.s(R.string.merhabaonboard_036), month, (1..12).toList(), Modifier.weight(1f)) { month = it }
                        DobPicker(Str.s(R.string.merhabaonboard_037), year, ((java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) - 100)..(java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) - 18)).toList().reversed(), Modifier.weight(1.3f)) { year = it }
                    }
                    if (day != null && month != null && year != null) {
                        Spacer(Modifier.height(12.dp))
                        Text(Str.f(R.string.fmt_your_age, java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) - year!!), color = MerhabaPrimary, fontWeight = FontWeight.Bold)
                    }
                }
                2 -> {
                    MerhabaScreenHeader(Str.s(R.string.merhabaonboard_027), subtitle = Str.s(R.string.merhabaonboard_038))
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GenderCard(Str.s(R.string.peerinfo_001), "male", Icons.Filled.Person, gender, Modifier.weight(1f)) { gender = it }
                        GenderCard(Str.s(R.string.peerinfo_002), "female", Icons.Filled.Face, gender, Modifier.weight(1f)) { gender = it }
                        GenderCard(Str.s(R.string.commonui_001), "other", Icons.Filled.Star, gender, Modifier.weight(1f)) { gender = it }
                    }
                    // Said before the choice, not after: most people filter for male or female, so this
                    // choice narrows who can match with you.
                    if (gender == "other") {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            Str.s(R.string.merhabaonboard_039),
                            fontSize = 12.sp, color = MerhabaInk.copy(alpha = 0.75f), textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(Str.s(R.string.merhabaauthui_023), fontSize = 14.sp)
                            Text(Str.s(R.string.merhabaauthui_024), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = genderVisible, onCheckedChange = { genderVisible = it }, colors = SwitchDefaults.colors(checkedTrackColor = MerhabaPrimary))
                    }
                }
                3 -> {
                    MerhabaScreenHeader(Str.s(R.string.merhabaonboard_028), subtitle = Str.s(R.string.merhabaonboard_040))
                    Spacer(Modifier.height(12.dp))
                    INTEREST_GROUPS.forEach { (group, items) ->
                        val picked = items.count { interests.contains(it) }
                        Text(group, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk)
                        Spacer(Modifier.height(6.dp))
                        items.chunked(2).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { label ->
                                    val sel = interests.contains(label)
                                    Column(
                                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                                            .background(if (sel) MerhabaPrimary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                            .border(1.dp, if (sel) MerhabaPrimary else Color.Transparent, RoundedCornerShape(16.dp))
                                            .clickable {
                                                interests = when {
                                                    sel -> interests - label
                                                    picked >= MAX_PER_GROUP -> interests
                                                    else -> interests + label
                                                }
                                            }
                                            .padding(vertical = 14.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Icon(if (sel) Icons.Filled.Check else Icons.Filled.Star, null, tint = if (sel) MerhabaPrimary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.height(6.dp))
                                        Text(label, fontSize = 13.sp, color = if (sel) MerhabaPrimary else MaterialTheme.colorScheme.onSurface)
                                    }
                                }
                                repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        if (picked >= MAX_PER_GROUP) Text(Str.s(R.string.merhabaonboard_041), fontSize = 11.sp, color = MerhabaInk.copy(alpha = 0.6f))
                        Spacer(Modifier.height(6.dp))
                    }
                    Text(
                        if (interests.size < MIN_INTERESTS) Str.f(R.string.fmt_interests_left, MIN_INTERESTS - interests.size) else Str.f(R.string.fmt_interests_picked, interests.size),
                        fontSize = 12.sp, color = MerhabaInk.copy(alpha = 0.7f), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                    )
                }
                4 -> {
                    MerhabaScreenHeader(Str.s(R.string.merhabaonboard_029), subtitle = Str.s(R.string.merhabaonboard_042))
                    Spacer(Modifier.height(16.dp))
                    PermissionRow(Icons.Filled.PlayArrow, Str.s(R.string.merhabaonboard_043), Str.s(R.string.merhabaonboard_044))
                    PermissionRow(Icons.Filled.Settings, Str.s(R.string.merhabaonboard_045), Str.s(R.string.merhabaonboard_046))
                    PermissionRow(Icons.Filled.Notifications, Str.s(R.string.merhabahomescr_005), Str.s(R.string.merhabaonboard_047))
                    PermissionRow(Icons.Filled.Email, Str.s(R.string.merhabaonboard_048), Str.s(R.string.merhabaonboard_049))
                    Spacer(Modifier.height(14.dp))
                    Text(Str.s(R.string.merhabaonboard_050), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    Text(Str.s(R.string.merhabaonboard_051), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
            }
            if (error != null) { Spacer(Modifier.height(8.dp)); Text(error, color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (step > 0) OutlinedButton(onClick = { step -= 1 }, modifier = Modifier.weight(1f)) { Text(Str.s(R.string.callui_012)) } else OutlinedButton(onClick = onSignOut, modifier = Modifier.weight(1f)) { Text(Str.s(R.string.callui_030)) }
                Button(
                    onClick = {
                        if (step < 4) step += 1 else {
                            // New accounts arrive with country/language unset; the server
                            // counts the profile complete only when both are set, so infer
                            // them from the phone's regional settings (never overwriting a
                            // value the server already has).
                            val inf = com.liqa.app.LocaleInference.infer(java.util.Locale.getDefault())
                            val fields = JSONObject().put("displayName", name.trim())
                                .put("country", profile.country ?: inf.country ?: JSONObject.NULL).put("language", profile.language ?: inf.language ?: JSONObject.NULL)
                                .put("gender", gender).put("genderVisible", genderVisible)
                                .put("birthYear", year).put("birthDate", com.liqa.app.AgeRules.format(year!!, month!!, day!!))
                                .put("profileImage", if (useGooglePhoto) profile.profileImage ?: JSONObject.NULL else JSONObject.NULL)
                            val prefs = JSONObject().put("interests", org.json.JSONArray(interests.toList()))
                            onDone(fields, prefs)
                        }
                    },
                    enabled = canNext,
                    colors = ButtonDefaults.buttonColors(containerColor = MerhabaPrimary, contentColor = MerhabaOnPrimary),
                    modifier = Modifier.weight(2f),
                ) { Text(if (step < 4) Str.s(R.string.callui_024) else Str.s(R.string.merhabaonboard_052)) }
            }
        }
    }
}

@Composable
private fun DobPicker(label: String, value: Int?, options: List<Int>, modifier: Modifier, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
            Text(value?.toString() ?: label, color = if (value != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { o -> DropdownMenuItem(text = { Text(o.toString()) }, onClick = { onPick(o); open = false }) }
        }
    }
}

@Composable
private fun GenderCard(label: String, value: String, icon: ImageVector, selected: String?, modifier: Modifier, onPick: (String) -> Unit) {
    val sel = selected == value
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(if (sel) MerhabaPrimary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).border(1.5.dp, if (sel) MerhabaPrimary else Color.Transparent, RoundedCornerShape(18.dp)).clickable { onPick(value) }.padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = if (sel) MerhabaPrimary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(30.dp))
        Spacer(Modifier.height(8.dp))
        Text(label, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal, color = if (sel) MerhabaPrimary else MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun PermissionRow(icon: ImageVector, title: String, why: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(MerhabaPrimary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = MerhabaPrimary) }
        Spacer(Modifier.width(12.dp))
        Column { Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp); Text(why, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
