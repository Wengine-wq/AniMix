package app.animix.ui.screens.profile

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.animix.AppGraph
import app.animix.core.Platform
import app.animix.core.nowMillis
import app.animix.data.account.HorizonHandoff
import app.animix.data.link.LinkPeer
import app.animix.data.link.LinkState
import app.animix.data.link.NearbyDevice
import app.animix.ui.components.*
import app.animix.ui.icons.AniMixIcons
import app.animix.ui.navigation.Navigator
import app.animix.ui.navigation.Route
import app.animix.ui.theme.AniMixTheme
import app.animix.ui.theme.LocalUiPerformance
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A clock for «в сети» and «5 минут назад»: link state changes only on news, time moves on its own. */
@Composable
private fun rememberNow(step: Long = 5_000): Long {
    var now by remember { mutableStateOf(nowMillis()) }
    LaunchedEffect(step) { while (true) { delay(step); now = nowMillis() } }
    return now
}

internal fun linkIcon(platform: String): ImageVector = if (platform == "Android") AniMixIcons.Phone else AniMixIcons.Monitor

/**
 * Settings → «Устройства»: Horizon Link without a server. What it does in one plate, the linked devices
 * (online, what they play, last sync), and linking a new one — a code and a QR code here, nearby devices
 * waiting to be linked below them.
 */
@Composable
internal fun DevicesSection(graph: AppGraph, navigator: Navigator) {
    val link by graph.link.state.collectAsState()
    val now = rememberNow()
    val askNetwork = app.animix.data.link.rememberLocalNetworkRequest()
    DisposableEffect(Unit) { askNetwork(); val release = graph.link.watch(); onDispose { release(); graph.link.closePairing() } }
    var linking by remember { mutableStateOf(false) }
    val colors = AniMixTheme.colors

    GlassPlate {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LinkPulse(active = link.running && !link.offline)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Txt("Horizon Link", AniMixTheme.type.micro, color = colors.accentText)
                Txt("Телефон и ПК — одна коллекция", AniMixTheme.type.subheading)
            }
        }
        Spacer(Modifier.height(12.dp))
        Txt("Устройства в одной сети Wi-Fi находят друг друга сами. Свяжите их один раз — списки, позиции, достижения и часы будут сходиться, а серию можно передать с экрана на экран.",
            AniMixTheme.type.caption)
        Spacer(Modifier.height(12.dp))
        Txt(when {
            link.offline -> "Нет сети Wi-Fi — подключитесь, и устройства найдутся."
            !link.running -> "Horizon Link выключен на этом устройстве."
            else -> "Это устройство видно в сети"
        }, AniMixTheme.type.micro, color = if (link.offline || !link.running) colors.danger else colors.textSecondary)
    }

    Spacer(Modifier.height(28.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Txt("Связанные", AniMixTheme.type.heading, modifier = Modifier.weight(1f))
        if (link.peers.any { link.online(it.id, now) }) Chip(if (link.syncing.isNotEmpty()) "Синхронизируем…" else "Синхронизировать", false,
            { if (link.syncing.isEmpty()) graph.link.syncAll() }, icon = AniMixIcons.Sync)
    }
    Spacer(Modifier.height(12.dp))
    if (link.peers.isEmpty()) {
        Panel {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                RowIcon(AniMixIcons.Link)
                Spacer(Modifier.width(12.dp))
                Txt("Пока ни одного. Свяжите телефон с ПК — это займёт полминуты.", AniMixTheme.type.caption, modifier = Modifier.weight(1f))
            }
        }
    } else Panel {
        link.peers.sortedByDescending { it.pairedAt }.forEachIndexed { index, peer ->
            if (index > 0) RowDivider()
            PeerRow(graph, navigator, peer, link, now)
        }
    }
    link.error?.let { Txt(it, AniMixTheme.type.caption, color = colors.danger, modifier = Modifier.padding(top = 10.dp, start = 4.dp)) }

    Spacer(Modifier.height(20.dp))
    if (!linking) {
        PrimaryButton("Связать новое устройство", { linking = true; graph.link.openPairing() }, Modifier.fillMaxWidth(),
            icon = AniMixIcons.Link, enabled = link.running)
    } else {
        LinkingPanel(graph, link, onClose = { linking = false; graph.link.closePairing() })
    }
    LaunchedEffect(link.offer, linking) {
        // The code lives five minutes; an expired one closes the panel instead of showing dead digits.
        if (linking && link.offer == null) { delay(400); if (graph.link.state.value.offer == null) linking = false }
    }

    Spacer(Modifier.height(16.dp))
    Txt("Связь идёт напрямую и зашифрована, серверы AniMix для неё не нужны." +
        if (Platform.name == "Windows") " Если Windows спросит про доступ к сети — разрешите его для частных сетей." else "",
        AniMixTheme.type.micro, modifier = Modifier.padding(horizontal = 4.dp))
}

/** A soft ring that breathes outward while this device is visible on the network. */
@Composable
private fun LinkPulse(active: Boolean) {
    val colors = AniMixTheme.colors
    val animate = active && LocalUiPerformance.current.animations
    val wave = if (animate) rememberInfiniteTransition().animateFloat(0f, 1f,
        infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart)).value else 0f
    Box(Modifier.size(48.dp).drawBehind {
        if (animate) drawCircle(colors.accent.copy(alpha = 0.28f * (1f - wave)), radius = size.minDimension / 2 * (0.7f + 0.5f * wave))
    }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(if (active) colors.accentSoft else colors.chip), contentAlignment = Alignment.Center) {
            Icon(AniMixIcons.Wifi, null, Modifier.size(20.dp), tint = if (active) colors.accent else colors.textMuted)
        }
    }
}

@Composable
private fun PeerRow(graph: AppGraph, navigator: Navigator, peer: LinkPeer, link: LinkState, now: Long) {
    val colors = AniMixTheme.colors
    val scope = rememberCoroutineScope()
    var open by remember(peer.id) { mutableStateOf(false) }
    var confirm by remember(peer.id) { mutableStateOf(false) }
    val online = link.online(peer.id, now)
    val playing = link.playing[peer.id]?.takeIf { online }
    Column(Modifier.fillMaxWidth().clickable { open = !open; confirm = false }) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                RowIcon(linkIcon(peer.platform), enabled = online)
                if (online) Box(Modifier.align(Alignment.BottomEnd).size(10.dp).clip(CircleShape).background(colors.background).padding(2.dp)
                    .clip(CircleShape).background(colors.accent))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Txt(peer.name, AniMixTheme.type.bodyStrong, maxLines = 2)
                Txt(when {
                    peer.id in link.revoked -> "Связь удалена на том устройстве"
                    peer.id in link.syncing -> "Синхронизируем…"
                    online -> "В сети" + (peer.lastSyncAt?.let { " · синхронизировано ${ago(it, now)}" } ?: "")
                    else -> link.seen[peer.id]?.let { "Не в сети · был ${ago(it, now)}" } ?: "Не в сети"
                }, AniMixTheme.type.caption, color = if (peer.id in link.revoked) colors.danger else colors.textSecondary)
            }
            if (peer.id in link.syncing) LoadingIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            else Icon(if (open) AniMixIcons.ChevronUp else AniMixIcons.ChevronDown, null, Modifier.size(16.dp), tint = colors.textMuted)
        }
        if (playing != null) {
            // What is on the other screen right now, and the shortest way to have it here.
            Row(Modifier.fillMaxWidth().padding(start = RowTextInset, end = 14.dp, bottom = 12.dp)
                .clip(AniMixTheme.shapes.medium).background(colors.accentSoft).padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(AniMixIcons.Play, null, Modifier.size(14.dp), tint = colors.accent)
                Spacer(Modifier.width(8.dp))
                Txt("${playing.anime.title} · серия ${playing.episode}", AniMixTheme.type.caption, color = colors.textPrimary, maxLines = 1,
                    modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Chip("Продолжить здесь", true, {
                    graph.link.pull(peer.id)?.let { item -> continueHere(graph, navigator, item) }
                })
            }
        }
        MotionColumn(open) {
            Row(Modifier.fillMaxWidth().padding(start = RowTextInset, end = 14.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (confirm) {
                    SecondaryButton("Отмена", { confirm = false }, Modifier.weight(1f))
                    SecondaryButton("Отвязать", { scope.launch { graph.link.unpair(peer.id) } }, Modifier.weight(1f), icon = AniMixIcons.Close)
                } else {
                    SecondaryButton("Синхронизировать", { scope.launch { runCatching { graph.link.synchronize(peer.id, manual = true) } } },
                        Modifier.weight(1f), icon = AniMixIcons.Sync, enabled = online && peer.id !in link.syncing)
                    SecondaryButton("Отвязать", { confirm = true }, Modifier.weight(1f), icon = AniMixIcons.Close)
                }
            }
            if (confirm) Txt("Списки на обоих устройствах останутся как есть — они просто перестанут сходиться.", AniMixTheme.type.micro,
                modifier = Modifier.padding(start = RowTextInset, end = 14.dp, bottom = 14.dp))
        }
    }
}

@Composable
private fun MotionColumn(visible: Boolean, content: @Composable ColumnScope.() -> Unit) =
    app.animix.ui.theme.MotionVisibility(visible) { Column(content = content) }

private fun ago(at: Long, now: Long): String {
    val minutes = (now - at).coerceAtLeast(0) / 60_000
    return when {
        minutes < 1 -> "только что"
        minutes < 60 -> "$minutes мин назад"
        minutes < 24 * 60 -> "${minutes / 60} ч назад"
        else -> lastSeenLabel(at).replaceFirstChar { it.lowercase() }
    }
}

/**
 * Linking: this device's code (large, in two groups of three) and QR code with the time it stays valid,
 * and below them the devices nearby that are waiting too — a tap there asks for the code on their screen.
 */
@Composable
private fun LinkingPanel(graph: AppGraph, link: LinkState, onClose: () -> Unit) {
    val colors = AniMixTheme.colors
    val offer = link.offer
    var entering by remember { mutableStateOf<NearbyDevice?>(null) }
    val now = rememberNow(1_000)
    Panel {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt("Новое устройство", AniMixTheme.type.subheading, modifier = Modifier.weight(1f))
                IconCircle(AniMixIcons.Close, onClose, contentDescription = "Закрыть")
            }
            Spacer(Modifier.height(6.dp))
            Txt("На другом устройстве откройте «Настройки → Устройства» и нажмите «Связать». Оно появится ниже — или введите там этот код.",
                AniMixTheme.type.caption)
            if (offer != null) {
                Spacer(Modifier.height(18.dp))
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val wide = maxWidth >= 520.dp
                    val qr = remember(offer.link) { app.animix.data.link.qrModules(offer.link) }
                    if (wide && qr != null) Row(verticalAlignment = Alignment.CenterVertically) {
                        CodeBlock(offer.code, offer.expiresAt, now, Modifier.weight(1f))
                        Spacer(Modifier.width(20.dp))
                        QrBlock(qr)
                    } else Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        CodeBlock(offer.code, offer.expiresAt, now, Modifier.fillMaxWidth())
                        if (qr != null && Platform.name != "Android") { Spacer(Modifier.height(16.dp)); QrBlock(qr) }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Txt("Рядом", AniMixTheme.type.label, color = colors.textSecondary)
            Spacer(Modifier.height(8.dp))
            if (link.nearby.isEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                LoadingIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Txt("Ищем AniMix в этой сети…", AniMixTheme.type.caption)
            } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                link.nearby.sortedBy { it.name }.forEach { near ->
                    Row(Modifier.fillMaxWidth().clip(AniMixTheme.shapes.medium).background(colors.chip).rim(AniMixTheme.shapes.medium, accent = false)
                        .clickable { entering = near }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        RowIcon(linkIcon(near.platform))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Txt(near.name, AniMixTheme.type.bodyStrong, maxLines = 1)
                            Txt("Готово к связи", AniMixTheme.type.caption)
                        }
                        Txt("Ввести код", AniMixTheme.type.label, color = colors.accent)
                    }
                }
            }
        }
    }
    entering?.let { near -> PairCodeDialog(graph, near) { entering = null } }
}

@Composable
private fun CodeBlock(code: String, expiresAt: Long, now: Long, modifier: Modifier) {
    val colors = AniMixTheme.colors
    val left = ((expiresAt - now) / 1000).coerceAtLeast(0)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Txt("Код этого устройства", AniMixTheme.type.micro, color = colors.textSecondary)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.semantics(mergeDescendants = true) { contentDescription = "Код ${code.toList().joinToString(" ")}" },
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            code.forEachIndexed { index, digit ->
                if (index == 3) Spacer(Modifier.width(8.dp))
                Box(Modifier.size(width = 38.dp, height = 50.dp).clip(AniMixTheme.shapes.small).background(colors.surface.copy(alpha = 0.7f))
                    .rim(AniMixTheme.shapes.small, accent = true), contentAlignment = Alignment.Center) {
                    Txt(digit.toString(), AniMixTheme.type.title, color = colors.textPrimary)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Txt("Действует ещё ${left / 60}:${(left % 60).toString().padStart(2, '0')}", AniMixTheme.type.micro)
    }
}

/** A QR code on a white plate with a quiet margin: cameras read black on white, whatever the theme. */
@Composable
private fun QrBlock(modules: List<BooleanArray>) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(172.dp).clip(AniMixTheme.shapes.medium).background(Color.White).padding(12.dp)
            .semantics { contentDescription = "QR-код для телефона" }) {
            val count = modules.size
            val cell = size.minDimension / count
            for (y in 0 until count) for (x in 0 until count) if (modules[y][x]) {
                drawRoundRect(Color(0xFF111114), Offset(x * cell, y * cell), Size(cell + 0.4f, cell + 0.4f), CornerRadius(cell * 0.2f))
            }
        }
        Spacer(Modifier.height(8.dp))
        Txt("Или наведите камеру телефона", AniMixTheme.type.micro, align = TextAlign.Center)
    }
}

/** The six digits shown on [near]: one field drawn as six cells, a button and what went wrong. */
@Composable
private fun PairCodeDialog(graph: AppGraph, near: NearbyDevice, onDismiss: () -> Unit) {
    val colors = AniMixTheme.colors
    val scope = rememberCoroutineScope()
    var digits by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    fun submit() {
        if (digits.length != 6 || busy) return
        busy = true; error = null
        scope.launch {
            try { graph.link.pairWith(near, digits); done = true; delay(900); onDismiss() }
            catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) { error = failure.message ?: "Не удалось связать устройства."; digits = "" }
            finally { busy = false }
        }
    }
    AniMixDialog(onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RowIcon(linkIcon(near.platform))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Txt("Связать с «${near.name}»", AniMixTheme.type.heading, maxLines = 2)
                Txt("Введите код с его экрана", AniMixTheme.type.caption)
            }
        }
        Spacer(Modifier.height(20.dp))
        if (done) {
            Row(Modifier.fillMaxWidth().clip(AniMixTheme.shapes.medium).background(colors.accentSoft).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(AniMixIcons.Check, null, Modifier.size(18.dp), tint = colors.accent)
                Spacer(Modifier.width(10.dp))
                Txt("Связано. Сводим коллекции…", AniMixTheme.type.bodyStrong)
            }
        } else {
            BasicTextField(digits, { value -> digits = value.filter { it.isDigit() }.take(6); if (digits.length == 6) submit() },
                Modifier.fillMaxWidth().focusRequester(focus), singleLine = true, enabled = !busy,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                    repeat(6) { index ->
                        if (index == 3) Spacer(Modifier.width(8.dp))
                        val filled = index < digits.length
                        val current = index == digits.length
                        Box(Modifier.size(width = 40.dp, height = 52.dp).clip(AniMixTheme.shapes.small).background(colors.chip)
                            .border(if (current) 1.5.dp else 1.dp, if (current) colors.accent else colors.outline, AniMixTheme.shapes.small),
                            contentAlignment = Alignment.Center) {
                            if (filled) Txt(digits[index].toString(), AniMixTheme.type.title)
                        }
                    }
                }
            }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            Spacer(Modifier.height(12.dp))
            Txt(error ?: if (busy) "Связываем…" else "Оба устройства должны быть в одной сети Wi-Fi.", AniMixTheme.type.caption,
                color = if (error != null) colors.danger else colors.textSecondary)
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Отмена", onDismiss, Modifier.weight(1f))
                PrimaryButton(if (busy) "Связываем…" else "Связать", ::submit, Modifier.weight(1f), icon = AniMixIcons.Link, enabled = digits.length == 6 && !busy)
            }
        }
    }
}

/** A QR code read by the system camera opened AniMix: one question, over any screen. */
@Composable
fun PairRequestDialog(graph: AppGraph) {
    val link by graph.link.state.collectAsState()
    val request = link.request ?: return
    val colors = AniMixTheme.colors
    val scope = rememberCoroutineScope()
    var busy by remember(request) { mutableStateOf(false) }
    var error by remember(request) { mutableStateOf<String?>(null) }
    AniMixDialog({ if (!busy) graph.link.dismissRequest() }) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(colors.accentSoft), contentAlignment = Alignment.Center) {
            Icon(AniMixIcons.Link, null, Modifier.size(24.dp), tint = colors.accent)
        }
        Spacer(Modifier.height(16.dp))
        Txt("Horizon Link", AniMixTheme.type.micro, color = colors.accentText)
        Txt("Связать с «${request.name}»?", AniMixTheme.type.heading)
        Spacer(Modifier.height(8.dp))
        Txt(error ?: "Коллекции этих устройств будут сходиться, а серии — передаваться с экрана на экран. Нужна одна сеть Wi-Fi.",
            AniMixTheme.type.caption, color = if (error != null) colors.danger else colors.textSecondary)
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Не сейчас", { graph.link.dismissRequest() }, Modifier.weight(1f), enabled = !busy)
            PrimaryButton(if (busy) "Связываем…" else "Связать", {
                busy = true; error = null
                scope.launch {
                    try { graph.link.acceptRequest() }
                    catch (cancel: CancellationException) { throw cancel }
                    catch (failure: Exception) { error = failure.message ?: "Не удалось связать устройства." }
                    finally { busy = false }
                }
            }, Modifier.weight(1f), icon = AniMixIcons.Link, enabled = !busy)
        }
    }
}

/** Horizon Link in the player's top bar: only once a device is linked, so nobody meets a dead button. */
@Composable
fun HorizonButton(graph: AppGraph) {
    val link by graph.link.state.collectAsState()
    if (link.peers.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    app.animix.ui.player.PlayerChip("Horizon Link", AniMixIcons.Share) { open = true }
    if (open) HorizonSheet(graph) { open = false }
}

@Composable
fun HorizonSheet(graph: AppGraph, onDismiss: () -> Unit) {
    val link by graph.link.state.collectAsState()
    val scope = rememberCoroutineScope()
    val now = rememberNow(2_000)
    var notice by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) { val release = graph.link.watch(); onDispose(release) }
    AniMixSheet(onDismiss, title = "Horizon Link", subtitle = "Продолжить эту серию на другом своём устройстве") {
        val online = link.peers.filter { link.online(it.id, now) }
        if (online.isEmpty()) {
            Txt("Связанные устройства не в сети. Откройте на них AniMix в этой же сети Wi-Fi — они появятся здесь через пару секунд.",
                AniMixTheme.type.caption)
        } else Panel {
            online.forEachIndexed { index, peer ->
                if (index > 0) RowDivider()
                NavRow(peer.name, linkIcon(peer.platform), {
                    if (sending == null) scope.launch {
                        sending = peer.id
                        notice = try { graph.link.send(peer.id); "Отправлено. Здесь видео встанет на паузу, когда «${peer.name}» откроет серию." }
                        catch (cancel: CancellationException) { throw cancel }
                        catch (failure: Exception) { failure.message ?: "Передача не удалась. Проверьте устройство и повторите." }
                        finally { sending = null }
                    }
                }, trailing = if (sending == peer.id) "Отправляем…" else "Передать")
            }
        }
        val offline = link.peers.filterNot { link.online(it.id, now) }
        if (offline.isNotEmpty() && online.isNotEmpty()) {
            Txt("Не в сети: " + offline.joinToString { it.name }, AniMixTheme.type.micro, modifier = Modifier.padding(top = 12.dp, start = 4.dp))
        }
        notice?.let { Txt(it, AniMixTheme.type.caption, color = AniMixTheme.colors.accentText, modifier = Modifier.padding(top = 12.dp, start = 4.dp)) }
        Spacer(Modifier.height(12.dp))
    }
}

private fun continueHere(graph: AppGraph, navigator: Navigator, item: HorizonHandoff) {
    val play = item.playback
    graph.watchFlow.pause()
    graph.library.saveEpisodePosition(play.anime, play.episode, play.positionMs)
    graph.settings.update { it.copy(preferredQuality = play.quality, dubbingByAnime = it.dubbingByAnime + (play.anime.key to play.dubbingKey)) }
    graph.link.receive(item)
    navigator.push(Route.Watch(play.anime, play.episode, item.id))
}

/** An episode sent from a linked device: shown above any screen, with where it came from and the time. */
@Composable
fun HorizonIncoming(graph: AppGraph, navigator: Navigator) {
    val link by graph.link.state.collectAsState()
    val item = link.incoming.firstOrNull() ?: return
    val from = link.peers.firstOrNull { it.id == item.source }
    val colors = AniMixTheme.colors
    AniMixDialog({ graph.link.decline(item) }, maxWidth = 400.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RowIcon(linkIcon(from?.platform ?: ""))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Txt("Horizon Link · с «${from?.name ?: "другого устройства"}»", AniMixTheme.type.micro, color = colors.accentText, maxLines = 1)
                Txt("Продолжить здесь?", AniMixTheme.type.heading)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().clip(AniMixTheme.shapes.medium).background(colors.chip).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            RemoteImage(item.playback.anime.posterUrl, Modifier.size(width = 44.dp, height = 62.dp), shape = AniMixTheme.shapes.small)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Txt(item.playback.anime.title, AniMixTheme.type.bodyStrong, maxLines = 2)
                val seconds = item.playback.positionMs / 1000
                Txt("Серия ${item.playback.episode} · ${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}", AniMixTheme.type.caption)
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Позже", { graph.link.decline(item) }, Modifier.weight(1f))
            PrimaryButton("Продолжить", { continueHere(graph, navigator, item) }, Modifier.weight(1f), icon = AniMixIcons.Play)
        }
    }
}
