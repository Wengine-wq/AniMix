package app.animix.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.geometry.Offset

/** A PC has no tilt: the light follows the cursor instead (see ProvideGlassLight). */
@Composable
internal actual fun rememberDeviceTilt(enabled: Boolean): State<Offset>? = null
