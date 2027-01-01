package com.liqa.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.Load
import com.liqa.app.LocaleInference
import com.liqa.app.PublicUser
import com.liqa.app.Str
import com.liqa.app.R

fun genderName(g: String) = when (g) { "male" -> Str.s(R.string.peerinfo_001); "female" -> Str.s(R.string.peerinfo_002); else -> Str.s(R.string.commonui_001) }
fun countryName(code: String?) = if (code.isNullOrBlank()) Str.s(R.string.commonui_002) else java.util.Locale("", code).getDisplayCountry(Str.locale()).ifBlank { code }
fun userLine(u: PublicUser) = listOf(genderName(u.gender), if (u.age > 0) Str.f(R.string.fmt_years, u.age) else null, countryName(u.country)).filterNotNull().joinToString(" · ")

@Composable
fun Avatar(name: String, image: ImageBitmap?, size: Dp = 44.dp) {
    val t = com.liqa.app.ui.theme.Blat.t
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(com.liqa.app.ui.theme.BlatTokens.radius)
    Box(
        Modifier.size(size).clip(shape).background(t.card2)
            .border(com.liqa.app.ui.theme.BlatTokens.border, t.primary, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) Image(image, contentDescription = name, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        // No photo: the tile's person glyph, never a stray initial.
        else androidx.compose.material3.Icon(
            androidx.compose.material.icons.Icons.Filled.Person, contentDescription = name,
            tint = t.primary, modifier = Modifier.size(size * 0.52f),
        )
    }
}

/** Loading / failed / empty wrapper used by every list screen. */
@Composable
fun StateBox(state: Load, empty: Boolean, emptyText: String, onRetry: () -> Unit, content: @Composable () -> Unit) {
    when {
        state is Load.Failed -> Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(state.message, textAlign = TextAlign.Center, fontSize = 15.sp)
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = onRetry) { Text(Str.s(R.string.commonui_003)) }
        }
        state is Load.Busy && empty -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        empty -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(emptyText, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
        }
        else -> content()
    }
}

@Composable
fun SubTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i, l ->
            FilterChip(selected = selected == i, onClick = { onSelect(i) }, label = { Text(l, fontSize = 14.sp) }, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun ScreenTitle(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack) { Text(Str.s(R.string.callui_012)) }
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
        Spacer(Modifier.width(64.dp))
    }
}

@Composable
fun InferredNote(source: String) {
    Text(if (source == "user") LocaleInference.USER_LABEL else LocaleInference.INFERRED_LABEL, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun SectionCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(18.dp), modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), content = content)
    }
}


/** Language code ("ar", "en") as its Arabic name, falling back to the code itself. */
fun langName(code: String?): String {
    if (code.isNullOrBlank()) return ""
    return java.util.Locale(code).getDisplayLanguage(java.util.Locale("ar")).ifBlank { code }
}
