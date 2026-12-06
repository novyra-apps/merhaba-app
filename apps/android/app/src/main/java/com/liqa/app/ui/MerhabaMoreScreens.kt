package com.liqa.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.MFriends
import com.liqa.app.MHistory
import com.liqa.app.MPeer
import com.liqa.app.flagEmoji
import com.liqa.app.genderMark

/** Messages tab of the home shell: chats are not built yet, so this shows friends and an honest empty state. */
@Composable
fun MerhabaMessagesScreen(friends: MFriends?, onAccept: (MPeer) -> Unit, onRemove: (MPeer) -> Unit, onFriends: () -> Unit) {
    var tab by remember { mutableStateOf(0) }
    MerhabaScreen("الرسائل") {
        SubTabs(listOf("الدردشات", "الأصدقاء" + if (friends != null && friends.incoming.isNotEmpty()) " (${friends.incoming.size})" else ""), tab) { tab = it }
        Spacer(Modifier.height(10.dp))
        if (tab == 0) {
            MerhabaEmptyState(
                Icons.Filled.MailOutline, "لا توجد دردشات بعد",
                "المراسلة النصية مع الأصدقاء جايّة بالتحديث القادم. حالياً تقدر تدردش نصياً داخل المكالمة.",
                actionLabel = "أصدقائي", onAction = onFriends,
            )
        } else when {
            friends == null -> Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = MerhabaPrimary) }
            friends.friends.isEmpty() && friends.incoming.isEmpty() -> MerhabaEmptyState(
                Icons.Filled.Face, "لا يوجد أصدقاء بعد",
                "أضف أصدقاء من شاشة المكالمة بزر «إضافة صديق».",
            )
            else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(friends.incoming, key = { "in:" + it.id }) { p ->
                    MerhabaCard {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            MerhabaRingAvatar(p.displayName, null, size = 40)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.displayName, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                Text("أرسل لك طلب صداقة", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { onAccept(p) }) { Text("قبول") }
                            TextButton(onClick = { onRemove(p) }) { Text("رفض", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
                items(friends.friends, key = { it.id }) { p ->
                    MerhabaCard {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            MerhabaRingAvatar(p.displayName, null, size = 40)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.displayName, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                Text(listOfNotNull(genderMark(p.gender ?: "").takeIf { it.isNotEmpty() }, p.country?.let { flagEmoji(it) }).filter { it.isNotEmpty() }.joinToString(" ").ifBlank { "صديق" }, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Posts tab: the feed backend is not built yet, so this is an honest placeholder, not a fake feed. */
@Composable
fun MerhabaPostsScreen() {
    MerhabaScreen("المنشورات") {
        MerhabaEmptyState(
            Icons.Filled.Share, "المنشورات قادمة قريباً",
            "هون رح تشارك لحظاتك وتشوف منشورات الآخرين. الميزة قيد التطوير وبتتوفر بتحديث قادم.",
        )
    }
}

/** Coins: balance only. There is no purchase, no paywall and no way to spend money in the app. */
@Composable
fun MerhabaCoinsScreen(onBack: () -> Unit) {
    MerhabaScreen("العملات", onBack = onBack) {
        MerhabaCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(64.dp).clip(CircleShape).background(MerhabaGold.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Star, contentDescription = null, tint = MerhabaGold, modifier = Modifier.size(30.dp))
                }
                Spacer(Modifier.height(10.dp))
                Text("0", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = MerhabaGold)
                Text("رصيدك الحالي", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(12.dp))
        MerhabaCard {
            Text("الشراء غير متوفر حالياً", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Spacer(Modifier.height(4.dp))
            Text("مرحبا تطبيق مجاني بالكامل: لا توجد مشتريات ولا اشتراكات. ميزات العملات (مثل الهدايا) بتتوفر مجاناً مع التحديثات القادمة.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Match history: who you connected with, when, and for how long. */
@Composable
fun MerhabaHistoryScreen(items: List<MHistory>?, onBack: () -> Unit) {
    MerhabaScreen("سجل المطابقة", onBack = onBack) {
        when {
            items == null -> Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = MerhabaPrimary) }
            items.isEmpty() -> MerhabaEmptyState(Icons.Filled.List, "لا يوجد سجل بعد", "الأشخاص الذين تطابقت معهم بيظهرو هون.")
            else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(items, key = { it.id }) { h ->
                    MerhabaCard {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            MerhabaRingAvatar(h.peerName ?: "ضيف", null, size = 40)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                val parts = mutableListOf<String>()
                                h.peerBirthYear?.let { val age = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) - it; if (age in 18..120) parts += age.toString() }
                                h.peerGender?.let { genderMark(it).takeIf { m -> m.isNotEmpty() }?.let { m -> parts += m } }
                                h.peerCountry?.let { flagEmoji(it).takeIf { f -> f.isNotEmpty() }?.let { f -> parts += f } }
                                Text((h.peerName ?: "ضيف") + if (parts.isEmpty()) "" else "، " + parts.joinToString(" "), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                Spacer(Modifier.height(2.dp))
                                Text(h.connectedAt.take(16).replace('T', ' ') + (h.durationSeconds?.let { " · ${it / 60}:${"%02d".format(it % 60)}" } ?: ""), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Camera beauty filters: honest placeholder until a real filter engine ships. */
@Composable
fun MerhabaPhotoFiltersScreen(onBack: () -> Unit) {
    MerhabaScreen("فلاتر الكاميرا", onBack = onBack) {
        MerhabaEmptyState(
            Icons.Filled.Face, "الفلاتر قادمة قريباً",
            "فلاتر التجميل والأقنعة للكاميرا قيد التطوير وبتتوفر داخل المكالمة بتحديث قادم.",
        )
    }
}
