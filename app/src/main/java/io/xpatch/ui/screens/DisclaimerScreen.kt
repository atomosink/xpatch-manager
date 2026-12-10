package io.xpatch.ui.screens
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import io.xpatch.ui.theme.xpShape
import io.xpatch.ui.util.rememberListBottomPadding
import top.yukonga.miuix.kmp.theme.MiuixTheme
internal val DisclaimerSectionSpacing = 24.dp
@Composable
internal fun DisclaimerScreen(modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 8.dp,
            bottom = rememberListBottomPadding(false) + 16.dp,
        ),
    ) {
        item { DisclaimerIntroCard() }
        item { Spacer(Modifier.height(DisclaimerSectionSpacing)) }
        DisclaimerData.sections.forEachIndexed { index, section ->
            item(key = section.title) {
                DisclaimerSectionHeader(index + 1, section.title)
                Spacer(Modifier.height(DisclaimerSectionSpacing))
                DisclaimerParagraphs(section)
                Spacer(Modifier.height(DisclaimerSectionSpacing))
            }
        }
        item { DisclaimerFooter() }
    }
}

@Composable
internal fun DisclaimerIntroCard(modifier: Modifier = Modifier) {
    val container = MiuixTheme.colorScheme.surfaceContainer
    val content = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(xpShape(16.dp))
            .background(container)
            .padding(18.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = Icons.Rounded.Gavel,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(26.dp),
        )
        Spacer(Modifier.width(14.dp))
        Text(
            DisclaimerData.INTRO,
            style = MiuixTheme.textStyles.footnote1,
            color = content,
        )
    }
}

@Composable
internal fun DisclaimerSectionHeader(number: Int, title: String) {
    val container = MiuixTheme.colorScheme.surfaceContainerHigh
    val onContainer = MiuixTheme.colorScheme.onSurface
    val titleColor = MiuixTheme.colorScheme.onSurface
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(container),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                number.toString(),
                style = MiuixTheme.textStyles.body2,
                color = onContainer,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            title,
            style = MiuixTheme.textStyles.title3,
            color = titleColor,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
internal fun DisclaimerParagraphs(section: DisclaimerSection) {
    val bodyColor = MiuixTheme.colorScheme.onSurface
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        section.paragraphs.forEachIndexed { index, text ->
            val emphasized = section.highlight && index == section.paragraphs.lastIndex
            Text(
                text,
                style = MiuixTheme.textStyles.body2,
                color = bodyColor,
                fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
    }
}

@Composable
internal fun DisclaimerFooter() {
    val hint = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "XPatch " + DisclaimerData.versionLine(),
            style = MiuixTheme.textStyles.footnote2,
            color = hint,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "开发者邮箱 " + DisclaimerData.CONTACT,
            style = MiuixTheme.textStyles.footnote2,
            color = hint,
        )
    }
}
