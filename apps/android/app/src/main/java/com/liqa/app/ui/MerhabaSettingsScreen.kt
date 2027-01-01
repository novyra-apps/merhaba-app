package com.liqa.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Switch
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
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
import com.liqa.app.MerhabaSocial
import com.liqa.app.Str
import com.liqa.app.R

/**
 * The settings that were missing: a real switch for notifications and a place to undo a block.
 * Both are things a user needs and neither existed before.
 */
@Composable
fun MerhabaSettingsScreen(social: MerhabaSocial, onBack: () -> Unit, onAccount: () -> Unit, onOpenProfile: (String) -> Unit = {}, onAppeal: (() -> Unit)? = null, onPrivacy: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val store = remember { LocalStore(ctx) }
    var notifications by remember { mutableStateOf(store.notificationsOn) }
    LaunchedEffect(Unit) { social.refreshBlocked() }

    MerhabaScreen(Str.s(R.string.merhabaauthui_028), onBack = onBack) {
        MerhabaCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(Str.s(R.string.merhabahomescr_005), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk)
                    Text(
                        if (notifications) Str.s(R.string.merhabasetting_001)
                        else Str.s(R.string.merhabasetting_002),
                        fontSize = 12.sp, color = MerhabaInk.copy(alpha = 0.7f),
                    )
                }
                Switch(checked = notifications, onCheckedChange = { notifications = it; store.notificationsOn = it })
            }
        }

        Spacer(Modifier.height(10.dp))

        MerhabaCard {
            Text(Str.s(R.string.merhabasetting_003), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk)
            Spacer(Modifier.height(3.dp))
            Text(
                Str.s(R.string.merhabasetting_004),
                fontSize = 12.sp, color = MerhabaInk.copy(alpha = 0.7f),
            )
            Spacer(Modifier.height(4.dp))
            // Required attribution for the on-device translation library.
            Text(Str.s(R.string.merhabasetting_005), fontSize = 11.sp, color = MerhabaInk.copy(alpha = 0.6f))
        }

        if (onPrivacy != null) {
            Spacer(Modifier.height(10.dp))
            MerhabaCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(Str.s(R.string.merhabaprivacy_001), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk)
                        Text(Str.s(R.string.merhabasetting_006), fontSize = 12.sp, color = MerhabaInk.copy(alpha = 0.7f))
                    }
                    TextButton(onClick = onPrivacy) { Text(Str.s(R.string.merhabasetting_007), color = MerhabaInk, fontWeight = FontWeight.Bold) }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        MerhabaCard {
            Text(Str.s(R.string.merhabasetting_008), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk)
            Text(
                if (social.blocked.isEmpty()) Str.s(R.string.merhabasetting_009) else Str.s(R.string.merhabasetting_010),
                fontSize = 12.sp, color = MerhabaInk.copy(alpha = 0.7f),
            )
            Spacer(Modifier.height(6.dp))
            if (social.blocked.isNotEmpty()) {
                LazyColumn(Modifier.height((social.blocked.size.coerceAtMost(5) * 46).dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(social.blocked) { b ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { onOpenProfile(b.id) }, verticalAlignment = Alignment.CenterVertically) {
                            MerhabaRingAvatar(b.displayName.ifBlank { "?" }, null, size = 32)
                            Spacer(Modifier.width(8.dp))
                            Text(b.displayName.ifBlank { b.id.take(8) + "…" }, fontSize = 13.sp, color = MerhabaInk, modifier = Modifier.weight(1f))
                            TextButton(onClick = { social.unblock(b.id) }) { Text(Str.s(R.string.merhabasetting_011), color = MerhabaInk, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (onAppeal != null) {
            MerhabaCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(Str.s(R.string.merhabasetting_012), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk)
                        Text(Str.s(R.string.merhabasetting_013), fontSize = 12.sp, color = MerhabaInk.copy(alpha = 0.7f))
                    }
                    TextButton(onClick = onAppeal) { Text(Str.s(R.string.merhabasetting_014), color = MerhabaInk, fontWeight = FontWeight.Bold) }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        // Language: what the app is in now, and the way to change it.
        Text(Str.s(R.string.settings_language), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk)
        MerhabaCard {
            // The whole row is the target: a button beside it drew outside the card.
            Row(Modifier.fillMaxWidth().clickable { onAccount() }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(Str.s(R.string.settings_language_now), fontSize = 14.sp, color = MerhabaInk)
                    Text(Str.s(R.string.settings_language_hint), fontSize = 11.sp, color = MerhabaInk.copy(alpha = 0.65f))
                }
                Icon(MIcons.Next, contentDescription = null, tint = MerhabaInk.copy(alpha = 0.6f))
            }
        }
        Spacer(Modifier.height(12.dp))
        // About: the version the tester is actually running, so a report can name it.
        Text(Str.s(R.string.settings_about), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk)
        MerhabaCard {
            Column(Modifier.fillMaxWidth()) {
                // The version comes from the build itself, so a new APK can never show an old number.
                Text(Str.f(R.string.settings_version_fmt, com.liqa.app.BuildConfig.VERSION_NAME), fontSize = 14.sp, color = MerhabaInk)
                Spacer(Modifier.height(4.dp))
                Text(Str.s(R.string.settings_about_note), fontSize = 11.sp, color = MerhabaInk.copy(alpha = 0.65f))
            }
        }
        Spacer(Modifier.height(12.dp))
        // Account: the same row the settings opened with, kept last because it is the heavy one.
        Text(Str.s(R.string.merhabasetting_015), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk)
        MerhabaCard {
            Row(Modifier.fillMaxWidth().clickable { onAccount() }, verticalAlignment = Alignment.CenterVertically) {
                Text(Str.s(R.string.merhabasetting_016), fontSize = 12.sp, color = MerhabaInk.copy(alpha = 0.7f), modifier = Modifier.weight(1f))
                Icon(MIcons.Next, contentDescription = null, tint = MerhabaInk.copy(alpha = 0.6f))
            }
        }
    }
}
