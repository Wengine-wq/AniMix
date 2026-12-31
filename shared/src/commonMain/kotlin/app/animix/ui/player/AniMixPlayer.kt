package app.animix.ui.player

import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawWithCache
import app.animix.ui.theme.MotionVisibility as AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import app.animix.ui.components.LoadingIndicator as CircularProgressIndicator
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import app.animix.ui.components.Panel
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import app.animix.ui.theme.AniMixMotion
import kotlin.math.roundToInt
import androidx.compose.ui.unit.dp
import app.animix.core.Platform
import app.animix.core.Settings
import app.animix.data.playback.*
import app.animix.data.skips.SkipPlan
import app.animix.model.Episode
import app.animix.model.SkipRange
import app.animix.ui.components.Txt
import app.animix.ui.components.pressScale
import app.animix.ui.components.rememberHaptics
import app.animix.ui.icons.AniMixIcons
import app.animix.ui.theme.AniMixTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlin.time.TimeSource
import kotlin.math.abs
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import app.animix.ui.theme.LocalUiPerformance

internal fun skipTarget(positionMs: Long, range: SkipRange?): Long? = range?.takeIf {
    it.startMs >= 0 && it.endMs > it.startMs && positionMs >= it.startMs && positionMs < it.endMs
}?.endMs

private const val SeekStepSeconds = 10
private const val SeekFeedbackMs = 1000L

internal data class SeekStep(val targetMs: Long, val deltaMs: Long, val direction: Int)

internal fun playerSeekStep(positionMs: Long, durationMs: Long, stepSeconds: Int, previous: SeekStep?): SeekStep {
    val target = (positionMs + stepSeconds * 1000L).coerceIn(0, durationMs.coerceAtLeast(0))
    val direction = if (stepSeconds >= 0) 1 else -1
    val previousDelta = previous?.takeIf { it.direction == direction }?.deltaMs ?: 0L
    return SeekStep(target, previousDelta + target - positionMs, direction)
}

private fun seekStepLabel(deltaMs: Long): String {
    if (deltaMs == 0L) return "0"
    val magnitude = abs(deltaMs)
    val whole = magnitude / 1000
    val fraction = (magnitude % 1000).toString().padStart(3, '0').trimEnd('0')
    return (if (deltaMs < 0) "−" else "+") + whole + if (fraction.isEmpty()) "" else ",$fraction"
}

/** Story-end boundary for resume/next-episode UI. Rewards additionally require actual coverage. */
internal fun watchedFromMs(durationMs: Long, ending: SkipRange?): Long? {
    if (durationMs <= 0) return null
    val endingStart = ending?.startMs?.takeIf { it > durationMs / 2 && it < durationMs }
    return endingStart ?: (durationMs * 0.92).toLong()
}

/**
 * Where to start an episode. A position saved inside the ending or the last minutes
 * means it was finished, so it starts over instead of ending at once.
 */
internal fun resumePositionMs(savedMs: Long, durationMs: Long?, ending: SkipRange?): Long {
    if (savedMs < 5_000) return 0
    val watchedFrom = durationMs?.let { watchedFromMs(it, ending) } ?: return savedMs
    return if (savedMs >= watchedFrom) 0 else savedMs
}

private fun timeLabel(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val rest = (seconds % 60).toString().padStart(2, '0')
    return if (hours > 0) "$hours:${minutes.toString().padStart(2, '0')}:$rest" else "$minutes:$rest"
}

private val isDesktop: Boolean get() = Platform.name != "Android"

/**
 * The AniMix player: the same overlay controls on both OSes, drawn over the picture.
 * Only the decoder and the video surface are native.
 */
@Composable
fun AniMixPlayer(
    stream: ResolvedStream,
    episode: Episode,
    settings: Settings,
    title: String,
    subtitle: String? = null,
    skips: suspend (durationSeconds: Double?) -> SkipPlan = { SkipPlan(episode.opening, episode.ending) },
    initialPositionMs: Long = 0,
    onProgress: (Long) -> Unit = {},
    /** A small picture of where one is in the episode, now and then: the cover of «Продолжить просмотр». */
    onFrame: ((ByteArray) -> Unit)? = null,
    onCompleted: () -> Unit = {},
    nextLabel: String? = null,
    onNext: (() -> Unit)? = null,
    onRefresh: (() -> Unit)? = null,
    onDownload: ((String) -> Unit)? = null,
    onQualityChange: (String) -> Unit = {},
    onAutoNextChoice: (Boolean) -> Unit = {},
    onFillScreenChange: (Boolean) -> Unit = {},
    /** The viewer switched the glow around letterboxed pictures on or off in the player's gear. */
    onAmbientGlowChange: (Boolean) -> Unit = {},
    onPlayback: (PlaybackUpdate) -> Unit = {},
    /** An opening or ending was skipped; the argument is the seconds saved. */
    onSkip: (Int) -> Unit = {},
    /** Session controls can block playback and bind the decoder to a background-safe deadline. */
    playbackAllowed: Boolean = true,
    onPlaybackRequest: () -> Unit = {},
    onPlayerBound: ((NativePlayer) -> (() -> Unit))? = null,
    horizon: (@Composable () -> Unit)? = null,
    onSnapshot: (PlayerSnapshot, SkipPlan) -> Unit = { _, _ -> },
    onEpisodeEnded: () -> Unit = {},
    /** Highest quality to start at (traffic saving on mobile data); the viewer can still pick more. */
    maxStartQuality: Int? = null,
    /** Called once, about five minutes before the end: time to get the next episode ready. */
    onApproachingEnd: () -> Unit = {},
    fullscreen: Boolean = false,
    onFullscreenChange: (Boolean) -> Unit = {},
    /** «Плеер+» on the watch screen may continue in a small window over other apps (Android). */
    pictureInPicture: Boolean = false,
    /** The viewer picked a speed in the gear; kept for the next episode. */
    onSpeedChange: (Float) -> Unit = {},
    playerFactory: () -> NativePlayer = ::createNativePlayer,
    modifier: Modifier = Modifier,
) {
    val backend = remember { runCatching(playerFactory) }
    val player = backend.getOrNull()
    if (player == null) {
        Box(modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(AniMixTheme.shapes.large).background(Color.Black), contentAlignment = Alignment.Center) {
            Txt("Не удалось запустить видеодвижок. Проверьте целостность сборки.", AniMixTheme.type.caption, color = Color.White, modifier = Modifier.padding(20.dp))
        }
        return
    }
    val state by player.state.collectAsState()
    val snapshotCallback by rememberUpdatedState(onSnapshot)
    val endedCallback by rememberUpdatedState(onEpisodeEnded)
    val bindCallback by rememberUpdatedState(onPlayerBound)
    val allowedNow by rememberUpdatedState(playbackAllowed)
    val playbackRequest by rememberUpdatedState(onPlaybackRequest)
    var hasLoaded by remember(player) { mutableStateOf(false) }
    DisposableEffect(player) {
        val unbind = bindCallback?.invoke(player)
        onDispose { unbind?.invoke() }
    }
    LaunchedEffect(playbackAllowed) {
        if (!playbackAllowed) player.pause()
    }
    val qualities = stream.qualities.keys.toList()
    var quality by remember { mutableStateOf(startQuality(qualities, settings.preferredQuality, maxStartQuality)) }
    val available = quality.takeIf { it in stream.qualities } ?: qualities.first()
    var reload by remember { mutableIntStateOf(0) }
    var fetchedPlan by remember { mutableStateOf(SkipPlan(episode.opening, episode.ending)) }
    val plan = remember(fetchedPlan, state.durationMs) {
        fun valid(range: SkipRange?): SkipRange? = range?.takeIf {
            it.startMs >= 0 && it.startMs < it.endMs && it.endMs <= state.durationMs
        } ?: range?.takeIf {
            // Providers with integer seconds can round the last boundary up by less than a second.
            it.preciseEndMs == null && it.startMs in 0 until state.durationMs &&
                it.endMs > state.durationMs && it.endMs - state.durationMs < 1_000
        }?.copy(preciseEndMs = state.durationMs)
        SkipPlan(valid(fetchedPlan.opening), valid(fetchedPlan.ending))
    }
    var openingSkipped by remember { mutableStateOf(false) }
    var endingSkipped by remember { mutableStateOf(false) }
    var completed by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var activity by remember { mutableIntStateOf(0) }
    var seekFeedback by remember { mutableStateOf<SeekStep?>(null) }
    var seekFeedbackGeneration by remember { mutableIntStateOf(0) }
    var lastVolume by remember { mutableFloatStateOf(1f) }
    var fill by remember { mutableStateOf(settings.fillScreen) }
    // «Плеер+» adds glass, glow and the small window; the simplified player is plain and light. Speed,
    // quality and the brightness and volume swipes are basic controls, so both players have them.
    val plus = settings.playerMode == app.animix.core.PlayerMode.Plus
    var speed by remember { mutableFloatStateOf(settings.playbackSpeed.coerceIn(0.5f, 2f)) }
    LaunchedEffect(player, speed, state.ready) { if (state.ready) player.setSpeed(speed) }
    val pip by PictureInPicture.active.collectAsState()
    val pipAllowed = pictureInPicture && plus && PictureInPicture.supported
    DisposableEffect(pipAllowed, state.playing) {
        PictureInPicture.eligible = pipAllowed && state.playing
        onDispose { PictureInPicture.eligible = false }
    }
    val fullscreenNow by rememberUpdatedState(fullscreen)
    val fullscreenChange by rememberUpdatedState(onFullscreenChange)
    // The small window shows the inline player; the fullscreen dialog would stay behind it.
    LaunchedEffect(pip) { if (pip && fullscreenNow) fullscreenChange(false) }
    val hardware = rememberPlayerHardware()
    var gesture by remember { mutableStateOf<Pair<Boolean, Float>?>(null) }
    LaunchedEffect(gesture) { if (gesture != null) { delay(900); gesture = null } }

    val watchedFrom = watchedFromMs(state.durationMs, plan.ending)
    val savedPosition: (Long) -> Long = { position -> if (watchedFrom != null && position >= watchedFrom) 0 else position }
    val progressCallback by rememberUpdatedState(onProgress)
    val completedCallback by rememberUpdatedState(onCompleted)
    val nextCallback by rememberUpdatedState(onNext)
    val savedPositionNow by rememberUpdatedState(savedPosition)
    val atEnd = state.ended
    val tracker = remember(player) { PlaybackTracker() }
    val playbackClock = remember(player) { TimeSource.Monotonic.markNow() }
    val playbackCallback by rememberUpdatedState(onPlayback)
    val skipCallback by rememberUpdatedState(onSkip)
    val currentPlan by rememberUpdatedState(plan)
    var endReported by remember { mutableStateOf(false) }
    fun flushViewing(forceEnd: Boolean = false) {
        val snapshot = player.state.value
        val skipPlan = currentPlan
        val boundary = watchedFromMs(snapshot.durationMs, skipPlan.ending)
        val reached = forceEnd || snapshot.ended || (boundary != null && snapshot.positionMs >= boundary)
        val credit = tracker.drain()
        if (credit.ranges.isNotEmpty() || (reached && !endReported)) {
            playbackCallback(PlaybackUpdate(credit, snapshot.durationMs, skipPlan.opening, skipPlan.ending, reached))
        }
        endReported = reached
    }
    val flushViewingNow by rememberUpdatedState<(Boolean) -> Unit>(::flushViewing)

    LaunchedEffect(player) {
        var lastFlush = 0L
        player.state.collect { snapshot ->
            val now = playbackClock.elapsedNow().inWholeMilliseconds
            tracker.sample(snapshot, now)
            snapshotCallback(snapshot, currentPlan)
            val boundary = watchedFromMs(snapshot.durationMs, currentPlan.ending)
            if (now - lastFlush >= 5_000 || !snapshot.playing || snapshot.ended ||
                (!endReported && boundary != null && snapshot.positionMs >= boundary)) {
                flushViewingNow(false)
                lastFlush = now
            }
        }
    }

    LaunchedEffect(stream, available, reload) {
        flushViewing(false)
        tracker.discontinuity()
        val snapshot = player.state.value
        val position = when {
            snapshot.ended -> 0
            snapshot.ready || snapshot.positionMs > 0 -> snapshot.positionMs
            else -> resumePositionMs(initialPositionMs, episode.durationSeconds?.times(1000L), episode.ending)
        }
        val play = allowedNow && (!hasLoaded || snapshot.playRequested || snapshot.playing)
        hasLoaded = true
        player.load(stream.qualities.getValue(available), stream.headers, position, play)
    }
    DisposableEffect(player) {
        onDispose {
            flushViewingNow(false)
            val last = player.state.value
            // Never overwrite a saved position with the 0 of an episode that did not start.
            if (last.ended) progressCallback(0) else if (last.ready) progressCallback(savedPositionNow(last.positionMs))
            player.release()
        }
    }
    // Skip times arrive once the length is known: AniSkip matches them to the release by length.
    LaunchedEffect(state.durationMs > 0) {
        if (state.durationMs > 0) fetchedPlan = skips(state.durationMs / 1000.0)
    }
    // A finished episode saved near its end starts over once its real length is known.
    var resumeChecked by remember { mutableStateOf(false) }
    LaunchedEffect(state.durationMs > 0, plan) {
        if (state.durationMs <= 0 || resumeChecked) return@LaunchedEffect
        resumeChecked = true
        if (initialPositionMs > 0 && resumePositionMs(initialPositionMs, state.durationMs, plan.ending) == 0L && state.positionMs > 0) {
            tracker.discontinuity(); player.seekTo(0)
        }
    }
    LaunchedEffect(state.positionMs / 5000, state.ready) {
        if (state.ready && !state.ended && state.positionMs > 0) progressCallback(savedPosition(state.positionMs))
    }
    // The last frame: taken on every pause and every half a minute of playback, so leaving the player at
    // any moment leaves a recent picture behind. The first seconds are skipped (logos, black).
    val frameCallback by rememberUpdatedState(onFrame)
    LaunchedEffect(player, state.playing, state.ready, plus, settings.batterySaver) {
        if (!state.ready || frameCallback == null) return@LaunchedEffect
        suspend fun take() {
            val now = player.state.value
            if (now.positionMs < 5_000 || now.ended || now.buffering) return
            runCatching { player.captureFrame() }.getOrNull()?.let { frameCallback?.invoke(it) }
        }
        if (!state.playing) { delay(350); take() }
        else if (plus && !settings.batterySaver) while (true) {
            delay(if (player.state.value.positionMs < 30_000) 8_000 else 30_000)
            take()
        }
    }
    LaunchedEffect(state.ended, state.ready && watchedFrom != null && state.positionMs >= watchedFrom) {
        val reached = state.ended || (state.ready && watchedFrom != null && state.positionMs >= watchedFrom)
        if (reached && !completed) { completed = true; completedCallback() }
    }

    fun show() { controlsVisible = true; activity++ }
    fun seekTo(target: Long) {
        flushViewing(false)
        tracker.discontinuity()
        player.seekTo(target.coerceIn(0, state.durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE))
    }
    fun jump(target: Long) {
        skipCallback(((target - player.state.value.positionMs) / 1000).toInt().coerceAtLeast(0))
        seekTo(target)
    }
    fun seekBy(seconds: Int) {
        val snapshot = player.state.value
        if (snapshot.durationMs <= 0) return
        val step = playerSeekStep(snapshot.positionMs, snapshot.durationMs, seconds, seekFeedback)
        if (step.targetMs != snapshot.positionMs) seekTo(step.targetMs)
        seekFeedback = step
        seekFeedbackGeneration++
        show()
    }
    fun togglePlay() {
        if (!allowedNow) { playbackRequest(); show(); return }
        if (state.playRequested || state.playing) player.pause() else player.play()
        show()
    }
    fun toggleMute() {
        if (state.volume > 0) { lastVolume = state.volume; player.setVolume(0f) } else player.setVolume(lastVolume.takeIf { it > 0 } ?: 1f)
        show()
    }
    fun pickQuality(label: String) { quality = label; onQualityChange(label) }
    fun toggleFill() { fill = !fill; onFillScreenChange(fill); show() }

    LaunchedEffect(state.positionMs / 250, state.playing, plan, settings.skipOpenings, settings.skipEndings) {
        if (!state.playing) return@LaunchedEffect
        if (settings.skipOpenings && !openingSkipped) skipTarget(state.positionMs, plan.opening)?.let { openingSkipped = true; jump(it); return@LaunchedEffect }
        if (settings.skipEndings && !endingSkipped) skipTarget(state.positionMs, plan.ending)?.let { endingSkipped = true; jump(it) }
    }
    LaunchedEffect(atEnd, settings.autoNextEpisode, settings.autoNextAsked) {
        // Asked once; after that the next episode just starts, without a countdown to watch.
        if (atEnd && allowedNow && onNext != null && settings.autoNextAsked && settings.autoNextEpisode) {
            delay(400)
            nextCallback?.invoke()
        }
    }
    LaunchedEffect(atEnd) {
        if (atEnd) { flushViewing(true); endedCallback() }
    }
    LaunchedEffect(controlsVisible, state.playing, activity) {
        if (controlsVisible && state.playing) { delay(3_000); controlsVisible = false }
    }
    LaunchedEffect(seekFeedbackGeneration) {
        if (seekFeedback != null) { delay(SeekFeedbackMs); seekFeedback = null }
    }
    val approachingEndCallback by rememberUpdatedState(onApproachingEnd)
    LaunchedEffect(state.durationMs > 0 && state.durationMs - state.positionMs < 300_000) {
        if (state.durationMs > 0 && state.ready && state.durationMs - state.positionMs < 300_000) approachingEndCallback()
    }
    val tapAction by rememberUpdatedState<() -> Unit> {
        if (isDesktop) togglePlay() else if (controlsVisible) controlsVisible = false else show()
    }
    val tapSeek by rememberUpdatedState<(Int) -> Unit> { direction -> seekBy(direction * SeekStepSeconds) }
    val showAction by rememberUpdatedState<() -> Unit>(::show)

    val skipPending = remember { mutableStateOf<Long?>(null) }
    val activeRange = if (state.seeking || skipPending.value != null) null else when {
        skipTarget(state.positionMs, plan.opening) != null -> "Пропустить опенинг" to plan.opening
        skipTarget(state.positionMs, plan.ending) != null -> "Пропустить эндинг" to plan.ending
        else -> null
    }
    LaunchedEffect(skipPending.value, state.positionMs, state.seeking) {
        val target = skipPending.value ?: return@LaunchedEffect
        if (!state.seeking && state.positionMs >= target) skipPending.value = null
    }
    LaunchedEffect(skipPending.value) {
        if (skipPending.value != null) { delay(1200); skipPending.value = null }
    }
    fun skipCurrent(range: SkipRange? = null): Boolean {
        val live = player.state.value
        if (live.seeking || skipPending.value != null) return false
        val target = if (range == null) skipTarget(live.positionMs, currentPlan.opening) ?: skipTarget(live.positionMs, currentPlan.ending)
            else skipTarget(live.positionMs, range)
        if (target == null) return false
        skipPending.value = target
        jump(target)
        return true
    }

    val frame: @Composable (Modifier) -> Unit = { frameModifier ->
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        BoxWithConstraints(
            frameModifier
                .background(Color.Black)
                .focusRequester(focus)
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.Spacebar, Key.K -> togglePlay()
                        Key.DirectionLeft, Key.J -> seekBy(-SeekStepSeconds)
                        Key.DirectionRight, Key.L -> seekBy(SeekStepSeconds)
                        Key.DirectionUp -> { player.setVolume(state.volume + 0.1f); show() }
                        Key.DirectionDown -> { player.setVolume(state.volume - 0.1f); show() }
                        Key.M -> toggleMute()
                        Key.F -> onFullscreenChange(!fullscreen)
                        Key.Z -> toggleFill()
                        Key.Escape -> if (fullscreen) onFullscreenChange(false) else return@onPreviewKeyEvent false
                        Key.N -> nextCallback?.invoke() ?: return@onPreviewKeyEvent false
                        Key.S -> if (!skipCurrent()) return@onPreviewKeyEvent false
                        else -> return@onPreviewKeyEvent false
                    }
                    true
                }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            when (event.type) {
                                PointerEventType.Move -> if (isDesktop) showAction()
                                PointerEventType.Scroll -> {
                                    val delta = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                    if (delta != 0f) { player.setVolume(player.state.value.volume - delta * 0.05f); show() }
                                }
                                else -> Unit
                            }
                        }
                    }
                }
                .pointerInput(Unit) {
                    coroutineScope {
                        var singleTap: Job? = null
                        var firstUpAt = 0L
                        var firstSide = 0
                        var seekUntil = 0L
                        fun tap() {
                            runCatching { focus.requestFocus() }
                            tapAction()
                        }
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            down.consume()
                            val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                            up.consume()
                            val side = if (up.position.x < size.width / 2f) -1 else 1
                            val interval = down.uptimeMillis - firstUpAt
                            val doubleTap = singleTap?.isActive == true && firstSide == side &&
                                interval in viewConfiguration.doubleTapMinTimeMillis..viewConfiguration.doubleTapTimeoutMillis
                            if (doubleTap || up.uptimeMillis < seekUntil) {
                                singleTap?.cancel()
                                tapSeek(side)
                                seekUntil = up.uptimeMillis + SeekFeedbackMs
                            } else {
                                if (singleTap?.isActive == true) { singleTap?.cancel(); tap() }
                                firstUpAt = up.uptimeMillis
                                firstSide = side
                                singleTap = launch {
                                    delay(viewConfiguration.doubleTapTimeoutMillis)
                                    tap()
                                }
                            }
                        }
                    }
                },
        ) {
            val overlayVisible = (controlsVisible || !state.playing || state.error != null) && !pip
            // The skip pill sits above the time pill, and above the bottom row when it is shown.
            val skipLift = when { !overlayVisible -> 20.dp; playerHasBottomRow(fullscreen, maxHeight.value) -> 132.dp; else -> 84.dp }
            // Glass needs the frame only while the controls are on screen.
            val performance = LocalUiPerformance.current
            val glassEnabled = plus && performance.liquid
            val backdrop = rememberUpdatedState(rememberFrameBackdrop(player, enabled = glassEnabled && overlayVisible, optical = true))
            val picture = remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
            VideoArea(player, state, zoomed = fill, glow = plus && settings.ambientGlow,
                onPicture = if (glassEnabled) { rect -> picture.value = rect } else null)
            // Fullscreen on a phone, in both players: swipe up or down on the left for brightness, on the right for volume.
            if (fullscreen && hardware != null && !pip) Box(Modifier.fillMaxSize().pointerInput(hardware) {
                var left = true
                detectVerticalDragGestures(
                    onDragStart = { offset -> left = offset.x < size.width / 2f },
                    onVerticalDrag = { change, amount ->
                        change.consume()
                        val step = -amount / (size.height * 0.8f)
                        if (left) { hardware.brightness = (hardware.brightness + step).coerceIn(0f, 1f); gesture = true to hardware.brightness }
                        else { hardware.volume = (hardware.volume + step).coerceIn(0f, 1f); gesture = false to hardware.volume }
                    },
                )
            })
            CompositionLocalProvider(LocalPlayerGlass provides if (glassEnabled) remember(backdrop, picture) { PlayerGlass(backdrop, picture) } else null) {
            PlayerOverlay(
                horizon = horizon,
                visible = overlayVisible,
                state = state,
                title = title,
                subtitle = subtitle,
                quality = available,
                qualities = qualities,
                plan = plan,
                fullscreen = fullscreen,
                hasNext = onNext != null,
                nextLabel = nextLabel,
                autoNext = settings.autoNextEpisode,
                onAutoNext = { onAutoNextChoice(it); show() },
                ambientGlow = settings.ambientGlow,
                onAmbientGlow = { onAmbientGlowChange(it); show() },
                onTogglePlay = ::togglePlay,
                onSeekBy = ::seekBy,
                seekFeedback = seekFeedback,
                onSeekTo = { seekFeedback = null; seekTo(it); show() },
                onScrub = { seekFeedback = null; show() },
                onQuality = { pickQuality(it); show() },
                onDownload = onDownload?.let { download -> { download(available) } },
                onFullscreen = { onFullscreenChange(!fullscreen) },
                fill = fill,
                onFill = ::toggleFill,
                onMute = ::toggleMute,
                onVolume = { player.setVolume(it); show() },
                onNext = { nextCallback?.invoke() },
                speed = speed,
                glowAvailable = plus,
                onSpeed = { value -> speed = value; onSpeedChange(value); show() },
                onPictureInPicture = if (pipAllowed) { { if (fullscreen) onFullscreenChange(false); PictureInPicture.enter() } } else null,
            )
            }
            gesture?.let { (brightness, value) -> GestureLevel(brightness, value, Modifier.align(Alignment.TopCenter).padding(top = 24.dp)) }
            activeRange?.takeIf { !atEnd && state.error == null && !pip }?.let { (label, range) ->
            Box(
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = skipLift),
            ) {
                AccentPill(label, AniMixIcons.SkipAhead) { if (skipCurrent(range)) show() }
            }
            }
            if (atEnd && state.error == null && !pip) {
                EndCard(
                    nextLabel = nextLabel,
                    hasNext = onNext != null,
                    ask = !settings.autoNextAsked,
                    auto = settings.autoNextAsked && settings.autoNextEpisode,
                    onNext = { nextCallback?.invoke() },
                    onChoice = { yes -> onAutoNextChoice(yes); if (yes) nextCallback?.invoke() },
                    onReplay = { if (allowedNow) { openingSkipped = false; endingSkipped = false; seekTo(0); player.play() } },
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            state.error?.let { message ->
                ErrorCard(
                    message = message,
                    refresh = onRefresh != null,
                    otherQualities = qualities.filter { it != available },
                    onRetry = { if (onRefresh != null) onRefresh() else reload++ },
                    onQuality = ::pickQuality,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
    }

    // Over the picture a press shows in white, whatever the theme.
    val animatePress = LocalUiPerformance.current.animations
    val pressOverVideo = remember(animatePress) { app.animix.ui.components.PressIndication(Color.White, animatePress) }
    CompositionLocalProvider(androidx.compose.foundation.LocalIndication provides pressOverVideo) {
    if (pip) {
        // The small window is the whole picture: no rounded card, no controls.
        frame(modifier.fillMaxSize())
    } else if (fullscreen) {
        PlayerFullscreen(onDismiss = { onFullscreenChange(false) }) { frame(Modifier.fillMaxSize()) }
        InlinePlayerFrame(modifier) { frameModifier -> Box(
            frameModifier.clip(AniMixTheme.shapes.large).background(Color.Black).clickable { onFullscreenChange(false) },
            contentAlignment = Alignment.Center,
        ) {
            Txt("Плеер открыт на весь экран", AniMixTheme.type.caption, color = Color.White.copy(alpha = 0.7f))
        } }
    } else {
        InlinePlayerFrame(modifier) { frame(it.clip(AniMixTheme.shapes.large)) }
    }
    }
}

/** Limit the inline picture to the visible window even inside a vertically scrolling page. */
@Composable
private fun InlinePlayerFrame(modifier: Modifier, content: @Composable (Modifier) -> Unit) {
    val windowHeight = with(androidx.compose.ui.platform.LocalDensity.current) {
        androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.toDp()
    }
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val width = if (windowHeight.value > 0) minOf(maxWidth, windowHeight * 0.78f * (16f / 9f)) else maxWidth
        content(Modifier.width(width).aspectRatio(16f / 9f))
    }
}

/** The timed part of the episode at the current position. */
internal fun chapterAt(positionMs: Long, plan: SkipPlan): String? = when {
    skipTarget(positionMs, plan.opening) != null -> "Опенинг"
    skipTarget(positionMs, plan.ending) != null -> "Эндинг"
    else -> null
}

/** What the glass capsules show through: the latest small frame copy and where the picture sits on screen. */
private class PlayerGlass(val backdrop: State<ImageBitmap?>, val picture: MutableState<androidx.compose.ui.geometry.Rect>)
private val LocalPlayerGlass = androidx.compose.runtime.staticCompositionLocalOf<PlayerGlass?> { null }

/** Samples the frame behind a Player+ control. The simple surface needs only a single fill. */
@Composable
private fun Modifier.frameGlass(shape: androidx.compose.ui.graphics.Shape, outlined: Boolean = true): Modifier {
    val glass = LocalPlayerGlass.current ?: return clip(shape).background(Color(0xBC101524))
    val lens = rememberVideoLens() ?: return clip(shape).background(Color(0xBC101524))
    val sampleLayer = rememberGraphicsLayer()
    var bounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    return this
        .onGloballyPositioned { bounds = it.boundsInRoot() }
        .clip(shape)
        .drawWithCache {
            if (size.width > 0f && size.height > 0f) sampleLayer.renderEffect = lens(size)
            onDrawBehind {
                val image = glass.backdrop.value
                val picture = glass.picture.value
                if (image != null && picture.width >= 1f && picture.height >= 1f) {
                    sampleLayer.record {
                        drawRect(Color(0xFF171D2C))
                        drawImage(image, srcOffset = IntOffset.Zero, srcSize = IntSize(image.width, image.height),
                            dstOffset = IntOffset((picture.left - bounds.left).roundToInt(), (picture.top - bounds.top).roundToInt()),
                            dstSize = IntSize(picture.width.roundToInt(), picture.height.roundToInt()), filterQuality = FilterQuality.Low)
                    }
                    drawLayer(sampleLayer)
                } else drawRect(Color(0xC313182B))
            }
        }
        .then(if (outlined) Modifier.border(0.5.dp, Color.White.copy(alpha = 0.16f), shape) else Modifier)
}

/** Room for the bottom row of the player. */
internal fun playerHasBottomRow(fullscreen: Boolean, heightDp: Float): Boolean = fullscreen || heightDp >= 300f

/** Shared controls use the same positions and gestures in both player modes. */
@Composable
private fun PlayerOverlay(
    horizon: (@Composable () -> Unit)?,
    visible: Boolean,
    state: PlayerSnapshot,
    title: String,
    subtitle: String?,
    quality: String,
    qualities: List<String>,
    plan: SkipPlan,
    fullscreen: Boolean,
    hasNext: Boolean,
    nextLabel: String?,
    autoNext: Boolean,
    onAutoNext: (Boolean) -> Unit,
    ambientGlow: Boolean,
    onAmbientGlow: (Boolean) -> Unit,
    onTogglePlay: () -> Unit,
    onSeekBy: (Int) -> Unit,
    seekFeedback: SeekStep?,
    onSeekTo: (Long) -> Unit,
    onScrub: () -> Unit,
    onQuality: (String) -> Unit,
    onDownload: (() -> Unit)?,
    onFullscreen: () -> Unit,
    fill: Boolean,
    onFill: () -> Unit,
    onMute: () -> Unit,
    onVolume: (Float) -> Unit,
    onNext: () -> Unit,
    /** The current rate; both players offer the same speeds. */
    speed: Float = 1f,
    /** Only «Плеер+» draws the glow around letterboxed pictures, so only it offers the switch. */
    glowAvailable: Boolean = false,
    onSpeed: (Float) -> Unit = {},
    onPictureInPicture: (() -> Unit)? = null,
) {
    val playingNow = state.playRequested || state.playing
    // The controls come up out of the picture with a touch of scale, and settle back into it (CineMix 1.0.9).
    AnimatedVisibility(visible, enter = fadeIn(tween(180)) + androidx.compose.animation.scaleIn(tween(220), initialScale = 0.97f),
        exit = fadeOut(tween(260)) + androidx.compose.animation.scaleOut(tween(260), targetScale = 0.98f), modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color(0x26000000))) {
            val compact = maxWidth < 480.dp
            val bottomRow = playerHasBottomRow(fullscreen, maxHeight.value)
            Box(Modifier.fillMaxWidth().height(110.dp).align(Alignment.TopStart)
                .background(Brush.verticalGradient(listOf(Color(0x80000000), Color.Transparent))))
            Box(Modifier.fillMaxWidth().height(150.dp).align(Alignment.BottomStart)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x80000000)))))

            // Top: the episode in large white type with its context; autoplay and plain actions on the right.
            Row(Modifier.fillMaxWidth().align(Alignment.TopStart).padding(start = if (fullscreen) 8.dp else 16.dp, end = 8.dp, top = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (fullscreen) OverlayIcon(AniMixIcons.Back, onFullscreen, description = "Назад")
                Column(Modifier.weight(1f).padding(start = if (fullscreen) 4.dp else 0.dp)) {
                    Txt(title, if (compact) AniMixTheme.type.subheading else AniMixTheme.type.heading, color = Color.White, maxLines = 1)
                    subtitle?.let { Txt(it, AniMixTheme.type.caption, color = Color.White.copy(alpha = 0.65f), maxLines = 1) }
                }
                if (hasNext) AutoplaySwitch(autoNext, onAutoNext)
                if (horizon != null) CompositionLocalProvider(LocalCompactPlayer provides compact) { horizon() }
                // «Без рамок» works in any size of the player and is named, not hidden behind the gear.
                TopAction(if (fill) AniMixIcons.Fit else AniMixIcons.Fill, "Без рамок", onFill, active = fill, showLabel = !compact)
                // A small player has no bottom row: «Скачать» joins the top actions there.
                if (onDownload != null && !bottomRow) OverlayIcon(AniMixIcons.Download, onDownload, description = "Скачать серию")
                if (onPictureInPicture != null) OverlayIcon(AniMixIcons.PictureInPicture, onPictureInPicture, description = "Картинка в картинке")
                SettingsMenu(quality, qualities, onQuality, glow = if (glowAvailable) ambientGlow else null, onGlow = onAmbientGlow,
                    speed = speed, onSpeed = onSpeed)
            }

            // Middle: back 10 s, play or pause, forward 10 s — glass circles, the middle one larger.
            Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                val gap = if (compact) 18.dp else 28.dp
                RoundButton(AniMixIcons.SeekBack, { onSeekBy(-SeekStepSeconds) }, if (compact) 44 else 52,
                    "Назад на $SeekStepSeconds секунд", label = SeekStepSeconds.toString())
                Spacer(Modifier.width(gap))
                val interaction = remember { MutableInteractionSource() }
                Box(
                    Modifier.size(if (compact) 60.dp else 74.dp).pressScale(interaction, pressed = 0.92f)
                        .frameGlass(AniMixTheme.shapes.extraLarge)
                        .clickable(interaction, indication = androidx.compose.foundation.LocalIndication.current, role = androidx.compose.ui.semantics.Role.Button, onClick = onTogglePlay),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.buffering && state.playRequested) CircularProgressIndicator(Modifier.size(30.dp), color = Color.White)
                    else Icon(if (playingNow) AniMixIcons.Pause else AniMixIcons.Play,
                        if (playingNow) "Пауза" else "Смотреть", Modifier.size(if (compact) 26.dp else 32.dp), tint = Color.White)
                }
                Spacer(Modifier.width(gap))
                RoundButton(AniMixIcons.SeekForward, { onSeekBy(SeekStepSeconds) }, if (compact) 44 else 52,
                    "Вперёд на $SeekStepSeconds секунд", label = SeekStepSeconds.toString())
            }

            Column(Modifier.fillMaxWidth().align(Alignment.BottomStart).padding(horizontal = 12.dp).padding(bottom = if (bottomRow) 10.dp else 2.dp)) {
                var scrub by remember { mutableStateOf<Long?>(null) }
                // Above the line: the time (and chapter) in a capsule on the left, fullscreen on the right.
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    val position = scrub ?: state.positionMs
                    Row(Modifier.frameGlass(AniMixTheme.shapes.pill).padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Txt(timeLabel(position), AniMixTheme.type.label, color = Color.White, maxLines = 1)
                        Txt(" / ${timeLabel(state.durationMs)}", AniMixTheme.type.label, color = Color.White.copy(alpha = 0.7f), maxLines = 1)
                    }
                    if (!compact || bottomRow) chapterAt(position, plan)?.let {
                        Spacer(Modifier.width(6.dp))
                        Txt(it, AniMixTheme.type.label, color = Color.White, maxLines = 1,
                            modifier = Modifier.frameGlass(AniMixTheme.shapes.pill, outlined = false).padding(horizontal = 10.dp, vertical = 6.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    if (!bottomRow && hasNext) OverlayIcon(AniMixIcons.Next, onNext, description = "Следующая серия")
                    OverlayIcon(if (fullscreen) AniMixIcons.Collapse else AniMixIcons.Expand, onFullscreen,
                        description = if (fullscreen) "Выйти из полноэкранного режима" else "Во весь экран")
                }
                SeekBar(state.positionMs, state.durationMs, plan, seekFeedback, plus = glowAvailable, playbackSpeed = speed,
                    playing = state.playing && !state.buffering && !state.seeking,
                    onScrub = { scrub = it; onScrub() }, onSeek = { scrub = null; onSeekTo(it) }, onCancel = { scrub = null })
                // Below the line, with room: a capsule of actions and the next episode, like YouTube's large player.
                if (bottomRow) Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.frameGlass(AniMixTheme.shapes.pill).padding(start = 2.dp, end = if (isDesktop) 14.dp else 2.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        OverlayIcon(if (state.volume > 0) AniMixIcons.Volume else AniMixIcons.Muted, onMute,
                            description = if (state.volume > 0) "Выключить звук" else "Включить звук")
                        if (isDesktop) VolumeBar(state.volume, onVolume)
                    }
                    if (onDownload != null) {
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.frameGlass(CircleShape)) { OverlayIcon(AniMixIcons.Download, onDownload, description = "Скачать серию") }
                    }
                    Spacer(Modifier.weight(1f))
                    if (hasNext) {
                        val interaction = remember { MutableInteractionSource() }
                        Row(Modifier.pressScale(interaction).frameGlass(AniMixTheme.shapes.pill)
                            .clickable(interaction, indication = androidx.compose.foundation.LocalIndication.current, role = androidx.compose.ui.semantics.Role.Button, onClick = onNext)
                            .heightIn(min = 44.dp).padding(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Txt(nextLabel ?: "Следующая серия", AniMixTheme.type.label, color = Color.White, maxLines = 1)
                            Spacer(Modifier.width(8.dp))
                            Icon(AniMixIcons.Next, null, Modifier.size(18.dp), tint = Color.White)
                        }
                    }
                }
            }
        }
    }
}

/**
 * YouTube's autoplay switch: a small glass track with a white knob that shows play when the next
 * episode starts by itself and pause when it doesn't. The 44 dp target is larger than the track.
 */
@Composable
private fun AutoplaySwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    val colors = AniMixTheme.colors
    val knob by app.animix.ui.theme.animateMotionFloatAsState(if (on) 1f else 0f, tween(AniMixMotion.Fast))
    Box(Modifier.size(width = 52.dp, height = 44.dp)
        .clickable(role = androidx.compose.ui.semantics.Role.Switch, onClickLabel = "Автопереход") { onChange(!on) }
        .semantics { contentDescription = if (on) "Автопереход включён" else "Автопереход выключен" },
        contentAlignment = Alignment.Center) {
        Box(Modifier.size(width = 36.dp, height = 16.dp).clip(AniMixTheme.shapes.pill)
            .background(if (on) colors.accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.3f)))
        Box(Modifier.offset(x = (-10 + 20 * knob).dp).size(22.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
            Icon(if (on) AniMixIcons.Play else AniMixIcons.Pause, null, Modifier.size(11.dp), tint = Color(0xFF161618))
        }
    }
}

/** A round glass button over the picture, as YouTube's middle controls. */
@Composable
private fun RoundButton(icon: ImageVector, onClick: () -> Unit, size: Int, description: String, label: String? = null) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.size(size.dp).pressScale(interaction, pressed = 0.9f).frameGlass(CircleShape)
            .clickable(interaction, indication = androidx.compose.foundation.LocalIndication.current, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        // The seek arrows carry their step, "10", in the middle, as YouTube's do.
        Icon(icon, description, Modifier.size((size * if (label != null) 0.6f else 0.46f).dp), tint = Color.White)
        if (label != null) Txt(label, AniMixTheme.type.micro, color = Color.White, modifier = Modifier.padding(top = 1.dp))
    }
}

/**
 * The progress line split into chapters at the opening and ending, so a skip is visible before it
 * happens. It thickens under the pointer or finger, and the time under it floats above the line.
 */
@Composable
private fun SeekBar(positionMs: Long, durationMs: Long, plan: SkipPlan, seekFeedback: SeekStep?, plus: Boolean, playbackSpeed: Float,
    playing: Boolean, onScrub: (Long) -> Unit, onSeek: (Long) -> Unit, onCancel: () -> Unit) {
    val accent = Color(0xFFE5DFFF)
    val glass = LocalPlayerGlass.current != null
    val haptics = rememberHaptics()
    var drag by remember { mutableStateOf<Float?>(null) }
    var hover by remember { mutableStateOf<Float?>(null) }
    val enabled = durationMs > 0
    val smooth = plus && LocalUiPerformance.current.animations
    val displayed = remember { mutableLongStateOf(positionMs) }
    LaunchedEffect(positionMs, durationMs, playing, smooth, playbackSpeed) {
        displayed.longValue = positionMs
        if (playing && smooth) {
            val started = withFrameNanos { it }
            while (isActive) withFrameNanos { now ->
                val elapsed = ((now - started) / 1_000_000).coerceAtMost(500)
                displayed.longValue = (positionMs + (elapsed * playbackSpeed).toLong()).coerceAtMost(durationMs)
            }
        }
    }
    val active = drag != null || hover != null
    val thickness by app.animix.ui.theme.animateMotionFloatAsState(if (active) 4f else 2.5f, tween(120))
    val seekNow by rememberUpdatedState(onSeek)
    val scrubNow by rememberUpdatedState(onScrub)
    val cancelNow by rememberUpdatedState(onCancel)
    val bounds = remember(plan, durationMs) {
        if (!enabled) listOf(0f, 1f) else buildList {
            add(0f)
            for (range in listOfNotNull(plan.opening, plan.ending)) {
                add((range.startMs.toFloat() / durationMs).coerceIn(0f, 1f))
                add((range.endMs.toFloat() / durationMs).coerceIn(0f, 1f))
            }
            add(1f)
        }.distinct().sorted()
    }
    val inset = 9.dp
    BoxWithConstraints(Modifier.fillMaxWidth().height(32.dp)) {
        val widthPx = constraints.maxWidth.toFloat()
        Canvas(
            Modifier.fillMaxSize().semantics {
                contentDescription = "Шкала воспроизведения"
                if (enabled) {
                    val target = (drag?.let { (it * durationMs).toLong() } ?: positionMs).coerceIn(0, durationMs)
                    stateDescription = "${timeLabel(target)} из ${timeLabel(durationMs)}"
                    progressBarRangeInfo = ProgressBarRangeInfo(target.toFloat(), 0f..durationMs.toFloat())
                    setProgress { requested ->
                        seekNow(requested.toLong().coerceIn(0, durationMs))
                        true
                    }
                }
            }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    val margin = inset.toPx()
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: continue
                            if (change.type != androidx.compose.ui.input.pointer.PointerType.Mouse) continue
                            hover = when (event.type) {
                                PointerEventType.Exit -> null
                                PointerEventType.Move, PointerEventType.Enter ->
                                    ((change.position.x - margin) / (size.width - margin * 2).coerceAtLeast(1f)).coerceIn(0f, 1f)
                                else -> hover
                            }
                        }
                    }
                }
                .pointerInput(enabled, durationMs) {
                    if (!enabled) return@pointerInput
                    val margin = inset.toPx()
                    detectTapGestures { offset ->
                        val target = ((offset.x - margin) / (size.width - margin * 2).coerceAtLeast(1f)).coerceIn(0f, 1f)
                        seekNow((target * durationMs).toLong())
                    }
                }
                .pointerInput(enabled, durationMs) {
                    if (!enabled) return@pointerInput
                    val margin = inset.toPx()
                    fun fraction(x: Float) = ((x - margin) / (size.width - margin * 2).coerceAtLeast(1f)).coerceIn(0f, 1f)
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            val target = fraction(offset.x)
                            drag = target
                            haptics.tick()
                            scrubNow((target * durationMs).toLong())
                        },
                        onHorizontalDrag = { change, _ ->
                            val target = fraction(change.position.x)
                            drag = target
                            change.consume()
                            scrubNow((target * durationMs).toLong())
                        },
                        onDragEnd = { drag?.let { seekNow((it * durationMs).toLong()) }; drag = null },
                        onDragCancel = { drag = null; cancelNow() },
                    )
                },
        ) {
            val fraction = drag ?: if (enabled) (displayed.longValue.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
            val track = thickness.dp.toPx()
            val margin = inset.toPx()
            val length = (size.width - 2 * margin).coerceAtLeast(0f)
            val gap = 2.dp.toPx()
            val y = size.height / 2
            val radius = CornerRadius(track / 2)
            val backing = track + 1.dp.toPx()
            drawRoundRect(Color(0xB3121523), Offset(margin, y - backing / 2),
                Size(length, backing), CornerRadius(backing / 2))
            for (i in 0 until bounds.size - 1) {
                val start = margin + bounds[i] * length + if (i > 0) gap / 2 else 0f
                val end = margin + bounds[i + 1] * length - if (i < bounds.size - 2) gap / 2 else 0f
                if (end <= start) continue
                val middle = ((bounds[i] + bounds[i + 1]) / 2 * durationMs).toLong()
                val chapterColor = when {
                    skipTarget(middle, plan.opening) != null -> Color(0xFFDAB0FF)
                    skipTarget(middle, plan.ending) != null -> Color(0xFF8EE6DB)
                    else -> null
                }
                drawRoundRect(chapterColor ?: Color(0xFF676A7D),
                    Offset(start, y - track / 2), Size(end - start, track), radius)
                hover?.let { h ->
                    val to = minOf(end, margin + h * length)
                    if (to > start) drawRoundRect(Color.White.copy(alpha = 0.22f), Offset(start, y - track / 2), Size(to - start, track), radius)
                }
                val played = minOf(end, margin + fraction * length)
                if (played > start) drawRoundRect(chapterColor?.let {
                    if (skipTarget(middle, plan.opening) != null) Color(0xFFF0D6FF) else Color(0xFFBAFFF3)
                } ?: accent, Offset(start, y - track / 2), Size(played - start, track), radius)
            }
            if (enabled) drawGlassThumb(accent, if (drag != null) 8.dp.toPx() else 6.dp.toPx(), Offset(margin + length * fraction, y), glass)
        }
        val pill = seekFeedback?.takeIf { enabled && drag == null }
        var lastPill by remember { mutableStateOf<SeekStep?>(null) }
        if (pill != null) lastPill = pill
        val margin = with(androidx.compose.ui.platform.LocalDensity.current) { inset.toPx() }
        var pillWidth by remember { mutableIntStateOf(0) }
        AnimatedVisibility(
            visible = pill != null,
            enter = fadeIn(tween(AniMixMotion.Fast)) + androidx.compose.animation.scaleIn(tween(AniMixMotion.Fast), initialScale = .55f),
            exit = fadeOut(tween(AniMixMotion.Fast)) + androidx.compose.animation.scaleOut(tween(AniMixMotion.Fast), targetScale = .55f),
            modifier = Modifier.align(Alignment.CenterStart).offset {
                val fraction = if (enabled) (displayed.longValue.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
                val x = margin + fraction * (widthPx - 2 * margin) - pillWidth / 2f
                IntOffset(x.coerceIn(0f, (widthPx - pillWidth).coerceAtLeast(0f)).roundToInt(), 0)
            },
        ) {
            lastPill?.let { step ->
                val label = seekStepLabel(step.deltaMs)
                Box(
                    Modifier.onSizeChanged { pillWidth = it.width }.heightIn(min = 24.dp)
                        .background(accent, AniMixTheme.shapes.pill)
                        .semantics { contentDescription = "Перемотка $label секунд" }
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) { Txt(label, AniMixTheme.type.label, color = Color(0xFF1F1932), maxLines = 1) }
            }
        }
        val preview = drag ?: hover.takeUnless { pill != null }
        if (enabled && preview != null) {
            val ms = (preview * durationMs).toLong()
            var bubbleWidth by remember { mutableIntStateOf(0) }
            val x = (margin + preview * (widthPx - 2 * margin) - bubbleWidth / 2f).coerceIn(0f, (widthPx - bubbleWidth).coerceAtLeast(0f))
            Column(
                Modifier.offset { IntOffset(x.toInt(), (if (chapterAt(ms, plan) != null) -46 else -30).dp.roundToPx()) }
                    .onSizeChanged { bubbleWidth = it.width }
                    .frameGlass(AniMixTheme.shapes.medium)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                chapterAt(ms, plan)?.let { Txt(it, AniMixTheme.type.micro, color = Color.White.copy(alpha = 0.75f), maxLines = 1) }
                Txt("${timeLabel(ms)} / ${timeLabel(durationMs)}", AniMixTheme.type.label, color = Color.White, maxLines = 1)
            }
        }
    }
}

/**
 * Volume as a thin line with a knob, inset by the knob's radius on both ends so it sits evenly
 * inside its capsule: at 0 and 100% the knob touches the line's ends, never the capsule's edge.
 */
@Composable
private fun VolumeBar(volume: Float, onVolume: (Float) -> Unit) {
    val knob = 6.dp
    val glass = LocalPlayerGlass.current != null
    fun level(x: Float, width: Float, inset: Float) = ((x - inset) / (width - 2 * inset)).coerceIn(0f, 1f)
    Canvas(
        Modifier.width(88.dp).height(32.dp)
            .pointerInput(Unit) { detectTapGestures { onVolume(level(it.x, size.width.toFloat(), knob.toPx())) } }
            .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> onVolume(level(change.position.x, size.width.toFloat(), knob.toPx())) } },
    ) {
        val inset = knob.toPx()
        val track = 3.dp.toPx()
        val y = size.height / 2
        val length = size.width - 2 * inset
        drawRoundRect(Color.White.copy(alpha = 0.3f), Offset(inset, y - track / 2), Size(length, track), CornerRadius(track / 2))
        drawRoundRect(Color.White, Offset(inset, y - track / 2), Size(length * volume.coerceIn(0f, 1f), track), CornerRadius(track / 2))
        drawGlassThumb(Color(0xFFE2EAFC), inset, Offset(inset + length * volume.coerceIn(0f, 1f), y), glass)
    }
}

private fun DrawScope.drawGlassThumb(color: Color, radius: Float, center: Offset, glass: Boolean) {
    if (!glass) {
        drawCircle(color, radius, center)
        return
    }
    drawCircle(Color.Black.copy(alpha = 0.30f), radius, center + Offset(0f, 1.dp.toPx()))
    drawCircle(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.94f), color.copy(alpha = 0.79f)),
        startY = center.y - radius, endY = center.y + radius), radius, center)
}
/** A plain white icon button over the picture: 44 dp to tap, no backing. */
@Composable
private fun OverlayIcon(icon: ImageVector, onClick: () -> Unit, size: Int = 44, description: String? = null) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.size(size.dp).pressScale(interaction, pressed = 0.9f).clip(CircleShape)
            .clickable(interaction, indication = androidx.compose.foundation.LocalIndication.current, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, Modifier.size((size * 0.5f).dp), tint = Color.White)
    }
}

/** Horizon Link in the player's top bar: the same plain, labelled white action as «Без рамок». */
@Composable
internal fun PlayerChip(text: String, icon: ImageVector, onClick: () -> Unit) {
    TopAction(icon, text, onClick, showLabel = !LocalCompactPlayer.current)
}

/** Whether the player is too narrow for labels next to its top icons. */
private val LocalCompactPlayer = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * A plain white action in the top bar, as YouTube's top icons: no backing, a 44 dp target, and the
 * name next to the icon where there is room; [active] tints it in the accent.
 */
@Composable
internal fun TopAction(icon: ImageVector, label: String, onClick: () -> Unit, active: Boolean = false, showLabel: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    val tint = if (active) AniMixTheme.colors.accent else Color.White
    Row(
        Modifier.heightIn(min = 44.dp).widthIn(min = 44.dp).pressScale(interaction, pressed = 0.94f).clip(AniMixTheme.shapes.pill)
            .clickable(interaction, indication = androidx.compose.foundation.LocalIndication.current, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .padding(horizontal = if (showLabel) 10.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, if (showLabel) null else label, Modifier.size(22.dp), tint = tint)
        if (showLabel) {
            Spacer(Modifier.width(6.dp))
            Txt(label, AniMixTheme.type.label, color = tint, maxLines = 1)
        }
    }
}

@Composable
private fun GlassChip(text: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(AniMixTheme.shapes.pill).background(Color.White.copy(alpha = 0.16f)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
    ) { Txt(text, AniMixTheme.type.label, color = Color.White, maxLines = 1) }
}

/**
 * The gear and quality badge share one tap target, with room for both to remain legible.
 * and, in «Плеер+», the glow around letterboxed pictures. It is never an empty list: a source with one
 * quality still names it and says there is nothing else to pick. «Без рамок» has its own action in the top bar.
 */
@Composable
private fun SettingsMenu(quality: String, qualities: List<String>, onQuality: (String) -> Unit, glow: Boolean?, onGlow: (Boolean) -> Unit,
    speed: Float = 1f, onSpeed: (Float) -> Unit = {}) {
    var open by remember { mutableStateOf(false) }
    val selectedInk = Color(0xFFE5DFFF)
    val buttonShape = AniMixTheme.shapes.pill
    val interaction = remember { MutableInteractionSource() }
    Box {
        Row(Modifier.widthIn(min = 44.dp).heightIn(min = 44.dp)
            .pressScale(interaction, pressed = 0.94f).frameGlass(buttonShape)
            .clickable(interaction, indication = androidx.compose.foundation.LocalIndication.current,
                role = androidx.compose.ui.semantics.Role.Button) { open = !open }
            .semantics {
                contentDescription = "Настройки плеера · качество $quality" +
                    (speed.takeIf { it != 1f }?.let { " · скорость ${speedLabel(it)}" } ?: "")
            }.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AniMixIcons.Settings, null, Modifier.size(20.dp), tint = Color.White)
            if ((lines(quality) ?: 0) >= 720) Txt("HD", AniMixTheme.type.micro, color = Color(0xFF1F1932), maxLines = 1,
                modifier = Modifier.background(selectedInk, AniMixTheme.shapes.pill).padding(horizontal = 5.dp, vertical = 2.dp))
        }
        if (open) Popup(alignment = Alignment.TopEnd, offset = androidx.compose.ui.unit.IntOffset(0, with(androidx.compose.ui.platform.LocalDensity.current) { 48.dp.roundToPx() }),
            onDismissRequest = { open = false }, properties = PopupProperties(focusable = true)) {
            Column(Modifier.width(248.dp).heightIn(max = 420.dp).clip(AniMixTheme.shapes.medium).background(Color(0xF0141418))
                .verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                // Speed first, as the most frequent change during an episode.
                MenuCaption("Скорость")
                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    PlayerSpeeds.forEach { value ->
                        val selected = value == speed
                        Box(Modifier.weight(1f).heightIn(min = 40.dp).clip(AniMixTheme.shapes.pill)
                            .background(if (selected) selectedInk else Color.Transparent)
                            .clickable(role = androidx.compose.ui.semantics.Role.RadioButton) { onSpeed(value) },
                            contentAlignment = Alignment.Center) {
                            Txt(speedLabel(value), AniMixTheme.type.label, color = if (selected) Color(0xFF1F1932) else Color.White, maxLines = 1)
                        }
                    }
                }
                MenuDivider()
                MenuCaption("Качество")
                if (qualities.size > 1) qualities.forEach { label ->
                    val selected = label == quality
                    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { open = false; onQuality(label) }.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Txt(label, AniMixTheme.type.bodyStrong, color = if (selected) selectedInk else Color.White, modifier = Modifier.weight(1f))
                        if (selected) Icon(AniMixIcons.Check, null, Modifier.size(16.dp), tint = selectedInk)
                    }
                } else {
                    // A downloaded file or a single-quality source: the one quality, and why there is no choice.
                    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Txt(quality, AniMixTheme.type.bodyStrong, color = selectedInk, modifier = Modifier.weight(1f))
                        Icon(AniMixIcons.Check, null, Modifier.size(16.dp), tint = selectedInk)
                    }
                    Txt("Источник отдаёт только это качество", AniMixTheme.type.micro, color = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp))
                }
                // The glow around letterboxed pictures, for those who prefer plain black bars.
                // The simplified player has no glow, so nothing to switch there.
                if (glow != null) {
                    MenuDivider()
                    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { onGlow(!glow) }.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Txt("Свечение рамок", AniMixTheme.type.bodyStrong, color = Color.White, modifier = Modifier.weight(1f))
                        Txt(if (glow) "Вкл." else "Выкл.", AniMixTheme.type.label, color = if (glow) selectedInk else Color.White.copy(alpha = 0.6f))
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuCaption(text: String) =
    Txt(text, AniMixTheme.type.micro, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))

@Composable
private fun MenuDivider() = Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(1.dp).background(Color.White.copy(alpha = 0.12f)))

/** The playback rates offered in both players. */
private val PlayerSpeeds = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)

/** «1×», «1,25×»: a Russian decimal comma, no trailing zeros. */
internal fun speedLabel(speed: Float): String {
    val hundredths = kotlin.math.round(speed * 100).toInt()
    val whole = hundredths / 100
    val rest = (hundredths % 100).toString().padStart(2, '0').trimEnd('0')
    return if (rest.isEmpty()) "$whole×" else "$whole,$rest×"
}

/** Brightness or volume while swiping, at the top of the picture: an icon, a line and the percent. */
@Composable
private fun GestureLevel(brightness: Boolean, value: Float, modifier: Modifier) {
    Row(modifier.clip(AniMixTheme.shapes.pill).background(Color(0xE6141418)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(if (brightness) AniMixIcons.Sun else if (value > 0f) AniMixIcons.Volume else AniMixIcons.Muted,
            if (brightness) "Яркость" else "Громкость", Modifier.size(18.dp), tint = Color.White)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.width(120.dp).height(4.dp).clip(AniMixTheme.shapes.pill).background(Color.White.copy(alpha = 0.3f))) {
            Box(Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).fillMaxHeight().clip(AniMixTheme.shapes.pill).background(Color.White))
        }
        Spacer(Modifier.width(10.dp))
        Txt("${(value * 100).toInt()}%", AniMixTheme.type.label, color = Color.White, maxLines = 1, modifier = Modifier.widthIn(min = 36.dp))
    }
}

@Composable
private fun AccentPill(text: String, icon: ImageVector?, remaining: (() -> Float)? = null, onClick: () -> Unit) {
    val colors = AniMixTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val gradient = colors.accentGradient
    @Composable fun label(color: Color, modifier: Modifier) = Row(modifier.padding(horizontal = 18.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(text, AniMixTheme.type.label, color = color, maxLines = 1)
        if (icon != null) {
            Spacer(Modifier.width(8.dp))
            Icon(icon, null, Modifier.size(16.dp), tint = color)
        }
    }
    Box(Modifier.pressScale(interaction).clip(AniMixTheme.shapes.pill)
        .then(if (remaining == null) Modifier.background(gradient) else Modifier.background(Color(0xCC000000)))
        .clickable(interaction, indication = androidx.compose.foundation.LocalIndication.current, onClick = onClick)) {
        if (remaining == null) label(colors.onAccent, Modifier)
        else {
            // A timed offer: the accent drains from right to left over the player's dark pill. The words are
            // white on the dark part and dark on the accent, cut at the same edge, so they read whole.
            label(Color.White, Modifier)
            label(colors.onAccent, Modifier.matchParentSize().drawWithContent {
                val width = size.width * remaining().coerceIn(0f, 1f)
                if (width > 0f) clipRect(right = width) {
                    drawRect(gradient)
                    this@drawWithContent.drawContent()
                }
            })
        }
    }
}

@Composable
private fun OverlayCard(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.padding(16.dp).widthIn(max = 360.dp).clip(AniMixTheme.shapes.large).background(Color(0xE6141418)).padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

@Composable
private fun EndCard(
    nextLabel: String?,
    hasNext: Boolean,
    ask: Boolean,
    auto: Boolean,
    onNext: () -> Unit,
    onChoice: (Boolean) -> Unit,
    onReplay: () -> Unit,
    modifier: Modifier,
) {
    OverlayCard(modifier) {
        when {
            hasNext && ask -> {
                Txt("Включать следующую серию сама?", AniMixTheme.type.bodyStrong, color = Color.White, align = androidx.compose.ui.text.style.TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                Txt("Изменить можно в настройках", AniMixTheme.type.micro, color = Color.White.copy(alpha = 0.7f))
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CardButton("Да, включать", primary = true, modifier = Modifier.weight(1f)) { onChoice(true) }
                    CardButton("Нет", primary = false, modifier = Modifier.weight(1f)) { onChoice(false) }
                }
            }
            hasNext && auto -> {
                CircularProgressIndicator(Modifier.size(22.dp), color = AniMixTheme.colors.accent, strokeWidth = 2.dp)
                Spacer(Modifier.height(10.dp))
                Txt("Открываем ${nextLabel?.lowercase() ?: "следующую серию"}", AniMixTheme.type.caption, color = Color.White)
            }
            hasNext -> {
                Txt("Серия закончилась", AniMixTheme.type.bodyStrong, color = Color.White)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CardButton(nextLabel ?: "Следующая", primary = true, modifier = Modifier.weight(1f), onClick = onNext)
                    CardButton("Сначала", primary = false, modifier = Modifier.weight(1f), onClick = onReplay)
                }
            }
            else -> {
                Txt("Это последняя серия", AniMixTheme.type.bodyStrong, color = Color.White)
                Spacer(Modifier.height(14.dp))
                CardButton("Посмотреть снова", primary = true, modifier = Modifier.fillMaxWidth(), onClick = onReplay)
            }
        }
    }
}

/** Equal-sized card actions: the primary one in the accent gradient, the other as quiet glass. */
@Composable
private fun CardButton(text: String, primary: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = AniMixTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier.height(42.dp).pressScale(interaction).clip(AniMixTheme.shapes.pill)
            .then(if (primary) Modifier.background(colors.accentGradient) else Modifier.background(Color.White.copy(alpha = 0.14f)))
            .clickable(interaction, indication = androidx.compose.foundation.LocalIndication.current, onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Txt(text, AniMixTheme.type.label, color = if (primary) colors.onAccent else Color.White, maxLines = 1) }
}

@Composable
private fun ErrorCard(
    message: String,
    refresh: Boolean,
    otherQualities: List<String>,
    onRetry: () -> Unit,
    onQuality: (String) -> Unit,
    modifier: Modifier,
) {
    OverlayCard(modifier) {
        Txt(message, AniMixTheme.type.caption, color = Color.White, align = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(14.dp))
        AccentPill(if (refresh) "Обновить ссылку" else "Повторить", AniMixIcons.Refresh, onClick = onRetry)
        if (otherQualities.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                otherQualities.take(3).forEach { label -> GlassChip(label) { onQuality(label) } }
            }
        }
    }
}

/** Zoom that fills the screen, capped so no more than a sliver of the picture is cut off. */
internal fun fillZoom(containerAspect: Float, videoAspect: Float): Float {
    if (containerAspect <= 0f || videoAspect <= 0f) return 1f
    return maxOf(containerAspect / videoAspect, videoAspect / containerAspect).coerceIn(1f, MaxFillZoom)
}

private const val MaxFillZoom = 1.3f

/** The native surface, fitted, or zoomed to fill in borderless mode. */
@Composable
private fun VideoArea(player: NativePlayer, state: PlayerSnapshot, zoomed: Boolean, glow: Boolean, onPicture: ((androidx.compose.ui.geometry.Rect) -> Unit)?) {
    var area by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds().then(
        if (onPicture == null) Modifier else Modifier.onGloballyPositioned { area = it.boundsInRoot() }
    ), contentAlignment = Alignment.Center) {
        val videoAspect = if (state.videoWidth > 0 && state.videoHeight > 0) state.videoWidth.toFloat() / state.videoHeight else 0f
        val containerAspect = if (maxHeight.value > 0) maxWidth.value / maxHeight.value else 0f
        val zoom = if (zoomed) fillZoom(containerAspect, videoAspect) else 1f
        // Where the picture is drawn on screen (fitted, or zoomed past the edges), for the glass capsules.
        if (onPicture != null) LaunchedEffect(area, videoAspect, zoom) {
            if (area.width <= 0f || videoAspect <= 0f) return@LaunchedEffect
            val fitWidth = if (area.width / area.height > videoAspect) area.height * videoAspect else area.width
            val width = fitWidth * zoom
            val height = width / videoAspect
            onPicture(androidx.compose.ui.geometry.Rect(area.center.x - width / 2, area.center.y - height / 2, area.center.x + width / 2, area.center.y + height / 2))
        }
        if (zoom > 1.001f) {
            val (width, height) = if (containerAspect > videoAspect) maxHeight * videoAspect to maxHeight else maxWidth to maxWidth / videoAspect
            NativeVideoSurface(player, Modifier.requiredSize(width * zoom, height * zoom))
        } else {
            // Ambient glow only where there are bars to fill, and never in battery saving.
            val bars = videoAspect > 0f && containerAspect > 0f && abs(containerAspect - videoAspect) / videoAspect > 0.02f
            NativeVideoSurface(player, Modifier.fillMaxSize(), ambient = glow && bars && !LocalUiPerformance.current.batterySaver)
        }
    }
}

private fun lines(label: String): Int? = Regex("[0-9]+").find(label)?.value?.toIntOrNull()

/** The remembered quality when allowed, else the best one under the cap (lists are sorted best first). */
internal fun startQuality(qualities: List<String>, preferred: String?, cap: Int?): String {
    fun allowed(label: String) = cap == null || (lines(label)?.let { it <= cap } ?: false)
    preferred?.takeIf { it in qualities && allowed(it) }?.let { return it }
    if (cap == null) return qualities.first()
    return qualities.filter { lines(it) != null && lines(it)!! <= cap }.maxByOrNull { lines(it)!! }
        ?: qualities.filter { lines(it) != null }.minByOrNull { lines(it)!! }
        ?: qualities.first()
}
