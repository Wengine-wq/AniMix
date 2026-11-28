package app.animix.ui.screens.profile

import androidx.compose.foundation.background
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
import app.animix.ui.components.*
import app.animix.ui.icons.AniMixIcons
import app.animix.ui.navigation.Navigator
import app.animix.ui.navigation.Route
import app.animix.ui.theme.AniMixTheme
import kotlinx.coroutines.launch

/**
 * AniMix 1.5: the account server is paused. Everything that needed it (Google sign-in, friends, the
 * online profile and cloud sync) answers with this one dialog: what happened in one sentence, what keeps
 * working, and the way phone and PC stay together now — Horizon Link over Wi-Fi.
 */
@Composable
fun ServerPauseDialog(onDismiss: () -> Unit, onDevices: (() -> Unit)? = null, feature: String? = null) {
    val colors = AniMixTheme.colors
    AniMixDialog(onDismiss) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(colors.accentSoft), contentAlignment = Alignment.Center) {
            Icon(AniMixIcons.CloudOff, null, Modifier.size(24.dp), tint = colors.accent)
        }
        Spacer(Modifier.height(16.dp))
        Txt(feature?.let { "$it сейчас недоступны" } ?: "Серверы AniMix на паузе", AniMixTheme.type.heading)
        Spacer(Modifier.height(8.dp))
        Txt("AniMix приостанавливает работу своих серверов до неопределённого момента. Вход через Google, друзья и онлайн-профиль пока не работают.",
            AniMixTheme.type.caption, color = colors.textSecondary)
        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth().clip(AniMixTheme.shapes.medium).background(colors.chip).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PauseLine(AniMixIcons.Check, "Профиль, списки, история и достижения остаются на устройстве")
            PauseLine(AniMixIcons.Check, "Уровень, «Итоги года» и AniPulse считаются здесь же")
            PauseLine(AniMixIcons.Wifi, "Телефон и ПК теперь связываются напрямую по Wi-Fi — Horizon Link")
        }
        Spacer(Modifier.height(20.dp))
        PrimaryButton("Понятно", onDismiss, Modifier.fillMaxWidth())
        if (onDevices != null) {
            Spacer(Modifier.height(8.dp))
            SecondaryButton("Связать устройства", { onDismiss(); onDevices() }, Modifier.fillMaxWidth(), icon = AniMixIcons.Link)
        }
    }
}

@Composable
private fun PauseLine(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(icon, null, Modifier.padding(top = 1.dp).size(16.dp), tint = AniMixTheme.colors.accent)
        Spacer(Modifier.width(10.dp))
        Txt(text, AniMixTheme.type.caption, color = AniMixTheme.colors.textPrimary)
    }
}

/** A place that needed the server: the same calm page everywhere it can still be reached by a link. */
@Composable
internal fun ServerPausedPage(title: String, navigator: Navigator, padding: PaddingValues) {
    ScreenColumn(padding) {
        PageHeader(title, { navigator.back() }, Modifier.padding(top = 12.dp))
        Spacer(Modifier.height(48.dp))
        MessageState("Серверы AniMix на паузе", message = "AniMix приостанавливает работу своих серверов до неопределённого момента. " +
            "Ваш профиль и коллекция остаются на устройстве, а телефон и ПК связываются напрямую.",
            icon = AniMixIcons.CloudOff, actionLabel = "Связать устройства", onAction = { navigator.push(Route.SettingsSection("Devices")) },
            actionIcon = AniMixIcons.Link)
    }
}

/**
 * Once after the update, for whoever was signed in: their sync stopped, so they hear why and how
 * the devices stay together now. Remembered on the device, never shown again.
 */
@Composable
fun ServerPauseNotice(graph: AppGraph, navigator: Navigator) {
    val store = remember { app.animix.core.DiskStore(app.animix.core.Platform.dataDir) }
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val signedIn = runCatching { store.readChecked("animix-account.json") != null }.getOrDefault(false)
        val seen = runCatching { store.readChecked(SeenFile) != null }.getOrDefault(true)
        show = signedIn && !seen
    }
    if (show) ServerPauseDialog(onDismiss = {
        show = false
        graph.scope.launch { runCatching { store.writeChecked(SeenFile, "1.5") } }
    }, onDevices = { navigator.push(Route.SettingsSection("Devices")) })
}

private const val SeenFile = "server-pause-seen.txt"
