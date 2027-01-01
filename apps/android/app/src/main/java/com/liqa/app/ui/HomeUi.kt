package com.liqa.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.ConnState
import com.liqa.app.Str
import com.liqa.app.R

val HomeRegions = listOf(
    "world" to Str.s(R.string.homeui_001),
    "mena" to Str.s(R.string.homeui_002),
    "turkey" to Str.s(R.string.homeui_003),
    "gulf" to Str.s(R.string.homeui_004),
    "europe" to Str.s(R.string.homeui_005),
    "americas" to Str.s(R.string.homeui_006)
)

fun genderLabel(key: String) = when (key) { "male" -> Str.s(R.string.homeui_007); "female" -> Str.s(R.string.homeui_008); else -> Str.s(R.string.homeui_009) }
fun regionLabel(key: String) = HomeRegions.firstOrNull { it.first == key }?.second ?: Str.s(R.string.homeui_001)

@Composable
private fun SummaryPill(text: String) {
    Box(Modifier.background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 7.dp)) {
        Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun SafetyCard() {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(Str.s(R.string.homeui_010), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MerhabaGold)
            Text(Str.s(R.string.homeui_011), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
            Text(Str.s(R.string.homeui_012), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
            Text(
                Str.s(R.string.homeui_013),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
