package app.animix.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

private val BrandRose = Color(0xFFEAB3EA)
private val BrandLavender = Color(0xFFC7BCFF)
private val ArcticBlue = Color(0xFFAFC7FF)

/**
 * The New Horizons palettes, from the brand sheet:
 * graphite #08080F, light graphite #1A1A1F, pastel pink #FFB4C8, light #FBF8FA,
 * accent gradient #FF9EC6 -> #FF889D.
 * Horizon Dusk: graphite + pastel pink. Horizon Dawn: porcelain (#FBF8FA) + muted rose.
 */
@Immutable
data class AniMixColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val surfaceGlass: Color,
    val outline: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentStrong: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val gradientStart: Color,
    val gradientEnd: Color,
    val scrim: Color,
    val star: Color,
    val danger: Color,
    /** Accent used for text on tinted (accentSoft) backgrounds. */
    val accentText: Color,
    /** Top edge of a neutral rim. */
    val rimHighlight: Color,
    /** How strong accent glows are; light backgrounds need less. */
    val glowScale: Float,
    /** Quiet translucent fill for chips and small controls. */
    val chip: Color,
    /** The presence dot of someone online. */
    val online: Color,
) {
    val accentGradient: Brush get() = Brush.horizontalGradient(listOf(gradientStart, gradientEnd))
    val actionSurface: Color get() = if (isDark) surfaceRaised else lerp(surfaceRaised, accent, 0.23f)
    val onSolidAccent: Color get() = if (isDark) onAccent else Color.White
    val actionGradient: Brush get() = if (isDark) accentGradient
        else Brush.horizontalGradient(listOf(lerp(accentStrong, accent, 0.65f), accentStrong))
}

/** Horizon Dusk — the dark theme: graphite and pastel pink. */
val HorizonDusk = AniMixColors(
    isDark = true,
    background = Color(0xFF08080F),
    surface = Color(0xFF1A1A1F),
    surfaceRaised = Color(0xFF222229),
    surfaceGlass = Color(0xB31A1A1F),
    outline = Color(0xFF29292E),
    textPrimary = Color(0xFFFBF8FA),
    textSecondary = Color(0xFFA7A1A6),
    textMuted = Color(0xFF6E696E),
    accent = Color(0xFFFFB4C8),
    accentStrong = Color(0xFFFF9EBB),
    accentSoft = Color(0x26FFB4C8),
    onAccent = Color(0xFF2A1219),
    gradientStart = Color(0xFFFF9EC6),
    gradientEnd = Color(0xFFFF889D),
    scrim = Color(0xCC08080F),
    star = Color(0xFFFFC978),
    danger = Color(0xFFFF7A85),
    accentText = Color(0xFFFFD3DF),
    rimHighlight = Color(0x14FFFFFF),
    glowScale = 1f,
    chip = Color(0x14FFFFFF),
    online = Color(0xFF5BD68A),
)

/**
 * Horizon Midnight — deep night blue with the ice-blue accent of its launcher icon.
 */
val HorizonCoal = AniMixColors(
    isDark = true,
    background = Color(0xFF0B1530),
    surface = Color(0xFF142448),
    surfaceRaised = Color(0xFF1D315C),
    surfaceGlass = Color(0xB31D315C),
    outline = Color(0xFF344C7C),
    textPrimary = Color(0xFFF3F8FF),
    textSecondary = Color(0xFFB7CAE8),
    textMuted = Color(0xFF8CA4CB),
    accent = Color(0xFFA6D8FF),
    accentStrong = Color(0xFF83B1FF),
    accentSoft = Color(0x30A6D8FF),
    onAccent = Color(0xFF12264C),
    gradientStart = Color(0xFFB6DFFF),
    gradientEnd = lerp(Color(0xFF7FA9FA), ArcticBlue, 0.24f),
    scrim = Color(0xCC0B1530),
    star = Color(0xFFFFC978),
    danger = Color(0xFFFF7A85),
    accentText = Color(0xFFD5EBFF),
    rimHighlight = Color(0x20FFFFFF),
    glowScale = 1f,
    chip = Color(0x14FFFFFF),
    online = Color(0xFF5BD68A),
)

/** Horizon Noon — warm porcelain, powder peach and lilac from its launcher icon. */
val HorizonIce = AniMixColors(
    isDark = false,
    background = Color(0xFFFCF8F9),
    surface = Color(0xFFFFFCFB),
    surfaceRaised = Color(0xFFF4ECF3),
    surfaceGlass = Color(0xB8FFFCFB),
    outline = Color(0xFFE5D9E7),
    textPrimary = Color(0xFF302735),
    textSecondary = Color(0xFF63556B),
    textMuted = Color(0xFF766480),
    accent = Color(0xFF895A82),
    accentStrong = Color(0xFF71476C),
    accentSoft = Color(0x24895A82),
    onAccent = Color(0xFF38263E),
    gradientStart = Color(0xFFF9DBCF),
    gradientEnd = Color(0xFFE8DBF6),
    scrim = Color(0x99302735),
    star = Color(0xFFE59A2E),
    danger = Color(0xFFD94B5A),
    accentText = Color(0xFF71466C),
    rimHighlight = Color(0xB3FFFFFF),
    glowScale = 0.44f,
    chip = Color(0x14895A82),
    online = Color(0xFF2E9E5B),
)

/** Horizon Dawn — the light theme: porcelain and muted rose. */
val HorizonDawn = AniMixColors(
    isDark = false,
    background = Color(0xFFFBF8FA),
    surface = Color(0xFFFFFFFF),
    surfaceRaised = Color(0xFFF2ECEF),
    surfaceGlass = Color(0xB8FFFFFF),
    outline = Color(0xFFE8E0E4),
    textPrimary = Color(0xFF2B2627),
    textSecondary = Color(0xFF6E6567),
    textMuted = Color(0xFFA2989A),
    accent = Color(0xFFB57F8C),
    accentStrong = Color(0xFF94606D),
    accentSoft = Color(0x24B57F8C),
    onAccent = Color(0xFFFFFFFF),
    gradientStart = Color(0xFFCB98A4),
    gradientEnd = Color(0xFFAD7482),
    scrim = Color(0x992B2627),
    star = Color(0xFFE59A2E),
    danger = Color(0xFFD94B5A),
    accentText = Color(0xFF8A5462),
    rimHighlight = Color(0xB3FFFFFF),
    glowScale = 0.7f,
    chip = Color(0x0D2B2627),
    online = Color(0xFF2E9E5B),
)

/** New Sence dark palette. The berry accent comes from the layered AniMix mark. */
val NewSenceBlueberry = HorizonDusk.copy(
    background = Color(0xFF141426),
    surface = Color(0xFF1D2138),
    surfaceRaised = Color(0xFF282D49),
    surfaceGlass = Color(0xAA252C47),
    outline = Color(0xFF3B4565),
    textPrimary = Color(0xFFF3F5FF),
    textSecondary = Color(0xFFBCC7E3),
    textMuted = Color(0xFF929FC1),
    accent = ArcticBlue,
    accentStrong = BrandLavender,
    accentSoft = Color(0x32AFC7FF),
    onAccent = Color(0xFF171934),
    gradientStart = BrandRose,
    gradientEnd = ArcticBlue,
    scrim = Color(0xCC111327),
    accentText = Color(0xFFDCE6FF),
    rimHighlight = Color(0x20FFFFFF),
    chip = Color(0x16AFC7FF),
    glowScale = 0.62f,
)

/** New Sence light palette, with a deeper accent for text contrast. */
val NewSenceGlacier = HorizonDawn.copy(
    background = Color(0xFFF3F8F9),
    surface = Color(0xFFFAFDFC),
    surfaceRaised = Color(0xFFDFEBEE),
    surfaceGlass = Color(0xB8FAFDFC),
    outline = Color(0xFFD0DFE2),
    textPrimary = Color(0xFF17272C),
    textSecondary = Color(0xFF415860),
    textMuted = Color(0xFF566D74),
    accent = Color(0xFF3B7382),
    accentStrong = Color(0xFF28606F),
    accentSoft = Color(0x253B7382),
    onAccent = Color(0xFF132D33),
    gradientStart = Color(0xFFD9EFF1),
    gradientEnd = lerp(Color(0xFFACD8E6), ArcticBlue, 0.38f),
    scrim = Color(0x99203840),
    accentText = Color(0xFF275762),
    chip = Color(0x143B7382),
    glowScale = 0.40f,
)

internal val WinterDark = NewSenceBlueberry.copy(
    background = Color(0xFF101A26), surface = Color(0xFF1A2735), surfaceRaised = Color(0xFF233547),
    surfaceGlass = Color(0xB3203244), outline = Color(0xFF3D5369),
    accent = Color(0xFFB8DBFA), accentStrong = BrandLavender, accentSoft = Color(0x32B8DBFA),
    onAccent = Color(0xFF172335), gradientStart = Color(0xFFE1EAF8), gradientEnd = BrandLavender,
    accentText = Color(0xFFDBECFF), scrim = Color(0xCC101A26),
)

internal val WinterLight = NewSenceGlacier.copy(
    background = Color(0xFFF0F5FB), surface = Color(0xFFFAFCFF), surfaceRaised = Color(0xFFE4ECF6),
    surfaceGlass = Color(0xB8FAFCFF), outline = Color(0xFFC8D6EA),
    accent = Color(0xFF395B86), accentStrong = Color(0xFF324B78), accentSoft = Color(0x28395B86),
    onAccent = Color(0xFF122641), gradientStart = Color(0xFFD7EAFB), gradientEnd = Color(0xFFD8CCF2),
    accentText = Color(0xFF304F78), scrim = Color(0x99223852),
)
