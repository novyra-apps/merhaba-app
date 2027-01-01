package com.liqa.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liqa.app.MSanction
import com.liqa.app.MState
import kotlinx.coroutines.launch
import com.liqa.app.Str
import com.liqa.app.R

/** Shown after a sign-in is refused because the account is restricted. Lists the active restriction and takes one appeal. */
@Composable
fun MerhabaAppealScreen(state: MState.Restricted, error: String?, onAppeal: (sanctionId: String, reason: String) -> Unit, onBack: () -> Unit) {
    var why by remember { mutableStateOf("") }
    val s = state.sanctions.firstOrNull()
    Column(Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
        MerhabaScreenHeader(Str.s(R.string.merhabaappeals_001))
        Spacer(Modifier.height(12.dp))
        MerhabaCard {
            if (s != null) {
                Text(Str.f(R.string.fmt_appeal_reason, s.reason))
                if (s.expiresAt != null) Text(Str.f(R.string.fmt_appeal_expires, s.expiresAt.take(16).replace('T', ' ')), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else Text(Str.s(R.string.merhabaappeals_002))
        }
        Spacer(Modifier.height(16.dp))
        if (state.sent) Text(Str.s(R.string.merhabaappeals_003), color = MerhabaPrimary)
        else if (s != null) {
            OutlinedTextField(why, { why = it.take(2000) }, label = { Text(Str.s(R.string.merhabaappeals_004)) }, modifier = Modifier.fillMaxWidth(), minLines = 3)
            Spacer(Modifier.height(10.dp))
            MerhabaPrimaryButton(Str.s(R.string.merhabaappeals_005), { onAppeal(s.id, why) }, enabled = why.isNotBlank())
        }
        if (error != null) { Spacer(Modifier.height(8.dp)); Text(error, color = MaterialTheme.colorScheme.error) }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text(Str.s(R.string.callui_012)) }
    }
}

/**
 * The appeal, reachable from inside the app and not only from a refused sign-in: a suspended
 * account can still sign in to the API, so the same page has to exist on this side of the door.
 * It reuses the sign-in appeal screen, so there is one appeal UI and one place to fix it.
 */
@Composable
fun MerhabaAppealPage(api: () -> com.liqa.app.MerhabaApi?, onBack: () -> Unit) {
    var sanctions by remember { mutableStateOf<List<MSanction>?>(null) }
    var sent by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { api()?.sanctions() }
        when (r) {
            is com.liqa.app.Api.Ok -> sanctions = r.value
            is com.liqa.app.Api.Err -> error = com.liqa.app.apiErrorText(r)
            null -> error = Str.s(R.string.merhabaappeals_006)
        }
    }

    MerhabaAppealScreen(
        state = MState.Restricted(sanctions ?: emptyList(), sent),
        error = error,
        onAppeal = { id, why ->
            if (busy) return@MerhabaAppealScreen
            busy = true
            kotlinx.coroutines.MainScope().launch {
                val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { api()?.appeal(id, why) }
                busy = false
                when (r) {
                    is com.liqa.app.Api.Ok -> { sent = true; error = null }
                    is com.liqa.app.Api.Err -> error = com.liqa.app.apiErrorText(r)
                    null -> error = Str.s(R.string.merhabaappeals_007)
                }
            }
        },
        onBack = onBack,
    )
}
