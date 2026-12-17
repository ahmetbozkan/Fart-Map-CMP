package com.ahmetbozkan.fartmap.core.domain.profile

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.StarterCosmetics
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.flow.Flow
import kotlin.random.Random

/** What the client sets when it creates `users/{uid}` (DataContracts.md §3.1, ADR-0025); counters are server-side. */
data class NewProfile(val displayName: String, val avatarId: String)

/**
 * What anyone signed in may read of someone's `users/{uid}` (DataContracts.md §3.1). [avatarId] is null when the doc
 * has none (never guessed).
 */
data class PublicProfile(
    val displayName: String,
    val avatarId: String? = null,
    /** Server-written supporter flag (fart-detail decision 15); absent or anything but true is false. */
    val isSupporter: Boolean = false,
    /** "Show who I follow" (ADR-0012, other-profiles decision 10): others may open the Following list only when true. */
    val followingListPublic: Boolean = false,
)

/** The write op of an avatar change, shared by the repository and the shell that surfaces its rejection. */
const val AVATAR_WRITE_OP = "profile.avatar"

/** The write op of the "Show who I follow" switch. */
const val FOLLOWING_LIST_WRITE_OP = "profile.following_list"

/** The public profile doc `users/{uid}` (implemented in `firebaseData`). */
interface ProfileRepository {
    /**
     * [uid]'s public profile, live and cache first. Null when there is no doc (or it is unreadable). Listener errors
     * are logged and retried with backoff, so the flow never ends while collected.
     */
    fun observePublicProfile(uid: String): Flow<PublicProfile?>

    /**
     * True when the doc exists (a pending local write counts); false only when the server confirms it doesn't.
     * A miss served from the local cache emits nothing, so a new device never re-creates an existing profile.
     */
    fun observeProfileExists(uid: String): Flow<Boolean>

    /** Creates the doc once, fire-and-forget through AppWriteScope; a rejection surfaces via PendingWriteMonitor. */
    fun createProfile(uid: String, profile: NewProfile): AppResult<Unit>

    /**
     * Sets the owner's `avatar_id`, fire-and-forget through AppWriteScope (op [AVATAR_WRITE_OP]); works offline. The
     * rules accept only a free, active avatar or an owned one; a rejection surfaces via PendingWriteMonitor and the
     * cache rolls back. A blank uid or id is a `ValidationFailed` and writes nothing.
     */
    fun updateAvatar(uid: String, avatarId: String): AppResult<Unit>

    /**
     * Saves the Edit profile sheet (edit-profile decision 5): online only, so it waits for the server (bounded) and
     * returns its verdict. One batch: the changed fields, plus the rename guard when the name changes (the rules allow
     * 3 renames a UTC day). `PermissionDenied` = the rules said no (the rename limit, or an avatar not allowed);
     * `Timeout` / `NetworkUnavailable` = no answer in time: the batch stays queued in the Firestore cache and may still
     * apply later (the listeners show it at once; a retry stamps the next guard count, so the two apply in order).
     * A blank uid or an edit that changes nothing is `ValidationFailed`.
     */
    suspend fun saveProfile(uid: String, edit: ProfileEdit): AppResult<Unit>

    /**
     * Turns the owner's "Show who I follow" on or off (ADR-0012, other-profiles decision 10), fire-and-forget through
     * AppWriteScope (op [FOLLOWING_LIST_WRITE_OP]); works offline. A blank uid is a `ValidationFailed`.
     */
    fun setFollowingListPublic(uid: String, public: Boolean): AppResult<Unit>

    /** The owner's rename guard (`users/{uid}/private/rename_guard`), live; null when there is none or it's unreadable. */
    fun observeRenameGuard(uid: String): Flow<RenameGuard?>

    /** True while the server's one-time "we picked a new name" notice is set on the owner's account (decision 7). */
    fun observeNameResetNotice(uid: String): Flow<Boolean>

    /** Clears that notice once shown; fire-and-forget through AppWriteScope. */
    fun clearNameResetNotice(uid: String): AppResult<Unit>
}

/**
 * An Edit profile save: a null field is unchanged. [guard] is the rename guard as last seen and [todayIndex] the
 * current UTC day index, so the next guard value can be stamped in the same batch as the rename.
 */
data class ProfileEdit(
    val displayName: String? = null,
    val avatarId: String? = null,
    val guard: RenameGuard? = null,
    val todayIndex: Long = 0,
)

/** How many renames happened on UTC day [day] (days since 1970-01-01). */
data class RenameGuard(val day: Long, val count: Int)

/** Why a typed display name can't be saved (edit-profile decision 2); the screen also adds BANNED and LIMIT. */
enum class NameProblem { TOO_SHORT, TOO_LONG, LINE_BREAK, BANNED, LIMIT }

/**
 * The rename rules shared with `backend/firestore.rules` (users: `nameChangeOk`, `validRenameGuard`): a trimmed name of
 * 3–24 characters counted in code points (an emoji is one), no control characters; at most 3 renames per UTC day.
 */
object DisplayNameRules {
    const val MIN_LENGTH = 3
    const val MAX_LENGTH = 24
    const val MAX_RENAMES_PER_DAY = 3
    private const val MS_PER_DAY = 86_400_000L
    private const val FIRST_PRINTABLE = ' '
    private const val DEL = '\u007F'

    /** Zero-width, line/paragraph separators and bidi controls: invisible tricks in a public name (rules mirror this). */
    private val HIDDEN = listOf('\u200B'..'\u200F', '\u2028'..'\u202E', '\u2066'..'\u2069')

    private fun Char.isHiddenOrControl(): Boolean = this < FIRST_PRINTABLE || this == DEL || HIDDEN.any { this in it }

    /** The UTC day index the rules compute from `request.time`. */
    fun dayIndex(epochMs: Long): Long = epochMs.floorDiv(MS_PER_DAY)

    /** Code points, so a surrogate-pair emoji counts once (as the rules' regex does). */
    fun length(name: String): Int {
        var count = 0
        var i = 0
        while (i < name.length) {
            i += if (name[i].isHighSurrogate() && i + 1 < name.length && name[i + 1].isLowSurrogate()) 2 else 1
            count++
        }
        return count
    }

    /** The problem with [raw] once trimmed, or null when it can be saved. */
    fun validate(raw: String): NameProblem? {
        val name = raw.trim()
        val length = length(name)
        return when {
            name.any { it.isHiddenOrControl() } -> NameProblem.LINE_BREAK
            length < MIN_LENGTH -> NameProblem.TOO_SHORT
            length > MAX_LENGTH -> NameProblem.TOO_LONG
            else -> null
        }
    }

    /** Renames still allowed on [todayIndex]. */
    fun renamesLeft(guard: RenameGuard?, todayIndex: Long): Int {
        val used = if (guard == null || guard.day != todayIndex) 0 else guard.count
        return (MAX_RENAMES_PER_DAY - used).coerceAtLeast(0)
    }

    /** The guard to stamp with a rename on [todayIndex]. */
    fun nextGuard(guard: RenameGuard?, todayIndex: Long): RenameGuard {
        val used = if (guard == null || guard.day != todayIndex) 0 else guard.count
        return RenameGuard(todayIndex, used + 1)
    }
}

/**
 * The free starter avatars every new profile picks from: the AVATAR items of [StarterCosmetics] (which mirrors
 * `backend/catalog/starter-catalog.json`, checked by StarterCatalogParityTest); the rules reject any other id
 * unless the user is entitled to it.
 */
object StarterAvatars {
    val ids: List<String> = StarterCosmetics.items.filter { it.type == CosmeticType.AVATAR }.map { it.id }

    fun pick(random: Random): String = ids[random.nextInt(ids.size)]
}

/** The rules' limit on `display_name` (backend/firestore.rules, users). */
const val MAX_DISPLAY_NAME_LENGTH = 50

/**
 * Generated funny display names: "<Adjective> <Noun> <10–99>" from curated lists inside the humor boundary
 * (ContentSafety.md: absurd, never aimed at a person or a body). Not unique; identity is the uid. Nothing in the name
 * comes from the user or the uid.
 */
object DisplayNameGenerator {
    internal val adjectives: List<String> = listOf(
        "Sneaky", "Mighty", "Silent", "Breezy", "Rumbling", "Noble", "Cosmic", "Fizzy", "Gusty", "Humble",
        "Jolly", "Legendary", "Mysterious", "Polite", "Rapid", "Sassy", "Thunderous", "Turbo", "Whispering",
        "Zesty", "Bubbly", "Dramatic", "Fearless", "Majestic",
    )

    internal val nouns: List<String> = listOf(
        "Bean", "Breeze", "Cloud", "Trumpet", "Tornado", "Whistle", "Bubble", "Captain", "Comet", "Duke",
        "Gust", "Hurricane", "Legend", "Maestro", "Ninja", "Rocket", "Squeaker", "Storm", "Tuba", "Wizard",
        "Zephyr", "Baron", "Balloon", "Thunder",
    )

    private const val MIN_SUFFIX = 10
    private const val MAX_SUFFIX_EXCLUSIVE = 100

    fun generate(random: Random): String {
        val adjective = adjectives[random.nextInt(adjectives.size)]
        val noun = nouns[random.nextInt(nouns.size)]
        val suffix = random.nextInt(MIN_SUFFIX, MAX_SUFFIX_EXCLUSIVE)
        return "$adjective $noun $suffix"
    }
}
