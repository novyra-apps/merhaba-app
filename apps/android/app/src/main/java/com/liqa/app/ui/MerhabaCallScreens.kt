package com.liqa.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.AppViewModel
import com.liqa.app.Str
import com.liqa.app.R

/**
 * A friend is ringing. The same screen whether the app was open or a notification opened it: the
 * answer is one tap, and declining never leaves the caller waiting.
 */
@Composable
fun IncomingCallScreen(vm: AppViewModel) {
    val call = vm.incomingCall ?: return
    MerhabaCanvas {
        Column(
            Modifier.fillMaxSize().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(Str.s(R.string.merhabacallscr_001), fontSize = 15.sp, color = MerhabaInk.copy(alpha = 0.7f))
            Spacer(Modifier.height(10.dp))
            Text(call.peer.displayName, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(Str.s(R.string.merhabacallscr_002), fontSize = 13.sp, color = MerhabaInk.copy(alpha = 0.7f))
            Spacer(Modifier.height(40.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                RoundCallButton(Str.s(R.string.declinecallrec_001), MerhabaDanger, MIcons.Close) { vm.declineIncomingCall() }
                RoundCallButton(Str.s(R.string.push_025), MerhabaPrimary, MIcons.Cam) { vm.acceptIncomingCall() }
            }
        }
    }
}

/** I am ringing somebody. One button: stop. The ring closes itself on the server after 30 seconds. */
@Composable
fun RingingScreen(vm: AppViewModel) {
    val call = vm.outgoingCall
    MerhabaCanvas {
        Column(
            Modifier.fillMaxSize().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(Str.s(R.string.merhabacallscr_003), fontSize = 15.sp, color = MerhabaInk.copy(alpha = 0.7f))
            Spacer(Modifier.height(10.dp))
            Text(vm.peerName.ifBlank { call?.peer?.displayName ?: Str.s(R.string.push_023) }, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = MerhabaInk, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(Str.s(R.string.merhabacallscr_004), fontSize = 13.sp, color = MerhabaInk.copy(alpha = 0.7f), textAlign = TextAlign.Center)
            Spacer(Modifier.height(40.dp))
            RoundCallButton(Str.s(R.string.callui_050), MerhabaDanger, MIcons.Close) { vm.cancelFriendCall() }
        }
    }
}

@Composable
private fun RoundCallButton(label: String, color: androidx.compose.ui.graphics.Color, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(color).border(2.dp, MerhabaInk, CircleShape).clickable { onClick() },
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, tint = MerhabaInk, modifier = Modifier.size(30.dp)) }
        Spacer(Modifier.height(8.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MerhabaInk)
    }
}
