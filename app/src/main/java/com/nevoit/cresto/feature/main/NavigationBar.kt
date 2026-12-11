package com.nevoit.cresto.feature.main

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import com.kyant.shapes.Capsule
import com.nevoit.cresto.theme.AppColors
import com.nevoit.glasense.material.MaterialRecipes
import com.nevoit.glasense.material.glass
import com.nevoit.glasense.material.rememberMaterialRenderEffectOrNull
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.nevoit.cresto.R
import com.nevoit.cresto.ui.components.glasense.GlasenseNavigationButton
import com.nevoit.glasense.core.component.Icon

@Composable
internal fun BoxScope.NavigationBar(
    tabBarY: () -> Float,
    currentRoute: () -> String,
    onCurrentRouteChange: (String) -> Unit,
    backdrop: LayerBackdrop,
    liquidGlass: Boolean
) {
    val currentRoute = currentRoute()
    if (liquidGlass) {
        SlidingGlassNavigation(tabBarY, currentRoute, onCurrentRouteChange, backdrop)
        return
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
            .graphicsLayer {
                translationY = tabBarY()
            }
            .height(56.dp)
            .align(Alignment.BottomCenter),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        GlasenseNavigationButton(
            modifier = Modifier.weight(1f),
            isActive = currentRoute == Screen.Home.route,
            onClick = {
                if (currentRoute != Screen.Home.route) {
                    onCurrentRouteChange(Screen.Home.route)
                }
            },
            backdrop = backdrop,
            liquidGlass = liquidGlass
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_list),
                contentDescription = stringResource(R.string.todos)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        GlasenseNavigationButton(
            modifier = Modifier.weight(1f),
            isActive = currentRoute == Screen.Star.route,
            onClick = {
                if (currentRoute != Screen.Star.route) {
                    onCurrentRouteChange(Screen.Star.route)
                }
            },
            backdrop = backdrop,
            liquidGlass = liquidGlass
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_time_line),
                contentDescription = stringResource(R.string.calendar_view)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        GlasenseNavigationButton(
            modifier = Modifier.weight(1f),
            isActive = currentRoute == Screen.Settings.route,
            onClick = {
                if (currentRoute != Screen.Settings.route) {
                    onCurrentRouteChange(Screen.Settings.route)
                }
            },
            backdrop = backdrop,
            liquidGlass = liquidGlass
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_magnifying_glass_sparkle),
                contentDescription = stringResource(R.string.insights)
            )
        }
    }
}
// Cresto personal modification: one glass capsule with a spring-animated, draggable selection.
@Composable
private fun BoxScope.SlidingGlassNavigation(
    tabBarY: () -> Float,
    currentRoute: String,
    onCurrentRouteChange: (String) -> Unit,
    backdrop: LayerBackdrop
) {
    val routes = remember { listOf(Screen.Home.route, Screen.Star.route, Screen.Settings.route) }
    val icons = remember { listOf(R.drawable.ic_list, R.drawable.ic_time_line, R.drawable.ic_magnifying_glass_sparkle) }
    val labels = remember { listOf(R.string.todos, R.string.calendar_view, R.string.insights) }
    val selected = routes.indexOf(currentRoute).coerceAtLeast(0)
    val selectRoute by rememberUpdatedState(onCurrentRouteChange)
    val material = rememberMaterialRenderEffectOrNull(MaterialRecipes.thin())
    val tint = AppColors.primary
    val surface = AppColors.pageBackground
    val baseModifier = if (material != null) Modifier.glass(
        backdrop = backdrop, shape = Capsule(), materialEffect = material,
        onDrawSurface = { drawRect(surface.copy(alpha = .42f)) }
    ) else Modifier.clip(Capsule()).background(surface)
    val sliderModifier = if (material != null) Modifier.glass(
        backdrop = backdrop, shape = Capsule(), materialEffect = material,
        onDrawSurface = { drawRect(tint.copy(alpha = .30f)) }
    ) else Modifier.clip(Capsule()).background(tint.copy(alpha = .28f))

    BoxWithConstraints(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
            .graphicsLayer { translationY = tabBarY() }
            .height(56.dp)
            .then(baseModifier)
            .padding(4.dp)
            .selectableGroup()
    ) {
        val cell = maxWidth / 3
        var dragX by remember { mutableFloatStateOf(-1f) }
        val target = if (dragX >= 0f) {
            cell * dragX.coerceIn(0f, 2f)
        } else cell * selected
        val indicatorX by animateDpAsState(
            targetValue = target,
            animationSpec = spring(dampingRatio = .78f, stiffness = 450f),
            label = "glass selection"
        )
        Box(
            Modifier.offset(x = indicatorX).width(cell).height(48.dp).then(sliderModifier)
        )
        Row(
            modifier = Modifier.fillMaxSize().pointerInput(Unit) {
                var fingerX = 0f
                detectHorizontalDragGestures(
                    onDragStart = { point ->
                        fingerX = point.x
                        dragX = (fingerX / (size.width / 3f) - .5f).coerceIn(0f, 2f)
                    },
                    onDragEnd = {
                        val index = (fingerX / (size.width / 3f)).toInt().coerceIn(0, 2)
                        selectRoute(routes[index])
                        dragX = -1f
                    },
                    onDragCancel = { dragX = -1f }
                ) { change, amount ->
                    change.consume()
                    fingerX += amount
                    dragX = (fingerX / (size.width / 3f) - .5f).coerceIn(0f, 2f)
                }
            },
            verticalAlignment = Alignment.CenterVertically
        ) {
            routes.forEachIndexed { index, route ->
                Box(
                    modifier = Modifier.weight(1f).height(48.dp)
                        .clip(Capsule())
                        .selectable(
                            selected = selected == index,
                            role = Role.Tab,
                            onClick = { if (selected != index) onCurrentRouteChange(route) }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(icons[index]),
                        contentDescription = stringResource(labels[index])
                    )
                }
            }
        }
    }
}
