package io.xpatch.ui.theme
import androidx.compose.ui.graphics.Color
import io.xpatch.data.ThemeColor
internal val GlassHighlight = Color(0xFFFFFFFF)
internal val GlassShade = Color(0xFF000000)

internal fun seedOf(color: ThemeColor): Color = Color(color.seed)
