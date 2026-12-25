package com.sift.gallery.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sift.gallery.R
import com.sift.gallery.ui.theme.LocalReduceMotion
import com.sift.gallery.ui.theme.LocalSiftColors

/**
 * Icon-only Light / Dark theme toggle.
 * Displays the moon icon while Light mode is active and the sun icon while Dark mode is active.
 * Never exposes "System"; System theme remains exclusively in Settings.
 */
@Composable
fun LightDarkThemeToggle(
    isDarkActive: Boolean,
    onSelectDark: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalSiftColors.current
    val reduceMotion = LocalReduceMotion.current

    val rotation by animateFloatAsState(
        targetValue = if (isDarkActive) 180f else 0f,
        animationSpec = if (reduceMotion) {
            tween(0)
        } else {
            spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
        },
        label = "themeIconRotation"
    )

    val actionDesc = if (isDarkActive) "Switch to light theme" else "Switch to dark theme"

    Surface(
        modifier = modifier.size(42.dp),
        shape = CircleShape,
        color = colors.heroCardBackground,
        border = BorderStroke(1.dp, colors.subtleDivider)
    ) {
        IconButton(
            onClick = { onSelectDark(!isDarkActive) },
            modifier = Modifier.semantics { contentDescription = actionDesc }
        ) {
            AnimatedContent(
                targetState = isDarkActive,
                transitionSpec = {
                    val ms = if (reduceMotion) 0 else 180
                    (fadeIn(tween(ms)) + scaleIn(initialScale = 0.75f, animationSpec = tween(ms))) togetherWith
                        (fadeOut(tween(ms)) + scaleOut(targetScale = 0.75f, animationSpec = tween(ms)))
                },
                label = "themeIconTransition"
            ) { dark ->
                Icon(
                    painter = painterResource(if (dark) R.drawable.ic_sun else R.drawable.ic_moon),
                    contentDescription = null,
                    tint = colors.heroCardContent,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = rotation }
                )
            }
        }
    }
}
