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
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import com.liqa.app.genderWord
import com.liqa.app.CallWire
import com.liqa.app.MHistory
import com.liqa.app.flagEmoji
import com.liqa.app.genderMark
import com.liqa.app.Str
import com.liqa.app.R


@Composable
fun MerhabaCoinsScreen(coins: Int, claiming: Boolean, onClaim: () -> Unit, onBack: () -> Unit) {
    MerhabaScreen(Str.s(R.string.merhabahomescr_003), onBack = onBack) {
        MerhabaCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(64.dp).clip(CircleShape).background(MerhabaGold.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Star, contentDescription = null, tint = MerhabaGold, modifier = Modifier.size(30.dp))
                }
                Spacer(Modifier.height(10.dp))
                Text(coins.toString(), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = MerhabaGold)
                Text(Str.s(R.string.merhabamorescr_001), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(12.dp))
        MerhabaCard {
            Text(Str.s(R.string.merhabamorescr_002), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Spacer(Modifier.height(4.dp))
            Text(Str.s(R.string.merhabamorescr_003), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            Button(onClick = onClaim, enabled = !claiming, shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(containerColor = MerhabaGold, contentColor = MerhabaOnPrimary), modifier = Modifier.fillMaxWidth()) {
                Text(if (claiming) Str.s(R.string.merhabafriends_012) else Str.s(R.string.merhabamorescr_004), fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(12.dp))
        MerhabaCard {
            Text(Str.s(R.string.merhabamorescr_005), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                CallWire.Gifts.forEach { g ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(g, fontSize = 28.sp)
                        Text("${CallWire.GiftPrices[g] ?: 0}", fontSize = 12.sp, color = MerhabaGold, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        MerhabaCard {
            Text(Str.s(R.string.merhabamorescr_006), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Spacer(Modifier.height(4.dp))
            Text(Str.s(R.string.merhabamorescr_007), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Match history: who you connected with, when, and for how long. */
@Composable
fun MerhabaHistoryScreen(items: List<MHistory>?, onBack: () -> Unit, onOpenProfile: (String) -> Unit = {}) {
    MerhabaScreen(Str.s(R.string.merhabahomescr_007), onBack = onBack) {
        when {
            items == null -> Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = MerhabaPrimary) }
            items.isEmpty() -> MerhabaEmptyState(Icons.Filled.List, Str.s(R.string.merhabamorescr_008), Str.s(R.string.merhabamorescr_009))
            else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(items) { h ->
                    MerhabaCard {
                        Row(Modifier.fillMaxWidth().clickable(enabled = h.peerId != null) { h.peerId?.let(onOpenProfile) }, verticalAlignment = Alignment.CenterVertically) {
                            MerhabaRingAvatar(h.peerName ?: Str.s(R.string.appviewmodel_016), null, size = 40)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                val parts = mutableListOf<String>()
                                h.peerBirthYear?.let { val age = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) - it; if (age in 18..120) parts += age.toString() }
                                h.peerGender?.let { genderWord(it).takeIf { m -> m.isNotEmpty() }?.let { m -> parts += m } }
                                h.peerCountry?.let { flagEmoji(it).takeIf { f -> f.isNotEmpty() }?.let { f -> parts += f } }
                                Text((h.peerName ?: Str.s(R.string.appviewmodel_016)) + if (parts.isEmpty()) "" else "، " + parts.joinToString(" "), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                Spacer(Modifier.height(2.dp))
                                Text(relTime(h.connectedAt) + (h.durationSeconds?.let { " · ${it / 60}:${"%02d".format(it % 60)}" } ?: ""), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Camera beauty filters: live preview on the local camera; the chosen filter is seen by the peer during calls. */
@Composable
fun MerhabaPhotoFiltersScreen(vm: com.liqa.app.AppViewModel, onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val renderer = remember { org.webrtc.SurfaceViewRenderer(context) }
    val filter = com.liqa.app.VideoFilterState.current
    DisposableEffect(Unit) {
        renderer.init(vm.webRtc.eglBase.eglBaseContext, null)
        renderer.setMirror(true)
        vm.webRtc.attachLocalSink(renderer)
        onDispose {
            vm.webRtc.detachLocalSink(renderer)
            renderer.release()
        }
    }
    MerhabaScreen(Str.s(R.string.merhabahomescr_006), onBack = onBack) {
        Text(
            Str.s(R.string.merhabamorescr_010),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(18.dp)).background(androidx.compose.ui.graphics.Color.Black)
        ) {
            androidx.compose.ui.viewinterop.AndroidView(factory = { renderer }, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            com.liqa.app.MFilter.values().forEach { f ->
                val selected = f == filter
                Surface(
                    color = if (selected) MerhabaPrimary else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.clickable { vm.setBeautyFilter(f) }
                ) {
                    Text(
                        f.label,
                        color = if (selected) MerhabaOnPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            Str.s(R.string.merhabamorescr_011),
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
