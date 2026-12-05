package id.kruku.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kruku.app.data.model.Agent
import id.kruku.app.data.model.ChatMessage
import id.kruku.app.data.repository.AgentRepository
import id.kruku.app.data.repository.ChatRepository
import id.kruku.app.ui.components.AgentAvatar
import id.kruku.app.ui.components.KruKuCard
import id.kruku.app.ui.theme.KruKuDimens
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// ---------------------------------------------------------------------------
// Ruang tab (v0.6.12, owner's order): the tab stands alone as the chat
// page — one conversation per agent, the commander first. Project content
// lives on Beranda and the project pages; Ruang is chat only.
// ---------------------------------------------------------------------------

private val idLocale = Locale("id", "ID")

private fun dayDiff(ms: Long): Int {
    val startOfDay = { t: Long ->
        Calendar.getInstance().apply {
            timeInMillis = t
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    return ((startOfDay(System.currentTimeMillis()) - startOfDay(ms)) / 86_400_000L).toInt()
}

private fun chatTime(ms: Long): String =
    SimpleDateFormat("HH:mm", idLocale).format(Date(ms))

private fun chatDayLabel(ms: Long): String = when (dayDiff(ms)) {
    0 -> "Hari ini"
    1 -> "Kemarin"
    else -> SimpleDateFormat("d MMMM yyyy", idLocale).format(Date(ms))
}

private fun chatListTime(ms: Long): String = when {
    ms <= 0L -> ""
    dayDiff(ms) == 0 -> chatTime(ms)
    dayDiff(ms) == 1 -> "Kemarin"
    else -> SimpleDateFormat("dd/MM/yy", idLocale).format(Date(ms))
}

@Composable
fun ChatListScreen(
    chatRepository: ChatRepository,
    agentRepository: AgentRepository,
    onOpenChat: (agentId: String) -> Unit
) {
    val conversations by chatRepository.observeConversations()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val agents by agentRepository.observeAgents()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val convByAgent = conversations.associateBy { it.agentId }
    // Commander pinned first; the rest by latest activity, quiet agents last
    // (the agents flow already arrives role-ordered).
    val ordered = agents.sortedWith(
        compareByDescending<Agent> { it.id == "UTM-001" }
            .thenByDescending { convByAgent[it.id]?.lastAtMs ?: 0L }
    )
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = KruKuDimens.screenMargin),
        contentPadding = PaddingValues(vertical = KruKuDimens.space16),
        verticalArrangement = Arrangement.spacedBy(KruKuDimens.cardSpacing)
    ) {
        if (ordered.isEmpty()) {
            item {
                Text("Belum ada agen", style = MaterialTheme.typography.titleMedium)
            }
        }
        items(ordered, key = { it.id }) { agent ->
            val conv = convByAgent[agent.id]
            KruKuCard(onClick = { onOpenChat(agent.id) }) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space12)
                ) {
                    AgentAvatar(agent)
                    Column(Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                agent.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (conv != null && conv.lastAtMs > 0) {
                                Text(
                                    chatListTime(conv.lastAtMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                when {
                                    conv == null || conv.lastAtMs <= 0L -> agent.id
                                    conv.lastFromOwner -> "Kamu: ${conv.lastBody}"
                                    else -> conv.lastBody
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (conv != null && conv.unread > 0) {
                                Badge { Text("${conv.unread}") }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// One chat thread: native bubbles, owner right / agent left, day
// separators, pinned input. The backend marks incoming messages read
// when the thread is fetched.
// ---------------------------------------------------------------------------

private sealed interface ChatRow {
    data class Day(val label: String) : ChatRow
    data class Msg(val message: ChatMessage) : ChatRow
}

@Composable
fun ChatScreen(
    chatRepository: ChatRepository,
    agentRepository: AgentRepository,
    agentId: String
) {
    val messages by chatRepository.observeThread(agentId)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val agents by agentRepository.observeAgents()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val agent = agents.firstOrNull { it.id == agentId }

    val rows = remember(messages) {
        val out = mutableListOf<ChatRow>()
        var lastDayKey: String? = null
        val dayKeyFmt = SimpleDateFormat("yyyyMMdd", idLocale)
        for (m in messages) {
            val dayKey = dayKeyFmt.format(Date(m.atMs))
            if (dayKey != lastDayKey) {
                out += ChatRow.Day(chatDayLabel(m.atMs))
                lastDayKey = dayKey
            }
            out += ChatRow.Msg(m)
        }
        out
    }

    val listState = rememberLazyListState()
    LaunchedEffect(rows.size) {
        if (rows.isNotEmpty()) listState.scrollToItem(rows.lastIndex)
    }

    var input by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize()) {
        if (agent != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = KruKuDimens.screenMargin,
                        vertical = KruKuDimens.space8
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space12)
            ) {
                AgentAvatar(agent)
                Column {
                    Text(agent.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${agent.id} · ${agent.role.label} · ${agent.status.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = KruKuDimens.screenMargin),
            contentPadding = PaddingValues(vertical = KruKuDimens.space12),
            verticalArrangement = Arrangement.spacedBy(KruKuDimens.space8)
        ) {
            items(rows, key = { row ->
                when (row) {
                    is ChatRow.Day -> "day-${row.label}"
                    is ChatRow.Msg -> row.message.id
                }
            }) { row ->
                when (row) {
                    is ChatRow.Day -> Box(
                        Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            row.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .padding(
                                    horizontal = KruKuDimens.space12,
                                    vertical = KruKuDimens.space4
                                )
                        )
                    }
                    is ChatRow.Msg -> ChatBubble(row.message)
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(
                    horizontal = KruKuDimens.screenMargin,
                    vertical = KruKuDimens.space8
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Tulis pesan") },
                maxLines = 4,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                enabled = input.isNotBlank(),
                onClick = {
                    val text = input.trim()
                    if (text.isEmpty()) return@IconButton
                    input = ""
                    scope.launch { chatRepository.sendChat(agentId, text) }
                }
            ) {
                Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Kirim")
            }
        }
    }
}

@Composable
private fun ChatBubble(message: ChatMessage) {
    val owner = message.fromOwner
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (owner) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 16.dp, topEnd = 16.dp,
                        bottomStart = if (owner) 16.dp else 4.dp,
                        bottomEnd = if (owner) 4.dp else 16.dp
                    )
                )
                .background(
                    if (owner) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceContainerHigh
                )
                .padding(
                    horizontal = KruKuDimens.space12,
                    vertical = KruKuDimens.space8
                )
        ) {
            Text(
                message.body,
                style = MaterialTheme.typography.bodyMedium,
                color = if (owner) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurface
            )
            Text(
                if (owner && message.read) "${chatTime(message.atMs)} · Dibaca"
                else chatTime(message.atMs),
                style = MaterialTheme.typography.labelSmall,
                color = if (owner) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.75f)
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.End)
            )
        }
    }
}
