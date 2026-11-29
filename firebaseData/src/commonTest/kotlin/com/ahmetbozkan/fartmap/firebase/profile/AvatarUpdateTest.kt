package com.ahmetbozkan.fartmap.firebase.profile

import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import dev.gitlive.firebase.firestore.Timestamp
import kotlin.test.Test
import kotlin.test.assertEquals

/** STORY-01-07-05: the avatar change writes exactly `avatar_id` and a server-timestamp `updated_at`. */
class AvatarUpdateTest {

    @Test
    fun anAvatarChangeCarriesTheIdAndAServerTimestamp() {
        assertEquals(
            AppResult.Success(AvatarUpdate(avatarId = "avatar_free_cloud", updatedAt = Timestamp.ServerTimestamp)),
            buildAvatarUpdate("u1", "avatar_free_cloud"),
        )
    }

    @Test
    fun aBlankUidOrAvatarIdIsRejected() {
        assertEquals(AppResult.Failure(AppError.ValidationFailed("uid")), buildAvatarUpdate(" ", "avatar_free_cloud"))
        assertEquals(AppResult.Failure(AppError.ValidationFailed("avatar_id")), buildAvatarUpdate("u1", ""))
    }
}
