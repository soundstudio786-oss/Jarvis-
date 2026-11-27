package com.example.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.R
import com.example.domain.model.WorkspaceDepartment

enum class JarvisRoute(
    val routeId: String,
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val showInPrimaryNav: Boolean = true
) {
    COMMAND("route_command", R.string.nav_command, Icons.Filled.Terminal, Icons.Outlined.Terminal, true),
    TASKS("route_tasks", R.string.nav_tasks, Icons.Filled.CheckCircle, Icons.Outlined.CheckCircle, true),
    CORP("route_corp", R.string.nav_corp, Icons.Filled.Groups, Icons.Outlined.Groups, true),
    STUDIO("route_studio", R.string.nav_studio, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, true),
    MODELS("route_models", R.string.nav_models, Icons.Filled.Hub, Icons.Outlined.Hub, true),
    SYSTEM("route_system", R.string.nav_system, Icons.Filled.Settings, Icons.Outlined.Settings, false)
}

data class JarvisNavigationState(
    val currentRoute: JarvisRoute = JarvisRoute.COMMAND,
    val backStack: List<JarvisRoute> = listOf(JarvisRoute.COMMAND),
    val activeDepartment: WorkspaceDepartment = WorkspaceDepartment.PERSONAL,
    val scopeDataByDepartment: Boolean = true
) {
    val canNavigateBack: Boolean
        get() = backStack.size > 1
}

object JarvisNavigator {
    fun navigateTo(state: JarvisNavigationState, destination: JarvisRoute): JarvisNavigationState {
        if (state.currentRoute == destination) return state
        val updatedStack = if (destination == JarvisRoute.COMMAND) {
            listOf(JarvisRoute.COMMAND)
        } else {
            (state.backStack.filterNot { it == destination } + destination).takeLast(8)
        }
        return state.copy(
            currentRoute = destination,
            backStack = updatedStack
        )
    }

    fun navigateBack(state: JarvisNavigationState): JarvisNavigationState {
        if (state.backStack.size <= 1) {
            return if (state.currentRoute != JarvisRoute.COMMAND) {
                state.copy(
                    currentRoute = JarvisRoute.COMMAND,
                    backStack = listOf(JarvisRoute.COMMAND)
                )
            } else {
                state
            }
        }
        val popped = state.backStack.dropLast(1)
        return state.copy(
            currentRoute = popped.last(),
            backStack = popped
        )
    }

    fun selectDepartment(
        state: JarvisNavigationState,
        department: WorkspaceDepartment
    ): JarvisNavigationState = state.copy(activeDepartment = department)

    fun setScopeByDepartment(
        state: JarvisNavigationState,
        scoped: Boolean
    ): JarvisNavigationState = state.copy(scopeDataByDepartment = scoped)
}
