package app.animix.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import app.animix.ui.icons.AniMixIcons
import app.animix.ui.theme.AniMixTheme
import app.animix.ui.theme.LocalUiPerformance
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** The AniMix bottom sheet: one look for filters, lists, rating and downloads. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AniMixSheet(
    onDismiss: () -> Unit,
    title: String? = null,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = AniMixTheme.colors
    if (!LocalUiPerformance.current.animations) {
        Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(colors.scrim).clickable(onClick = onDismiss)
                .statusBarsPadding().imePadding(), contentAlignment = Alignment.BottomCenter) {
                SheetSurface(title, subtitle, onDismiss,
                    Modifier.clickable(remember { MutableInteractionSource() }, indication = null) {}, content)
            }
        }
        return
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetMaxWidth = 640.dp,
        containerColor = Color.Transparent,
        scrimColor = colors.scrim,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        SheetSurface(title, subtitle, onDismiss, Modifier.statusBarsPadding(), content)
    }
}

@Composable
private fun SheetSurface(
    title: String?,
    subtitle: String?,
    onDismiss: () -> Unit,
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = AniMixTheme.colors
    val shape = AniMixTheme.shapes.extraLarge
    val shadow = Shadow(24.dp, Color.Black.copy(alpha = if (colors.isDark) 0.32f else 0.14f),
        offset = DpOffset(0.dp, 5.dp))
    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().then(modifier).navigationBarsPadding()
        .padding(start = 10.dp, end = 10.dp, bottom = 8.dp)
        .dropShadow(shape, shadow).clip(shape).background(colors.surface).liquidSheen(0.35f)
        .padding(start = 18.dp, end = 18.dp, bottom = 20.dp)) {
        Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp, bottom = 8.dp)
            .size(width = 32.dp, height = 4.dp).background(colors.textSecondary.copy(alpha = 0.44f), AniMixTheme.shapes.pill))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                if (title != null) Txt(title, AniMixTheme.type.title)
                if (subtitle != null) Txt(subtitle, AniMixTheme.type.caption, modifier = Modifier.padding(top = 3.dp))
            }
            IconCircle(AniMixIcons.Close, onDismiss, size = 40.dp, contentDescription = "Закрыть панель")
        }
        Spacer(Modifier.height(16.dp))
        content()
    }
}

/** A full-width option row for sheets: icon, title and an optional check. */
@Composable
fun SheetOption(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    subtitle: String? = null,
) {
    val colors = AniMixTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(AniMixTheme.shapes.medium)
            .background(if (selected) colors.accentSoft else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(18.dp), tint = if (selected) colors.accentText else colors.textSecondary)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Txt(title, AniMixTheme.type.bodyStrong, color = if (selected) colors.accentText else colors.textPrimary, maxLines = 2)
            if (subtitle != null) Txt(subtitle, AniMixTheme.type.micro, maxLines = 2)
        }
        if (selected) Icon(AniMixIcons.Check, "Выбрано", Modifier.size(18.dp), tint = colors.accentText)
    }
}

