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

val HomeRegions = listOf(
    "world" to "العالم",
    "mena" to "الشرق الأوسط",
    "turkey" to "تركيا",
    "gulf" to "الخليج",
    "europe" to "أوروبا",
    "americas" to "أمريكا"
)

fun genderLabel(key: String) = when (key) { "male" -> "ذكور"; "female" -> "إناث"; else -> "الكل" }
fun regionLabel(key: String) = HomeRegions.firstOrNull { it.first == key }?.second ?: "العالم"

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
            Text("للسلامة", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MerhabaGold)
            Text("لا تشارك معلوماتك الشخصية أو المصرفية مع أي شخص.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
            Text("يمكنك الإبلاغ عن أي شخص أو حظره أثناء المكالمة.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
            Text(
                "نمنع لقطات الشاشة داخل المكالمة، لكن هذا لا يمنع الطرف الآخر من تسجيلك بوسائل أخرى.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
