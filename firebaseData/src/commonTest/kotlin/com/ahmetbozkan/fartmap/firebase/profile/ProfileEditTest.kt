package com.ahmetbozkan.fartmap.firebase.profile

import com.ahmetbozkan.fartmap.core.domain.profile.ProfileEdit
import com.ahmetbozkan.fartmap.core.domain.profile.RenameGuard
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import dev.gitlive.firebase.firestore.Timestamp
import kotlin.test.Test
import kotlin.test.assertEquals

/** Edit-profile decisions 2, 4 and 6: the save's field set, and the guard stamped only with a rename. */
class ProfileEditTest {

    @Test
    fun aRenameTrimsTheNameAndStampsTheGuard() {
        val edit = ProfileEdit(displayName = "  Captain Toot ", guard = RenameGuard(10, 1), todayIndex = 10)
        assertEquals(
            AppResult.Success(
                ProfileEditWrite(
                    fields = listOf("display_name" to "Captain Toot", "updated_at" to Timestamp.ServerTimestamp),
                    guard = RenameGuardDto(day = 10, count = 2, updatedAt = Timestamp.ServerTimestamp),
                ),
            ),
            buildProfileEdit("u1", edit),
        )
    }

    @Test
    fun aNewDayStartsTheGuardOver() {
        val result =
            buildProfileEdit(
                "u1",
                ProfileEdit(displayName = "Captain Toot", guard = RenameGuard(9, 3), todayIndex = 10)
            )
        assertEquals(RenameGuardDto(10, 1, Timestamp.ServerTimestamp), (result as AppResult.Success).value.guard)
    }

    @Test
    fun anAvatarOnlySaveWritesNoGuard() {
        assertEquals(
            AppResult.Success(
                ProfileEditWrite(
                    fields = listOf("avatar_id" to "avatar_king", "updated_at" to Timestamp.ServerTimestamp),
                    guard = null,
                ),
            ),
            buildProfileEdit("u1", ProfileEdit(avatarId = "avatar_king")),
        )
    }

    @Test
    fun bothChangesGoInOneWrite() {
        val result =
            buildProfileEdit("u1", ProfileEdit(displayName = "Captain Toot", avatarId = "avatar_king", todayIndex = 3))
        val write = (result as AppResult.Success).value
        assertEquals(listOf("display_name", "avatar_id", "updated_at"), write.fields.map { it.first })
        assertEquals(RenameGuardDto(3, 1, Timestamp.ServerTimestamp), write.guard)
    }

    @Test
    fun badInputIsRejectedBeforeTheServer() {
        assertEquals(
            AppResult.Failure(AppError.ValidationFailed("uid")),
            buildProfileEdit(" ", ProfileEdit(avatarId = "a"))
        )
        assertEquals(AppResult.Failure(AppError.ValidationFailed("edit")), buildProfileEdit("u1", ProfileEdit()))
        assertEquals(
            AppResult.Failure(AppError.ValidationFailed("display_name")),
            buildProfileEdit("u1", ProfileEdit(displayName = "Yo")),
        )
        assertEquals(
            AppResult.Failure(AppError.ValidationFailed("display_name")),
            buildProfileEdit("u1", ProfileEdit(displayName = "Gas\nKing")),
        )
        assertEquals(
            AppResult.Failure(AppError.ValidationFailed("avatar_id")),
            buildProfileEdit("u1", ProfileEdit(avatarId = " "))
        )
    }
}
