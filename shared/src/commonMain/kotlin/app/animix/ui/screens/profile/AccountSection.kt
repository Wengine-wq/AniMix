package app.animix.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.animix.AppGraph
import app.animix.core.Platform
import app.animix.ui.components.*
import app.animix.ui.icons.AniMixIcons
import app.animix.ui.navigation.Navigator
import app.animix.ui.navigation.Route
import app.animix.ui.theme.AniMixTheme

/**
 * Settings → «Аккаунт» in 1.5: the local profile is the profile. Who you are, a plain note that the
 * online profile is paused (the dialog explains it in full), the linked devices that took over
 * syncing, and Shikimori for importing lists. No sign-in, no sign-out: nothing here needs a server.
 */
@Composable
internal fun AccountSection(graph: AppGraph, navigator: Navigator) {
    val library by graph.library.state.collectAsState()
    val shikimori by graph.shikimoriAccount.user.collectAsState()
    val link by graph.link.state.collectAsState()
    val colors = AniMixTheme.colors
    var explain by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { graph.shikimoriAccount.load() }
    if (explain) ServerPauseDialog({ explain = false }, onDevices = { navigator.push(Route.SettingsSection("Devices")) })
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProfileAvatar(library.profile, 72.dp, level = graph.level.collectAsState().value)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Txt(library.profile.name, AniMixTheme.type.heading, maxLines = 2)
                Txt("Локальный профиль · всё хранится на этом устройстве", AniMixTheme.type.caption, maxLines = 2, modifier = Modifier.padding(top = 2.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        SecondaryButton("Изменить профиль", { navigator.push(Route.EditProfile()) }, Modifier.fillMaxWidth(), icon = AniMixIcons.Edit)

        Section("Синхронизация")
        Panel {
            AccountRow(AniMixIcons.Link, "Horizon Link", when (link.peers.size) {
                0 -> "Свяжите телефон и ПК по Wi-Fi"
                1 -> "Связано с «${link.peers.first().name}»"
                else -> "Связано устройств: ${link.peers.size}"
            }, trailing = if (link.peers.isEmpty()) "Связать" else "Открыть", onClick = { navigator.push(Route.SettingsSection("Devices")) })
            Divider()
            AccountRow(AniMixIcons.CloudOff, "Онлайн-профиль", "Серверы AniMix на паузе", trailing = "Почему", onClick = { explain = true })
        }

        Section("Привязки")
        Panel {
            AccountRow(AniMixIcons.Share, "Shikimori", shikimori?.let { "Подключён: ${it.nickname}" } ?: "Для импорта списков",
                trailing = if (shikimori != null) "Открыть" else "Подключить",
                onClick = { navigator.push(Route.SettingsSection("Import")) })
        }
        Txt("Списки, история, уровень и достижения никуда не делись — они на этом устройстве.", AniMixTheme.type.micro,
            color = colors.textSecondary, modifier = Modifier.padding(top = 10.dp, start = 4.dp))
    }
}

@Composable
private fun Section(title: String) {
    Spacer(Modifier.height(32.dp))
    Txt(title, AniMixTheme.type.heading)
    Spacer(Modifier.height(12.dp))
}

@Composable
internal fun AccountDivider() = RowDivider()

@Composable
private fun Divider() = AccountDivider()

/** A row in an account panel; without [onClick] it only informs and shows no tap target. */
@Composable
internal fun AccountRow(icon: ImageVector, title: String, subtitle: String, trailing: String? = null, enabled: Boolean = true, onClick: (() -> Unit)? = null) {
    val colors = AniMixTheme.colors
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null && enabled) Modifier.clickable(onClick = onClick) else Modifier).padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon, enabled = enabled)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Txt(title, AniMixTheme.type.bodyStrong, color = if (enabled) colors.textPrimary else colors.textSecondary)
            Txt(subtitle, AniMixTheme.type.caption)
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            Txt(trailing, AniMixTheme.type.label, color = if (enabled && onClick != null) colors.accent else colors.textMuted)
        }
    }
}
