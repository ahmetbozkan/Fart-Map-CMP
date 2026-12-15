package com.ahmetbozkan.fartmap.firebase.profile

import com.ahmetbozkan.fartmap.core.domain.profile.DisplayNameRules
import com.ahmetbozkan.fartmap.core.domain.profile.ProfileEdit
import com.ahmetbozkan.fartmap.core.domain.profile.RenameGuard
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import dev.gitlive.firebase.firestore.BaseTimestamp
import dev.gitlive.firebase.firestore.BaseTimestampSerializer
import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `users/{uid}/private/rename_guard` as the rules check it (`validRenameGuard`): exactly these three fields. */
@Serializable
internal data class RenameGuardDto(
    @SerialName("day") val day: Long,
    @SerialName("count") val count: Long,
    @SerialName("updated_at") @Serializable(with = BaseTimestampSerializer::class)
    val updatedAt: BaseTimestamp,
)

/** Reading the guard back: only the day and count matter; anything missing means no guard. */
@Serializable
internal data class RenameGuardReadDto(
    @SerialName("day") val day: Long? = null,
    @SerialName("count") val count: Long? = null,
) {
    fun toDomain(): RenameGuard? = if (day != null && count != null) RenameGuard(day, count.toInt()) else null
}

/** The one account field the profile reads: the server's name-reset notice (edit-profile decision 7). */
@Serializable
internal data class NameNoticeReadDto(@SerialName("name_reset_notice") val nameResetNotice: Boolean? = null)

/** One save: the profile fields to update (always with `updated_at`) and the guard to stamp when the name changes. */
internal data class ProfileEditWrite(val fields: List<Pair<String, Any>>, val guard: RenameGuardDto?)

/**
 * Pure, so a test pins the field set: the name is trimmed and checked against [DisplayNameRules] (the rules would
 * reject it anyway), the guard is stamped only with a rename, and an edit that changes nothing writes nothing.
 */
internal fun buildProfileEdit(uid: String, edit: ProfileEdit): AppResult<ProfileEditWrite> {
    val name = edit.displayName?.trim()
    val avatarId = edit.avatarId
    return when {
        uid.isBlank() -> AppResult.Failure(AppError.ValidationFailed("uid"))
        name == null && avatarId == null -> AppResult.Failure(AppError.ValidationFailed("edit"))
        name != null && DisplayNameRules.validate(name) != null -> AppResult.Failure(
            AppError.ValidationFailed("display_name")
        )
        avatarId != null && avatarId.isBlank() -> AppResult.Failure(AppError.ValidationFailed("avatar_id"))
        else -> {
            val fields = buildList<Pair<String, Any>> {
                name?.let { add("display_name" to it) }
                avatarId?.let { add("avatar_id" to it) }
                add("updated_at" to Timestamp.ServerTimestamp)
            }
            val guard = name?.let {
                val next = DisplayNameRules.nextGuard(edit.guard, edit.todayIndex)
                RenameGuardDto(day = next.day, count = next.count.toLong(), updatedAt = Timestamp.ServerTimestamp)
            }
            AppResult.Success(ProfileEditWrite(fields, guard))
        }
    }
}
