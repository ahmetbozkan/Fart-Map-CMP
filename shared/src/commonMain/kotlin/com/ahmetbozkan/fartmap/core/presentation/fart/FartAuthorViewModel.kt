package com.ahmetbozkan.fartmap.core.presentation.fart

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.profile.ProfileRepository
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

/** The opened fart's author name on the sheet (`screens/fart-sheet-preview.md`). */
sealed interface AuthorName {
    data object Loading : AuthorName

    /** [isSupporter]: the server-written supporter flag (fart-detail decision 15); the sheet shows the badge. */
    data class Known(val name: String, val isSupporter: Boolean = false) : AuthorName

    /** No profile, or a blank name: the sheet's line simply starts with the flavor. */
    data object Unknown : AuthorName
}

/**
 * Reads [authorUid]'s public display name once (keyed by uid in Koin): the first snapshot only, so no listener outlives
 * it. Only for someone else's fart; the sheet says "You" or "Fart Map Official" without a read. Listener errors are
 * the repository's (logged and retried); with no answer in [NAME_TIMEOUT] (offline, nothing cached) the name is
 * [AuthorName.Unknown] and the line starts with the flavor.
 */
class FartAuthorViewModel(
    authorUid: String,
    profiles: ProfileRepository,
) : StateViewModel<AuthorName, Nothing, Nothing>(AuthorName.Loading) {

    init {
        viewModelScope.launch {
            val profile = withTimeoutOrNull(NAME_TIMEOUT) { profiles.observePublicProfile(authorUid).first() }
            val name = profile?.displayName?.trim()?.takeIf { it.isNotEmpty() }
            setState { name?.let { AuthorName.Known(it, isSupporter = profile.isSupporter) } ?: AuthorName.Unknown }
        }
    }

    override fun onAction(action: Nothing) = Unit

    companion object {
        val NAME_TIMEOUT = 5.seconds
    }
}
