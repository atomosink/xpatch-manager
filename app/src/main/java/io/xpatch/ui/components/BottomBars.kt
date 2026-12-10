package io.xpatch.ui.components
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.components.LiquidBottomTab
import com.kyant.backdrop.catalog.components.LiquidBottomTabs
import io.xpatch.data.LiquidGlassLevel
import io.xpatch.ui.screens.Tab
import io.xpatch.ui.theme.AnimationQuality
import io.xpatch.ui.theme.LocalAnimationQuality
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.NavigationBar as MiuixNavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarDefaults
import top.yukonga.miuix.kmp.basic.NavigationBarItem as MiuixNavigationBarItem
import top.yukonga.miuix.kmp.theme.MiuixTheme
@Composable
internal fun StandardBottomBar(current: Tab, onSelect: (Tab) -> Unit) {
    val colors = NavigationBarDefaults.navigationBarItemColors(
        unselectedContentColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        selectedContentColor = MiuixTheme.colorScheme.primary,
    )
    MiuixNavigationBar {
        Tab.entries.forEach { entry ->
            MiuixNavigationBarItem(
                selected = current == entry,
                onClick = { onSelect(entry) },
                icon = entry.icon,
                label = entry.label,
                colors = colors,
            )
        }
    }
}

@Composable
internal fun LiquidBar(
    current: Tab,
    backdrop: Backdrop,
    glassLevel: LiquidGlassLevel = LiquidGlassLevel.ENHANCED,
    onSelect: (Tab) -> Unit
) {
    val lowPower = LocalAnimationQuality.current == AnimationQuality.REDUCED
    val primary = MiuixTheme.colorScheme.primary
    val idle = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        LiquidBottomTabs(
            selectedTabIndex = { current.ordinal },
            onTabSelected = { index -> Tab.entries.getOrNull(index)?.let(onSelect) },
            backdrop = backdrop,
            tabsCount = Tab.entries.size,
            accentColor = primary,
            glassLevel = glassLevel,
            lowPower = lowPower,
            containerColor = MiuixTheme.colorScheme.surface,
        ) {
            Tab.entries.forEach { entry ->
                val selected = current == entry
                LiquidBottomTab(onClick = { onSelect(entry) }) {

                        MiuixIcon(
                            entry.icon,
                            contentDescription = entry.label,
                            modifier = Modifier.size(24.dp),
                            tint = if (selected) primary else idle,
                        )
                        MiuixText(
                            entry.label,
                            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) primary else idle,
                        )

                }
            }
        }
    }
}
