package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.domain.profile.NewProfile
import com.ahmetbozkan.fartmap.core.domain.profile.ProfileRepository
import com.ahmetbozkan.fartmap.core.domain.profile.PublicProfile
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map

/**
 * Per-uid server view of `users/{uid}`: true = exists, false = server-confirmed missing, absent = nothing heard yet
 * (a cache-only miss emits nothing, like the Firestore implementation).
 */
class FakeProfileRepository : ProfileRepository {
    val server = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val created = mutableListOf<Pair<String, NewProfile>>()

    /** When true, a create is "rejected": the doc stays missing, as after a server rule rejection. */
    var rejectCreates = false
    var createError: AppError? = null

    /**
     * Public profiles per uid: a key mapped to null = no doc; an absent key = nothing heard yet (emits nothing, like a
     * listener waiting for its first snapshot).
     */
    val publicProfiles = MutableStateFlow<Map<String, PublicProfile?>>(emptyMap())

    override fun observeProfileExists(uid: String): Flow<Boolean> = server.map { it[uid] }.filterNotNull()

    override fun observePublicProfile(uid: String): Flow<PublicProfile?> = publicProfiles
        .filter { uid in it }
        .map { it[uid] }
        .distinctUntilChanged()

    override fun createProfile(uid: String, profile: NewProfile): AppResult<Unit> {
        createError?.let { return AppResult.Failure(it) }
        created += uid to profile
        // Pending local write → exists; a rejection rolls it back to missing.
        server.value = server.value + (uid to true)
        if (rejectCreates) server.value = server.value + (uid to false)
        return AppResult.Success(Unit)
    }

    /** Every accepted avatar change as (uid, avatar id). */
    val avatarUpdates = mutableListOf<Pair<String, String>>()
    var avatarUpdateError: AppError? = null

    /** Like the cache: an accepted change shows at once on that uid's public profile, if there is one. */
    override fun updateAvatar(uid: String, avatarId: String): AppResult<Unit> {
        avatarUpdateError?.let { return AppResult.Failure(it) }
        avatarUpdates += uid to avatarId
        publicProfiles.value[uid]?.let { publicProfiles.value = publicProfiles.value + (uid to it.copy(avatarId = avatarId)) }
        return AppResult.Success(Unit)
    }
}
