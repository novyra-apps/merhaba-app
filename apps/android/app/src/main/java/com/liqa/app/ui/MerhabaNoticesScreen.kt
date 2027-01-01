package com.liqa.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.MNotice
import com.liqa.app.Str
import com.liqa.app.R

/** In-app activity (friends, messages, likes, comments) vs system notices (warnings, sanctions, account). */
private fun isAppNotice(type: String) = type in setOf("friend_request", "friend_accepted", "comment", "like", "message")

/** Account notices, split into app activity and system tabs. Shown only inside the app, so nothing sensitive reaches the lock screen. */
@Composable
fun MerhabaNoticesScreen(
    items: List<MNotice>?, onMarkAllRead: () -> Unit = {}, onBack: () -> Unit, onAppeal: (() -> Unit)? = null,
    initialTab: Int = 0,
    /** Tapping a notice opens the thing it is about. */
    onOpen: (MNotice) -> Unit = {},
) {
    var tab by remember { mutableStateOf(initialTab) }
    MerhabaScreen(Str.s(R.string.merhabahomescr_005), onBack = onBack) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                MerhabaSubTabs(listOf(Str.s(R.string.merhabanotices_001), Str.s(R.string.merhabanotices_002)), tab) { tab = it }
            }
            TextButton(onClick = onMarkAllRead) {
                Text(Str.s(R.string.merhabanotices_003), color = MerhabaPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        when {
            items == null -> Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = MerhabaPrimary) }
            else -> {
                val shown = items.filter { isAppNotice(it.type) == (tab == 0) }
                if (shown.isEmpty()) MerhabaEmptyState(
                    Icons.Filled.Notifications,
                    if (tab == 0) Str.s(R.string.merhabanotices_004) else Str.s(R.string.merhabanotices_005),
                    if (tab == 0) Str.s(R.string.merhabanotices_006) else Str.s(R.string.merhabanotices_007),
                )
                else LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(shown) { n ->
                        val (icon, tint) = when (n.type) {
                            "friend_request" -> Icons.Filled.Add to MerhabaPrimary
                            "friend_accepted" -> Icons.Filled.Star to MerhabaGold
                            "message" -> Icons.Filled.MailOutline to MerhabaPrimary
                            "comment", "like" -> Icons.Filled.FavoriteBorder to MerhabaGold
                            "sanction", "warning" -> Icons.Filled.Warning to MaterialTheme.colorScheme.error
                            "appeal" -> Icons.Filled.Warning to MerhabaGold
                            "report" -> Icons.Filled.CheckCircle to MerhabaPrimary
                            else -> Icons.Filled.Notifications to MerhabaPrimary
                        }
                        MerhabaCard {
                            Row(
                                Modifier.fillMaxWidth().clickable { onOpen(n) },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(42.dp).clip(CircleShape).background(tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (!n.read) { Box(Modifier.size(8.dp).clip(CircleShape).background(MerhabaDanger)); Spacer(Modifier.width(6.dp)) }
                                        Text(noticeTitle(n), fontWeight = if (n.read) FontWeight.SemiBold else FontWeight.ExtraBold, fontSize = 15.sp, color = MerhabaInk)
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(noticeBody(n), fontSize = 13.sp, color = MerhabaInk.copy(alpha = 0.7f))
                                    Spacer(Modifier.height(3.dp))
                                    Text(relTime(n.createdAt), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            // A sanction always carries a way to answer it: the appeal lives one tap from the notice.
                            if ((n.type == "sanction" || n.type == "warning") && onAppeal != null) {
                                Spacer(Modifier.height(4.dp))
                                TextButton(onClick = onAppeal, modifier = Modifier.fillMaxWidth()) {
                                    Text(Str.s(R.string.merhabanotices_008), color = MerhabaInk, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


/** The server writes one notice text for every locale, in English. The app shows Arabic by type. */
private fun noticeTitle(n: MNotice): String = when (n.type) {
    "friend_request" -> Str.s(R.string.push_008)
    "friend_accepted" -> Str.s(R.string.merhabanotices_009)
    "invite_claimed" -> Str.s(R.string.push_012)
    "message" -> Str.s(R.string.push_002)
    "post_like", "like" -> Str.s(R.string.merhabanotices_010)
    "post_comment", "comment" -> Str.s(R.string.merhabanotices_011)
    "sanction", "warning" -> Str.s(R.string.merhabanotices_012)
    "appeal" -> Str.s(R.string.merhabanotices_013)
    "report" -> Str.s(R.string.push_018)
    else -> n.title
}

private fun noticeBody(n: MNotice): String = when (n.type) {
    "friend_request" -> Str.s(R.string.merhabanotices_014)
    "friend_accepted" -> Str.s(R.string.merhabanotices_015)
    "invite_claimed" -> Str.s(R.string.merhabanotices_016)
    "message" -> Str.s(R.string.merhabanotices_017)
    "post_like", "like" -> Str.s(R.string.merhabanotices_018)
    "post_comment", "comment" -> Str.s(R.string.push_007)
    "sanction", "warning" -> Str.s(R.string.merhabanotices_019)
    "appeal" -> Str.s(R.string.merhabanotices_020)
    else -> n.message
}
