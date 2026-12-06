package com.liqa.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Shared Merhaba components: one look on every screen. Colors come from MerhabaTheme. */

/** Brand mark: emerald roundel with the gold م, then the word and (optionally) a tagline. */
@Composable
fun MerhabaBrandMark(tagline: String? = null, large: Boolean = false) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(if (large) 96.dp else 72.dp).clip(CircleShape).background(MerhabaGradient),
            contentAlignment = Alignment.Center,
        ) { Text("م", fontSize = if (large) 44.sp else 34.sp, fontWeight = FontWeight.Bold, color = MerhabaGold) }
        Spacer(Modifier.height(14.dp))
        Text("مرحبا", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
        Text("MERHABA", fontSize = 11.sp, color = MerhabaGold, letterSpacing = 4.sp)
        if (tagline != null) {
            Spacer(Modifier.height(10.dp))
            Text(tagline, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

/** Primary action: full-width gradient pill. */
@Composable
fun MerhabaPrimaryButton(text: String, onClick: () -> Unit, enabled: Boolean = true, busy: Boolean = false, modifier: Modifier = Modifier, gold: Boolean = false) {
    Button(
        onClick = onClick, enabled = enabled && !busy,
        shape = RoundedCornerShape(28.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (gold) MerhabaGold else MerhabaPrimary,
            contentColor = if (gold) Color(0xFF3A2A05) else Color(0xFF06251D),
            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        contentPadding = PaddingValues(vertical = 14.dp),
        modifier = modifier.fillMaxWidth().height(52.dp),
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color(0xFF06251D))
        else Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** Quiet secondary action, same pill shape. */
@Composable
fun MerhabaGhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, danger: Boolean = false) {
    OutlinedButton(
        onClick = onClick, shape = RoundedCornerShape(28.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline),
        contentPadding = PaddingValues(vertical = 13.dp),
        modifier = modifier.fillMaxWidth().height(50.dp),
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

/** Screen header: optional back chevron (right side in RTL) plus the title. */
@Composable
fun MerhabaScreenHeader(title: String, onBack: (() -> Unit)? = null, subtitle: String? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "رجوع", tint = MaterialTheme.colorScheme.onSurface)
            }
            Spacer(Modifier.width(2.dp))
        }
        Column {
            Text(title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Standard screen body: background, padding, header, then content. */
@Composable
fun MerhabaScreen(title: String, onBack: (() -> Unit)? = null, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = 20.dp, vertical = 16.dp)) {
        MerhabaScreenHeader(title, onBack, subtitle)
        Spacer(Modifier.height(16.dp))
        content()
    }
}

/** Content card used across screens. */
@Composable
fun MerhabaCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) { Column(Modifier.padding(14.dp), content = content) }
}

/** Small status pill, e.g. "صديق". */
@Composable
fun MerhabaBadge(text: String, color: Color = MerhabaGold) {
    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.18f))) {
        Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}
