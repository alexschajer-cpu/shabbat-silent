package app.shabbatsilent

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

// The look: warm cream and plum by day, deep navy and candlelight gold by night. Serif
// headings (Source Serif 4) for names and titles; the system sans for everything else.

val Serif = FontFamily(Font(R.font.serif_semibold, FontWeight.SemiBold))

/** Colours outside the Material scheme: the candlelit hero card and its accents. */
@Immutable
data class Brand(
    val heroTop: Color,
    val heroBottom: Color,
    val heroBorder: Color,
    val onHero: Color,
    val gold: Color,
    val glow: Color,
    val pill: Color,
    val onPill: Color,
    val cardBorder: Color,
)

private val LightBrand = Brand(
    heroTop = Color(0xFFFFF6E3), heroBottom = Color(0xFFFCE7BF), heroBorder = Color(0xFFF1D38E),
    onHero = Color(0xFF3B1F4F), gold = Color(0xFFC08A1E), glow = Color(0x55FFC94D),
    pill = Color(0xFFF6E6EC), onPill = Color(0xFF3B1F4F), cardBorder = Color(0xFFEADCD3),
)

private val DarkBrand = Brand(
    heroTop = Color(0xFF2C2650), heroBottom = Color(0xFF3A2A3F), heroBorder = Color(0xFF5B4A6E),
    onHero = Color(0xFFFFF1D6), gold = Color(0xFFF0C674), glow = Color(0x44FFC94D),
    pill = Color(0xFF453A63), onPill = Color(0xFFFFF1D6), cardBorder = Color(0xFF2E3455),
)

val LocalBrand = staticCompositionLocalOf { LightBrand }

private val LightScheme = lightColorScheme(
    primary = Color(0xFF6A3D9A), onPrimary = Color.White,
    primaryContainer = Color(0xFFEFE2F8), onPrimaryContainer = Color(0xFF341A55),
    secondary = Color(0xFFA8771A), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFCEBC8), onSecondaryContainer = Color(0xFF3F2A05),
    background = Color(0xFFFBF3EA), onBackground = Color(0xFF2B1A33),
    surface = Color(0xFFFBF3EA), onSurface = Color(0xFF2B1A33),
    surfaceVariant = Color(0xFFF2E7E3), onSurfaceVariant = Color(0xFF66566C),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFFFAF5),
    surfaceContainer = Color(0xFFFFF9F3), surfaceContainerHigh = Color(0xFFFFFBF7),
    surfaceContainerHighest = Color(0xFFFFFCF8),
    outline = Color(0xFFB9A9B5), outlineVariant = Color(0xFFEADCD3),
    error = Color(0xFFB3261E), errorContainer = Color(0xFFFBE3DE), onErrorContainer = Color(0xFF5C1710),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFFD2B8F2), onPrimary = Color(0xFF38205C),
    primaryContainer = Color(0xFF412D6A), onPrimaryContainer = Color(0xFFEDDDFF),
    secondary = Color(0xFFF0C674), onSecondary = Color(0xFF3F2A05),
    secondaryContainer = Color(0xFF4B3A1A), onSecondaryContainer = Color(0xFFFCEBC8),
    background = Color(0xFF11142A), onBackground = Color(0xFFF1E9F5),
    surface = Color(0xFF11142A), onSurface = Color(0xFFF1E9F5),
    surfaceVariant = Color(0xFF262B48), onSurfaceVariant = Color(0xFFBDB3C9),
    surfaceContainerLowest = Color(0xFF0C0F22), surfaceContainerLow = Color(0xFF181C36),
    surfaceContainer = Color(0xFF1B1F3A), surfaceContainerHigh = Color(0xFF1D223E),
    surfaceContainerHighest = Color(0xFF1F2442),
    outline = Color(0xFF6F6888), outlineVariant = Color(0xFF2E3455),
    error = Color(0xFFFFB4AB), errorContainer = Color(0xFF5A2626), onErrorContainer = Color(0xFFFFDAD4),
)

private val AppTypography = Typography().let { t ->
    t.copy(
        displaySmall = t.displaySmall.copy(fontFamily = Serif, fontWeight = FontWeight.SemiBold),
        headlineLarge = t.headlineLarge.copy(fontFamily = Serif, fontWeight = FontWeight.SemiBold),
        headlineMedium = t.headlineMedium.copy(fontFamily = Serif, fontWeight = FontWeight.SemiBold),
        headlineSmall = t.headlineSmall.copy(fontFamily = Serif, fontWeight = FontWeight.SemiBold),
        titleLarge = t.titleLarge.copy(fontFamily = Serif, fontWeight = FontWeight.SemiBold),
    )
}

@Composable
fun ShabbatTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    CompositionLocalProvider(LocalBrand provides if (dark) DarkBrand else LightBrand) {
        MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme, typography = AppTypography, content = content)
    }
}

/** The small letter-spaced label above a group, e.g. "TIMES". */
val SectionLabelStyle = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.6.sp)

enum class Tone { Normal, Accent, Warning }

/** The app's card: rounded, a hairline border, and a fill that says how urgent it is. */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    tone: Tone = Tone.Normal,
    onClick: (() -> Unit)? = null,
    padding: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val brand = LocalBrand.current
    val (fill, border) = when (tone) {
        Tone.Normal -> scheme.surfaceContainerHighest to brand.cardBorder
        Tone.Accent -> scheme.primaryContainer.copy(alpha = 0.55f) to scheme.primaryContainer
        Tone.Warning -> scheme.errorContainer to scheme.error.copy(alpha = 0.35f)
    }
    val contentColor = if (tone == Tone.Warning) scheme.onErrorContainer else scheme.onSurface
    val shape = RoundedCornerShape(20.dp)
    Surface(
        modifier = modifier.fillMaxWidth().clip(shape).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = fill,
        contentColor = contentColor,
        border = BorderStroke(1.dp, border),
    ) {
        Column(
            if (padding) Modifier.padding(horizontal = 18.dp, vertical = 16.dp) else Modifier,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

/** An icon beside a title and text, the layout of most cards. */
@Composable
fun IconRow(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
    trailing: @Composable (RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp), content = content)
        trailing?.invoke(this)
    }
}

/** A card that shows one thing and offers to change it: icon, title, line, | Change. */
@Composable
fun SummaryCard(@DrawableRes icon: Int, title: String, subtitle: String, action: String, onAction: () -> Unit) {
    AppCard(onClick = onAction) {
        IconRow(icon, trailing = {
            Box(Modifier.padding(horizontal = 8.dp).width(1.dp).height(36.dp).background(MaterialTheme.colorScheme.outlineVariant))
            TextButton(onClick = onAction) { Text(action, fontWeight = FontWeight.SemiBold) }
        }) {
            Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A tappable row with an icon and a chevron, for lists of places to go. */
@Composable
fun NavRow(@DrawableRes icon: Int, title: String, subtitle: String? = null, onClick: () -> Unit) {
    IconRow(
        icon,
        Modifier.clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 14.dp),
        trailing = {
            Icon(
                painterResource(R.drawable.ic_chevron), contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A group of rows in one card, with dividers between them. */
@Composable
fun RowGroup(rows: List<@Composable () -> Unit>) {
    AppCard(padding = false) {
        rows.forEachIndexed { i, row ->
            if (i > 0) HorizontalDivider(Modifier.padding(start = 18.dp), color = MaterialTheme.colorScheme.outlineVariant)
            row()
        }
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = SectionLabelStyle,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 6.dp, top = 12.dp, bottom = 2.dp),
    )
}

/** A rounded tag holding a value, such as a time. */
@Composable
fun Pill(text: String) {
    val brand = LocalBrand.current
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = brand.onPill,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(brand.pill).padding(horizontal = 14.dp, vertical = 6.dp),
    )
}

/** The background behind the hero card: a candlelit gradient. */
@Composable
fun heroBrush(): Brush {
    val b = LocalBrand.current
    return Brush.verticalGradient(listOf(b.heroTop, b.heroBottom))
}

/** A full-screen page (settings, about), with a serif title and Done. Scrolls. */
@Composable
fun Page(title: String, onDismiss: () -> Unit, action: String = "Done", content: @Composable ColumnScope.() -> Unit) {
    PageFrame(title, onDismiss, action) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content()
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Screenshot tests set this to draw pages in place instead of in a dialog window. */
val LocalInlinePages = staticCompositionLocalOf { false }

/** The frame of a full-screen page; the content arranges (and scrolls) itself. */
@Composable
fun PageFrame(title: String, onDismiss: () -> Unit, action: String = "Done", content: @Composable ColumnScope.() -> Unit) {
    if (LocalInlinePages.current) {
        PageBody(title, onDismiss, action, content)
    } else {
        Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            ShabbatTheme { PageBody(title, onDismiss, action, content) }
        }
    }
}

@Composable
private fun PageBody(title: String, onDismiss: () -> Unit, action: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.safeDrawingPadding().fillMaxSize()) {
            Row(
                Modifier.padding(start = 24.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text(action, fontWeight = FontWeight.SemiBold) }
            }
            content()
        }
    }
}
