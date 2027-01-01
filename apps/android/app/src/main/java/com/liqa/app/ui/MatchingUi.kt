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
import com.liqa.app.Str
import com.liqa.app.R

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
                        Text(Str.s(R.string.matchingui_001), textAlign = TextAlign.Center, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF06251D))
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(filterSummary(filters), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                Text(Str.s(R.string.matchingui_002), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
        SafetyCard()
        Spacer(Modifier.height(8.dp))
    }
}

fun filterSummary(f: MatchFilters): String {
    if (f.isDefault) return Str.s(R.string.matchingui_003)
    val parts = mutableListOf<String>()
    if (f.gender != "any") parts += genderLabel(f.gender)
    if (f.region != "world") parts += regionLabel(f.region)
    if (f.localOnly) parts += Str.s(R.string.matchingui_004)
    if (f.countriesInclude.isNotEmpty()) parts += Str.f(R.string.fmt_country_picks, f.countriesInclude.size)
    if (f.countriesExclude.isNotEmpty()) parts += Str.f(R.string.fmt_country_skips, f.countriesExclude.size)
    if (f.languages.isNotEmpty()) parts += Str.s(R.string.matchingui_005) + f.languages.joinToString(Str.s(R.string.list_sep)) { LocaleInference.languageName(it) }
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
                OutlinedTextField(value = q, onValueChange = { q = it }, placeholder = { Text(Str.s(R.string.matchingui_006)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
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
        confirmButton = { TextButton(onClick = { onDone(sel) }) { Text(Str.s(R.string.matchingui_007)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Str.s(R.string.callui_050)) } },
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
        title = { Text(Str.s(R.string.matchingui_008)) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(Str.s(R.string.matchingui_009), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("any", "male", "female").forEach { k -> FilterChip(selected = f.gender == k, onClick = { f = f.copy(gender = k) }, label = { Text(genderLabel(k)) }) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(Str.s(R.string.matchingui_010), fontSize = 15.sp)
                        Text(if (myCountry.isNullOrBlank()) Str.s(R.string.matchingui_011) else "بلدك: ${countryName(myCountry)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = f.localOnly, onCheckedChange = { f = f.copy(localOnly = it) })
                }
                FilterRow(Str.s(R.string.matchingui_012), if (f.countriesInclude.isEmpty()) Str.s(R.string.homeui_009) else f.countriesInclude.joinToString("، ") { countryName(it) }) { picker = "inc" }
                FilterRow(Str.s(R.string.matchingui_013), if (f.countriesExclude.isEmpty()) Str.s(R.string.matchingui_014) else f.countriesExclude.joinToString("، ") { countryName(it) }) { picker = "exc" }
                FilterRow(Str.s(R.string.matchingui_015), if (f.languages.isEmpty()) Str.s(R.string.homeui_009) else f.languages.joinToString("، ") { LocaleInference.languageName(it) }) { picker = "lang" }
                Text(Str.s(R.string.matchingui_016), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = { onChange(f.normalized()); onDismiss() }) { Text(Str.s(R.string.matchingui_017)) } },
        dismissButton = { Row { TextButton(onClick = { f = MatchFilters() }) { Text(Str.s(R.string.matchingui_018)) }; TextButton(onClick = onDismiss) { Text(Str.s(R.string.callui_050)) } } },
    )
    when (picker) {
        "inc" -> MultiPickDialog(Str.s(R.string.matchingui_012), countries, f.countriesInclude, { f = f.copy(countriesInclude = it); picker = "" }, { picker = "" })
        "exc" -> MultiPickDialog(Str.s(R.string.matchingui_013), countries, f.countriesExclude, { f = f.copy(countriesExclude = it); picker = "" }, { picker = "" })
        "lang" -> MultiPickDialog(Str.s(R.string.matchingui_015), langs, f.languages, { f = f.copy(languages = it); picker = "" }, { picker = "" })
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
