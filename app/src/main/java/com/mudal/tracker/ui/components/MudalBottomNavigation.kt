package com.mudal.tracker.ui.components

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import com.mudal.tracker.R
import com.mudal.tracker.presentation.navigation.BottomNavItem
import com.mudal.tracker.presentation.navigation.goHome
import com.mudal.tracker.ui.components.cards.ledgerCardBorderAlpha
import com.mudal.tracker.ui.effects.BlurredAnimatedVisibility
import com.mudal.tracker.ui.theme.Dimensions
import com.mudal.tracker.ui.theme.LocalIsDarkTheme
import com.mudal.tracker.ui.theme.Spacing
import com.mudal.tracker.ui.theme.mudal_green
import com.mudal.tracker.ui.theme.mudal_green_strong
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeEffectScope
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect

internal fun shouldShowDockLabel(
    @Suppress("UNUSED_PARAMETER") visibleTabCount: Int,
    @Suppress("UNUSED_PARAMETER") isSelected: Boolean,
    @Suppress("UNUSED_PARAMETER") fontScale: Float,
): Boolean = false

internal fun dockTabWeight(
    @Suppress("UNUSED_PARAMETER") visibleTabCount: Int,
    @Suppress("UNUSED_PARAMETER") isSelected: Boolean,
    @Suppress("UNUSED_PARAMETER") fontScale: Float,
): Float = 1f

@Composable
fun MudalBottomNavigation(
    modifier: Modifier = Modifier,
    navController: NavHostController,
    currentDestination: NavDestination?,
    blurEffects: Boolean = true,
    visible: Boolean = true,
    hiddenTabs: Set<String> = emptySet(),
    hazeState: HazeState = remember { HazeState() },
    onAddClick: (() -> Unit)? = null,
) {
    val navigationItems = BottomNavItem.visible(hiddenTabs)
    val isDark = LocalIsDarkTheme.current
    val fontScale = LocalDensity.current.fontScale

    val dockColor = if (isDark) MaterialTheme.colorScheme.surfaceContainer else mudal_green_strong
    val activeIndicatorColor = if (isDark) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        Color.White.copy(alpha = 0.16f)
    }
    val activeContentColor = if (isDark) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        Color.White
    }
    val inactiveContentColor = if (isDark) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        Color.White.copy(alpha = 0.78f)
    }

    Box(modifier = modifier) {
        BlurredAnimatedVisibility(
            visible = visible,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it }),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (blurEffects) Modifier.hazeEffect(
                            state = hazeState,
                            block = fun HazeEffectScope.() {
                                style = HazeDefaults.style(
                                    backgroundColor = Color.Transparent,
                                    tint = HazeDefaults.tint(dockColor.copy(alpha = 0.92f)),
                                    blurRadius = 20.dp,
                                    noiseFactor = -1f,
                                )
                                blurredEdgeTreatment = BlurredEdgeTreatment.Rectangle
                            }
                        ) else Modifier
                    ),
                shape = RectangleShape,
                color = if (blurEffects) dockColor.copy(alpha = 0.92f) else dockColor,
                tonalElevation = Dimensions.Elevation.bottomBar,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (isDark) {
                        HorizontalDivider(
                            thickness = Dimensions.Component.hairlineBorder,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(
                                alpha = ledgerCardBorderAlpha(isDark = true)
                            )
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .height(Dimensions.Component.floatingDockHeight)
                            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        navigationItems.forEach { item ->
                            val isSelected = currentDestination?.hierarchy?.any {
                                it.route?.substringBefore('?') == item.route
                            } == true
                            val labelText = stringResource(item.titleRes)
                            val tabWeight = dockTabWeight(
                                visibleTabCount = navigationItems.size,
                                isSelected = isSelected,
                                fontScale = fontScale
                            )
                            val contentColor = if (isSelected) activeContentColor else inactiveContentColor

                            Box(
                                modifier = Modifier
                                    .weight(tabWeight)
                                    .fillMaxHeight()
                                    .defaultMinSize(
                                        minWidth = Dimensions.Component.minTouchTarget,
                                        minHeight = Dimensions.Component.minTouchTarget
                                    )
                                    .clip(CircleShape)
                                    .semantics {
                                        selected = isSelected
                                    }
                                    .clickable(
                                        role = Role.Tab,
                                        onClick = {
                                            if (item == BottomNavItem.Home) {
                                                navController.goHome()
                                            } else {
                                                navController.navigate(item.route) {
                                                    popUpTo(navController.graph.startDestinationId) {
                                                        saveState = true
                                                    }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            }
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 56.dp, height = 36.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) activeIndicatorColor else Color.Transparent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = labelText,
                                        tint = contentColor,
                                        modifier = Modifier.size(Dimensions.Icon.inline)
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
