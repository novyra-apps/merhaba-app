package com.liqa.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.liqa.app.MPrivacy
import com.liqa.app.MerhabaSocial
import com.liqa.app.ui.theme.Blat
import com.liqa.app.ui.theme.BlatCanvas
import com.liqa.app.ui.theme.BlatCard
import com.liqa.app.ui.theme.BlatChip
import com.liqa.app.ui.theme.BlatShamiTheme
import com.liqa.app.ui.theme.BlatTokens
import com.liqa.app.ui.theme.BlatType
import org.json.JSONObject

/**
 * Privacy: who may send a friend request, whether last-seen shows, whether the country shows.
 *
 * Every switch saves on the spot and the server's answer is what the screen shows, so a refused
 * save puts the control back instead of leaving a lie on screen. Colours and measures come from
 * the «بلاط شامي» tokens; nothing here is written by hand.
 */
@Composable
fun MerhabaPrivacyScreen(
    social: MerhabaSocial,
    onBack: () -> Unit,
    /** Tests render a known state without a server. */
    initial: MPrivacy? = null,
) {
    LaunchedEffect(Unit) { if (initial == null) social.loadPrivacy() }
    val p = initial ?: social.privacy

    BlatShamiTheme {
        BlatCanvas(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(BlatTokens.pad),
            ) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "رجوع",
                        tint = Blat.t.ink, modifier = Modifier.size(24.dp).clickable { onBack() },
                    )
                    Spacer(Modifier.width(12.dp))
                    Text("الخصوصية", style = BlatType.title, color = Blat.t.ink)
                }
                Spacer(Modifier.height(BlatTokens.gap))

                BlatCard {
                    Text("طلبات الصداقة", style = BlatType.section, color = Blat.t.ink)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "مين بيقدر يبعتلك طلب صداقة. ما بيأثر على صداقاتك الحالية.",
                        style = BlatType.small, color = Blat.t.muted,
                    )
                    Spacer(Modifier.height(BlatTokens.gapSm))
                    Column(verticalArrangement = Arrangement.spacedBy(BlatTokens.gapSm)) {
                        val current = p?.friendRequestPolicy ?: "everyone"
                        fun set(policy: String) {
                            if (social.privacyBusy || current == policy) return
                            social.savePrivacy(JSONObject().put("friendRequestPolicy", policy))
                        }
                        BlatChip("الكل", current == "everyone", onClick = { set("everyone") })
                        BlatChip("أصدقاء الأصدقاء", current == "friends_of_friends", onClick = { set("friends_of_friends") })
                        BlatChip("لا أحد", current == "nobody", onClick = { set("nobody") })
                    }
                }

                Spacer(Modifier.height(BlatTokens.gap))

                BlatCard {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("آخر ظهور", style = BlatType.section, color = Blat.t.ink)
                            Text(
                                if (p?.lastSeenVisible != false) "أصدقاؤك بيشوفوا إنك متصل وآخر مرة فتحت التطبيق."
                                else "ما حدا بيشوف إذا كنت متصل ولا آخر ظهور.",
                                style = BlatType.small, color = Blat.t.muted,
                            )
                        }
                        Spacer(Modifier.width(BlatTokens.gapSm))
                        Switch(
                            checked = p?.lastSeenVisible != false,
                            enabled = p != null && !social.privacyBusy,
                            onCheckedChange = { on -> social.savePrivacy(JSONObject().put("lastSeenVisible", on)) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Blat.t.onPrimary, checkedTrackColor = Blat.t.primary,
                                uncheckedThumbColor = Blat.t.muted, uncheckedTrackColor = Blat.t.card2,
                                uncheckedBorderColor = Blat.t.line2,
                            ),
                        )
                    }
                }

                Spacer(Modifier.height(BlatTokens.gap))

                BlatCard {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("إظهار البلد", style = BlatType.section, color = Blat.t.ink)
                            Text(
                                if (p?.countryVisible != false) "بلدك بيظهر على ملفك وبالمنشورات."
                                else "بلدك ما بيظهر لحدا، لا بملفك ولا بمنشوراتك.",
                                style = BlatType.small, color = Blat.t.muted,
                            )
                        }
                        Spacer(Modifier.width(BlatTokens.gapSm))
                        Switch(
                            checked = p?.countryVisible != false,
                            enabled = p != null && !social.privacyBusy,
                            onCheckedChange = { on -> social.savePrivacy(JSONObject().put("countryVisible", on)) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Blat.t.onPrimary, checkedTrackColor = Blat.t.primary,
                                uncheckedThumbColor = Blat.t.muted, uncheckedTrackColor = Blat.t.card2,
                                uncheckedBorderColor = Blat.t.line2,
                            ),
                        )
                    }
                }

                Spacer(Modifier.height(BlatTokens.gap))
                Text(
                    "الجنس بينخبّى من ملفك الشخصي، وهناك خيار «إظهار الجنس» بيحدده.",
                    style = BlatType.caption, color = Blat.t.muted,
                )
            }
        }
    }
}
