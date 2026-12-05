package com.cloudora.app.ui.theme

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Material 3 Expressive scalloped / flower badge shape (as seen on m3.material.io).
 */
class ScallopedBadgeShape(
    private val lobes: Int = 8,
    private val amplitudeRatio: Float = 0.085f,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val baseR = min(size.width, size.height) / 2f * (1f - amplitudeRatio)
        val amp = min(size.width, size.height) / 2f * amplitudeRatio
        val steps = lobes * 18
        val path = Path()
        for (i in 0..steps) {
            val theta = (2.0 * PI * i / steps).toFloat()
            val r = baseR + amp * cos(lobes * theta)
            val x = cx + r * cos(theta)
            val y = cy + r * sin(theta)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

/**
 * Material 3 Expressive Hero Card with subtle organic scalloped & pill geometric accents.
 */
@Composable
fun ExpressiveHeroCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    content: @Composable BoxScope.() -> Unit,
) {
    val shapes = LocalExpressiveShapes.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shapes.heroCardShape,
        color = containerColor,
        contentColor = contentColor,
        tonalElevation = 2.dp,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // M3 Expressive organic decorative motif in background
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                // Top-right scalloped flower watermark
                val cx = w * 0.90f
                val cy = h * 0.22f
                val lobes = 8
                val baseR = min(w, h) * 0.42f
                val amp = baseR * 0.12f
                val flowerPath = Path()
                val steps = 120
                for (i in 0..steps) {
                    val theta = (2.0 * PI * i / steps).toFloat()
                    val r = baseR + amp * cos(lobes * theta)
                    val x = cx + r * cos(theta)
                    val y = cy + r * sin(theta)
                    if (i == 0) flowerPath.moveTo(x, y) else flowerPath.lineTo(x, y)
                }
                flowerPath.close()
                drawPath(
                    path = flowerPath,
                    color = accentColor.copy(alpha = 0.10f),
                )
                // Bottom-left soft circle accent
                drawCircle(
                    color = accentColor.copy(alpha = 0.07f),
                    radius = min(w, h) * 0.32f,
                    center = Offset(w * 0.08f, h * 0.95f),
                )
            }
            content()
        }
    }
}

/**
 * Expressive tonal card using the user's selected MD3 shape style.
 */
@Composable
fun ExpressiveTonalCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    border: BorderStroke? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shapes = LocalExpressiveShapes.current
    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = shapes.cardShape,
            colors = CardDefaults.cardColors(containerColor = containerColor),
            border = border,
            content = content,
        )
    } else {
        Card(
            modifier = modifier.fillMaxWidth(),
            shape = shapes.cardShape,
            colors = CardDefaults.cardColors(containerColor = containerColor),
            border = border,
            content = content,
        )
    }
}

/**
 * Expressive icon badge rendered inside a scalloped or pill container.
 */
@Composable
fun ExpressiveIconBadge(
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    scalloped: Boolean = true,
) {
    val shape = if (scalloped) ScallopedBadgeShape(lobes = 8) else LocalExpressiveShapes.current.chipShape
    Surface(
        modifier = modifier.size(size),
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(size * 0.48f),
            )
        }
    }
}

/**
 * Material 3 Expressive quick-action tile with scalloped icon badge.
 */
@Composable
fun ExpressiveActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    badgeColor: Color = MaterialTheme.colorScheme.primaryContainer,
    badgeContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
    ExpressiveTonalCard(
        modifier = modifier,
        containerColor = containerColor,
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ExpressiveIconBadge(
                icon = icon,
                contentDescription = title,
                size = 42.dp,
                containerColor = badgeColor,
                contentColor = badgeContentColor,
                scalloped = true,
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Interactive Material 3 Expressive Theme Studio sheet.
 * Lets the user customize seed palette, Dynamic Color (Monet), dark mode,
 * and button/card shape style (圆润胶囊 / 经典圆角 / 利落方圆).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeCustomizerSheet(
    config: CloudoraThemeConfig,
    onConfigChange: (CloudoraThemeConfig) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val shapes = LocalExpressiveShapes.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = shapes.heroCardShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ExpressiveIconBadge(
                    icon = Icons.Rounded.Palette,
                    contentDescription = "主题外观",
                    size = 44.dp,
                    scalloped = true,
                )
                Column {
                    Text(
                        text = "Material 3 Expressive 外观",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "自定义色板、动态取色与按钮/卡片几何形状",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Live preview card
            ExpressiveHeroCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "${config.palette.displayName} · ${config.shapeStyle.displayName}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = config.shapeStyle.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Button(
                        onClick = {},
                        shape = shapes.buttonShape,
                    ) {
                        Text("胶囊/圆角预览")
                    }
                }
            }

            // 1. Dark mode selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "明暗模式",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ThemeDarkMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = config.darkMode == mode,
                            onClick = { onConfigChange(config.copy(darkMode = mode)) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = ThemeDarkMode.entries.size,
                            ),
                            label = { Text(mode.displayName) },
                        )
                    }
                }
            }

            // 2. Shape style selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "按钮与卡片形状",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ExpressiveShapeStyle.entries.forEachIndexed { index, style ->
                        SegmentedButton(
                            selected = config.shapeStyle == style,
                            onClick = { onConfigChange(config.copy(shapeStyle = style)) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = ExpressiveShapeStyle.entries.size,
                            ),
                            label = {
                                Text(
                                    text = style.displayName,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }
            }

            // 3. Dynamic color (Android 12+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Surface(
                    shape = shapes.cardShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Column {
                                Text(
                                    text = "系统壁纸动态取色 (Monet)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = "开启后将跟随 Android 12+ 系统主题色",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = config.dynamicColor,
                            onCheckedChange = { onConfigChange(config.copy(dynamicColor = it)) },
                        )
                    }
                }
            }

            // 4. Palette swatches
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "精选 MD3 色板",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    ThemePalette.entries.forEach { palette ->
                        val selected = !config.dynamicColor && config.palette == palette
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    onConfigChange(
                                        config.copy(
                                            palette = palette,
                                            dynamicColor = false,
                                        ),
                                    )
                                }
                                .padding(4.dp),
                        ) {
                            Surface(
                                modifier = Modifier.size(44.dp),
                                shape = if (selected) ScallopedBadgeShape(lobes = 8) else CircleShape,
                                color = palette.seedColor,
                                border = if (selected) {
                                    BorderStroke(2.5.dp, MaterialTheme.colorScheme.onSurface)
                                } else {
                                    null
                                },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = palette.displayName,
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                            Text(
                                text = palette.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }
            }

            HorizontalDivider()

            FilledTonalButton(
                onClick = onDismiss,
                shape = shapes.buttonShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Text("完成设置")
            }
        }
    }
}
