package com.liqa.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.ConnState
import com.liqa.app.LocaleInference
import com.liqa.app.MatchFilters

/** Matching section: summary of active filters, start button, connection notice, safety card. */
@Composable
fun MatchingContent(
    filters: MatchFilters,
    conn: ConnState,
    statusMessage: String?,
    onStart: () -> Unit,
    onRetry: () -> Unit,
    onDismissNotice: () -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        if (conn.failure != null || statusMessage != null) {
            ConnectionNotice(conn, statusMessage, onRetry, onDismissNotice)
            Spacer(Modifier.height(8.dp))
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.Center) {
                    Box(Modifier.size(220.dp).background(MerhabaPrimary.copy(alpha = 0.12f), CircleShape))
                    Box(Modifier.size(190.dp).background(MerhabaPrimary.copy(alpha = 0.18f), CircleShape))
                    Box(
                        Modifier.size(160.dp).background(MerhabaGradient, CircleShape)
                            .clickable(onClick = onStart),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("ابدأ\nالدردشة", textAlign = TextAlign.Center, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF06251D))
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(filterSummary(filters), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                Text("سيُطلب إذن الكاميرا والميكروفون عند أول استخدام", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
        SafetyCard()
        Spacer(Modifier.height(8.dp))
    }
}

fun filterSummary(f: MatchFilters): String {
    if (f.isDefault) return "بدون فلاتر: مع الجميع"
    val parts = mutableListOf<String>()
    if (f.gender != "any") parts += genderLabel(f.gender)
    if (f.region != "world") parts += regionLabel(f.region)
    if (f.localOnly) parts += "من بلدي فقط"
    if (f.countriesInclude.isNotEmpty()) parts += "دول مفضلة: ${f.countriesInclude.size}"
    if (f.countriesExclude.isNotEmpty()) parts += "دول مستبعدة: ${f.countriesExclude.size}"
    if (f.languages.isNotEmpty()) parts += "لغات: " + f.languages.joinToString("، ") { LocaleInference.languageName(it) }
    return parts.joinToString(" · ")
}

/** Multi-select list dialog (countries or languages). */
@Composable
fun MultiPickDialog(title: String, options: List<Pair<String, String>>, selected: Set<String>, onDone: (Set<String>) -> Unit, onDismiss: () -> Unit) {
    var sel by remember { mutableStateOf(selected) }
    var q by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(value = q, onValueChange = { q = it }, placeholder = { Text("بحث") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    options.filter { q.isBlank() || it.second.contains(q, true) || it.first.contains(q, true) }.forEach { (k, label) ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = k in sel, onCheckedChange = { sel = if (it) sel + k else sel - k })
                            Text(label, fontSize = 15.sp)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(sel) }) { Text("تم") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
    )
}

@Composable
fun MatchFiltersDialog(
    filters: MatchFilters,
    myCountry: String?,
    onChange: (MatchFilters) -> Unit,
    onDismiss: () -> Unit,
) {
    var f by remember { mutableStateOf(filters) }
    var picker by remember { mutableStateOf("") }
    val countries = remember { LocaleInference.countries() }
    val langs = remember { LocaleInference.CommonLanguages.map { it to LocaleInference.languageName(it) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("فلاتر المطابقة") },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("الجنس", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("any", "male", "female").forEach { k -> FilterChip(selected = f.gender == k, onClick = { f = f.copy(gender = k) }, label = { Text(genderLabel(k)) }) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("محلي: من بلدي فقط", fontSize = 15.sp)
                        Text(if (myCountry.isNullOrBlank()) "بلدك غير محدد بعد، حدده من الملف الشخصي." else "بلدك: ${countryName(myCountry)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = f.localOnly, onCheckedChange = { f = f.copy(localOnly = it) })
                }
                FilterRow("دول مفضلة", if (f.countriesInclude.isEmpty()) "الكل" else f.countriesInclude.joinToString("، ") { countryName(it) }) { picker = "inc" }
                FilterRow("دول مستبعدة", if (f.countriesExclude.isEmpty()) "لا شيء" else f.countriesExclude.joinToString("، ") { countryName(it) }) { picker = "exc" }
                FilterRow("لغات مفضلة", if (f.languages.isEmpty()) "الكل" else f.languages.joinToString("، ") { LocaleInference.languageName(it) }) { picker = "lang" }
                Text("من لم يحدد بلده أو لغته لا يظهر عند اختيار دول أو لغات مفضلة. الاستبعاد يغلب التفضيل.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = { onChange(f.normalized()); onDismiss() }) { Text("تطبيق") } },
        dismissButton = { Row { TextButton(onClick = { f = MatchFilters() }) { Text("مسح") }; TextButton(onClick = onDismiss) { Text("إلغاء") } } },
    )
    when (picker) {
        "inc" -> MultiPickDialog("دول مفضلة", countries, f.countriesInclude, { f = f.copy(countriesInclude = it); picker = "" }, { picker = "" })
        "exc" -> MultiPickDialog("دول مستبعدة", countries, f.countriesExclude, { f = f.copy(countriesExclude = it); picker = "" }, { picker = "" })
        "lang" -> MultiPickDialog("لغات مفضلة", langs, f.languages, { f = f.copy(languages = it); picker = "" }, { picker = "" })
    }
}

@Composable
private fun FilterRow(label: String, value: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.fillMaxWidth()) {
            Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontSize = 14.sp, maxLines = 2)
        }
    }
}
