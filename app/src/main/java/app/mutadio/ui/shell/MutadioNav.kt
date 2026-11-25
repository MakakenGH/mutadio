package app.mutadio.ui.shell

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable

enum class Tab {
    EXPLORE,
    NOW,
    LIBRARY,
}

object Routes {
    const val EXPLORE = "explore"
    const val MAP = "map"
    const val PLAYER = "player"
    const val LIBRARY = "library"
}

val Tab.route: String
    get() = when (this) {
        Tab.EXPLORE -> Routes.EXPLORE
        Tab.NOW -> Routes.PLAYER
        Tab.LIBRARY -> Routes.LIBRARY
    }

val Tab.label: String
    get() = when (this) {
        Tab.EXPLORE -> "EXPLORE"
        Tab.NOW -> "NOW"
        Tab.LIBRARY -> "LIBRARY"
    }

val Tab.testTag: String
    get() = when (this) {
        Tab.EXPLORE -> "tab-explore"
        Tab.NOW -> "tab-now"
        Tab.LIBRARY -> "tab-library"
    }

fun tabForRoute(route: String?): Tab? = when (route) {
    Routes.EXPLORE -> Tab.EXPLORE
    Routes.PLAYER -> Tab.NOW
    Routes.LIBRARY -> Tab.LIBRARY
    else -> null
}

@Composable
internal fun MutadioNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = Routes.EXPLORE,
        modifier = modifier,
    ) {
        composable(Routes.EXPLORE) { ExplorePlaceholder() }
        composable(Routes.MAP) { MapPlaceholder() }
        composable(Routes.PLAYER) { NowPlaceholder() }
        composable(Routes.LIBRARY) { LibraryPlaceholder() }
    }
}
