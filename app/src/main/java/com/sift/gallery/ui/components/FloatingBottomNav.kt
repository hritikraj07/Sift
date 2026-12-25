package com.sift.gallery.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.sift.gallery.R
import com.sift.gallery.ui.theme.LocalReduceMotion
import com.sift.gallery.ui.theme.LocalSiftColors

enum class SiftTab(
    val route: String,
    val label: String,
    @param:DrawableRes val iconRes: Int
) {
    HOME("home", "Home", R.drawable.ic_nav_home),
    GALLERY("gallery", "Gallery", R.drawable.ic_nav_gallery),
    FILES("files", "Files", R.drawable.ic_nav_files),
    ACTIVITY("activity", "Activity", R.drawable.ic_nav_activity),
    SETTINGS("settings", "Settings", R.drawable.ic_nav_settings)
}

@Composable
fun FloatingBottomNav(
    currentRoute: String?,
    onSelectTab: (SiftTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalSiftColors.current
    val reduceMotion = LocalReduceMotion.current

    val selectedIndex = SiftTab.entries.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)
    val dpSpec = remember(reduceMotion) {
        if (reduceMotion) tween<androidx.compose.ui.unit.Dp>(0)
        else spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
    }
    val floatSpec = remember(reduceMotion) {
        if (reduceMotion) tween<Float>(0)
        else spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMedium)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        val barInteraction = remember { MutableInteractionSource() }
        Surface(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .height(62.dp)
                .clickable(
                    interactionSource = barInteraction,
                    indication = null,
                    onClick = {}
                ),
            shape = CircleShape,
            color = colors.navBarBackground,
            border = BorderStroke(1.dp, colors.navBarBorder),
            shadowElevation = 10.dp
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                val activeWeight = 1.85f
                val totalWeight = (SiftTab.entries.size - 1) + activeWeight
                val unitWidth = maxWidth / totalWeight
                val activeWidth = unitWidth * activeWeight
                val targetX = unitWidth * selectedIndex

                val indicatorX by animateDpAsState(
                    targetValue = targetX,
                    animationSpec = dpSpec,
                    label = "navIndicatorX"
                )

                // Sliding active pill sits behind the row of tabs.
                Box(
                    modifier = Modifier
                        .offset { IntOffset(indicatorX.roundToPx(), 0) }
                        .width(activeWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(25.dp))
                        .background(colors.navBarActiveChip)
                )

                Row(
                    modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SiftTab.entries.forEachIndexed { index, tab ->
                        val isSelected = index == selectedIndex
                        val slotWidth by animateDpAsState(
                            targetValue = if (isSelected) activeWidth else unitWidth,
                            animationSpec = dpSpec,
                            label = "slotW_${tab.name}"
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (isSelected) 1.06f else 0.96f,
                            animationSpec = floatSpec,
                            label = "iconScale_${tab.name}"
                        )
                        val tint by animateColorAsState(
                            targetValue = if (isSelected) colors.navBarActiveContent else colors.navBarContent,
                            animationSpec = tween(if (reduceMotion) 0 else 180),
                            label = "iconTint_${tab.name}"
                        )
                        val interaction = remember(tab) { MutableInteractionSource() }

                        Row(
                            modifier = Modifier
                                .width(slotWidth)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(25.dp))
                                .semantics {
                                    contentDescription = tab.label
                                    selected = isSelected
                                }
                                .clickable(
                                    interactionSource = interaction,
                                    indication = null,
                                    role = Role.Tab,
                                    onClick = { onSelectTab(tab) }
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                painter = painterResource(tab.iconRes),
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier
                                    .size(20.dp)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    }
                            )
                            AnimatedVisibility(
                                visible = isSelected,
                                enter = if (reduceMotion) fadeIn(tween(0)) else {
                                    fadeIn(tween(180)) + expandHorizontally(tween(200))
                                },
                                exit = if (reduceMotion) fadeOut(tween(0)) else {
                                    fadeOut(tween(120)) + shrinkHorizontally(tween(160))
                                }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = tint,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Clip
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
