package com.liqa.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.LocalStore
import com.liqa.app.LocaleInference
import com.liqa.app.MerhabaSocial

/**
 * The settings that were missing: a real switch for notifications and a place to undo a block.
 * Both are things a user needs and neither existed before.
 */
/**
 * Country and language feed the matching filters, and the app guesses both from the phone's regional
 * settings. A wrong guess used to be permanent, so it is editable here.
 */
@Composable
private fun CountryLanguageCard(social: MerhabaSocial) {
    LaunchedEffect(Unit) { social.refreshMe() }
    val me = social.me
    var country by remember(me?.country) { mutableStateOf(me?.country ?: "") }
    var language by remember(me?.language) { mutableStateOf(me?.language ?: "") }
    var countryOpen by remember { mutableStateOf(false) }
    var langOpen by remember { mutableStateOf(false) }
    val countries = remember { LocaleInference.countries() }
    val languages = remember {
        listOf("ar" to "العربية", "tr" to "التركية", "en" to "الإنجليزية", "ku" to "الكردية", "fr" to "الفرنسية",
            "de" to "الألمانية", "es" to "الإسبانية", "ru" to "الروسية", "ur" to "الأردية", "fa" to "الفارسية",
            "id" to "الإندونيسية", "hi" to "الهندية")
    }
    MerhabaCard {
        Text("البلد واللغة", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk)
        Text(
            "بيدخلوا بفلاتر المطابقة. الهاتف بيقترحهم من إعداداته، فصحّحهم إذا القيمة غلط.",
            fontSize = 12.sp, color = MerhabaInk.copy(alpha = 0.7f),
        )
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                OutlinedButton(onClick = { countryOpen = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(countries.firstOrNull { it.first == country }?.second ?: "اختر البلد", fontSize = 13.sp, maxLines = 1)
                }
                DropdownMenu(expanded = countryOpen, onDismissRequest = { countryOpen = false }) {
                    countries.forEach { (cc, label) ->
                        DropdownMenuItem(text = { Text(label, fontSize = 14.sp) }, onClick = { country = cc; countryOpen = false })
                    }
                }
            }
            Box(Modifier.weight(1f)) {
                OutlinedButton(onClick = { langOpen = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(languages.firstOrNull { it.first == language }?.second ?: "اختر اللغة", fontSize = 13.sp, maxLines = 1)
                }
                DropdownMenu(expanded = langOpen, onDismissRequest = { langOpen = false }) {
                    languages.forEach { (code, label) ->
                        DropdownMenuItem(text = { Text(label, fontSize = 14.sp) }, onClick = { language = code; langOpen = false })
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        TextButton(
            enabled = country.length == 2 && language.isNotBlank() && (country != me?.country || language != me?.language),
            onClick = { social.saveGeo(country, language) },
        ) { Text("حفظ البلد واللغة", color = MerhabaInk, fontWeight = FontWeight.Bold) }
    }
}

@Composable
fun MerhabaSettingsScreen(social: MerhabaSocial, onBack: () -> Unit, onAccount: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { LocalStore(ctx) }
    var notifications by remember { mutableStateOf(store.notificationsOn) }
    LaunchedEffect(Unit) { social.refreshBlocked() }

    MerhabaScreen("الإعدادات", onBack = onBack) {
        MerhabaCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("الإشعارات", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk)
                    Text(
                        if (notifications) "بتوصلك إشعارات عند وجود شي جديد. النص على شاشة القفل عام بلا تفاصيل."
                        else "الإشعارات مطفية — ما رح يوصلك شي.",
                        fontSize = 12.sp, color = MerhabaInk.copy(alpha = 0.7f),
                    )
                }
                Switch(checked = notifications, onCheckedChange = { notifications = it; store.notificationsOn = it })
            }
        }

        Spacer(Modifier.height(10.dp))

        CountryLanguageCard(social)

        Spacer(Modifier.height(10.dp))

        MerhabaCard {
            Text("قائمة الحظر", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk)
            Text(
                if (social.blocked.isEmpty()) "ما حظرت حدا." else "الأشخاص اللي حظرتهم ما بيشوفوا منشوراتك وما بيقدروا يراسلوك.",
                fontSize = 12.sp, color = MerhabaInk.copy(alpha = 0.7f),
            )
            Spacer(Modifier.height(6.dp))
            if (social.blocked.isNotEmpty()) {
                LazyColumn(Modifier.height((social.blocked.size.coerceAtMost(5) * 46).dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(social.blocked) { id ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(id.take(8) + "…", fontSize = 13.sp, color = MerhabaInk, modifier = Modifier.weight(1f))
                            TextButton(onClick = { social.unblock(id) }) { Text("إلغاء الحظر", color = MerhabaInk, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        MerhabaCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("حسابك", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk)
                    Text("تعديل الملف الشخصي، تسجيل الخروج، أو حذف الحساب.", fontSize = 12.sp, color = MerhabaInk.copy(alpha = 0.7f))
                }
                TextButton(onClick = onAccount) { Text("فتح", color = MerhabaInk, fontWeight = FontWeight.Bold) }
            }
        }
    }
}
