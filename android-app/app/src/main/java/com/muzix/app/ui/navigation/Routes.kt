package com.muzix.app.ui.navigation

import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.graphics.vector.ImageVector

/** Every destination in the app, plus the `muzix://` deep-link shapes. */
object Routes {
    const val ARG_ID = "id"
    const val ARG_QUERY = "q"

    const val HOME = "home"
    const val SEARCH = "search"
    const val LIBRARY = "library"
    const val PROFILE = "profile"
    const val NOW_PLAYING = "nowPlaying"
    const val PLAYLIST = "playlist/{id}"
    const val ALBUM = "album/{id}"
    const val ARTIST = "artist/{id}"
    const val BROWSE = "browse"
    const val NOT_FOUND = "notFound"

    /**
     * Search with an optional query argument. The bottom tab navigates to [SEARCH]
     * (the default applies); Browse seeds a query through [search].
     */
    const val SEARCH_WITH_QUERY = "search?$ARG_QUERY={$ARG_QUERY}"

    fun playlist(id: Long): String = "playlist/$id"
    fun album(id: String): String = "album/${Uri.encode(id)}"
    fun artist(id: String): String = "artist/${Uri.encode(id)}"
    fun search(query: String? = null): String =
        if (query.isNullOrBlank()) SEARCH else "search?$ARG_QUERY=${Uri.encode(query)}"
}

data class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

val TopLevelDestinations = listOf(
    TopLevelDestination(Routes.HOME, "Home", Icons.Filled.Home),
    TopLevelDestination(Routes.SEARCH, "Search", Icons.Filled.Search),
    TopLevelDestination(Routes.LIBRARY, "Library", Icons.Filled.List),
    TopLevelDestination(Routes.PROFILE, "Profile", Icons.Filled.Person),
)
