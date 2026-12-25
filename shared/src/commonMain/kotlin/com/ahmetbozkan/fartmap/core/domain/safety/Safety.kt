package com.ahmetbozkan.fartmap.core.domain.safety

import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.flow.Flow

/**
 * Why a user reports content (MOD-01; codes in DataContracts §3.12). [wireName] is the stored `reason_code` that
 * moderation reads; derived from the policy lines in `ContentSafety.md` §5–§6.
 */
enum class ReportReason(val wireName: String) {
    /** Harassment, threats or hate aimed at a person. */
    HARASSMENT("HARASSMENT"),

    /** Doxxing: someone's private information or location. */
    PRIVATE_INFO("PRIVATE_INFO"),

    /** Puts a minor at risk; reviewed first. */
    MINOR_SAFETY("MINOR_SAFETY"),

    SEXUAL("SEXUAL"),
    ILLEGAL("ILLEGAL"),
    SPAM("SPAM"),
    OTHER("OTHER"),
}

/**
 * The people a user blocked, newest block first. [fromCache]: only the phone's copy so far, so an empty [uids] doesn't
 * prove that nobody is blocked.
 */
data class BlockList(val uids: List<String>, val fromCache: Boolean = false)

/**
 * Report and block (MOD-01, PRIV-01). Writes go through the app write scope and are never awaited, so both work
 * offline; a server refusal (a repeated report, for one) is logged by the write scope, never shown.
 */
interface SafetyRepository {
    /** Files the caller's report of [fartId]; one per user per fart (the rules refuse a second). */
    fun reportFart(uid: String, fartId: String, reason: ReportReason): AppResult<Unit>

    /**
     * Files the caller's report of the person [targetUid] (their profile: name or avatar; other-profiles decision 11).
     * One per user per person; it only reaches the moderation queue (no automation, backend decision 19).
     */
    fun reportUser(uid: String, targetUid: String, reason: ReportReason): AppResult<Unit>

    /** Blocks [blockedUid] for the caller. The blocked user is never told. */
    fun blockUser(uid: String, blockedUid: String): AppResult<Unit>

    /**
     * Removes the caller's block of [blockedUid] (PRIV-01, Settings → Blocked people); never awaited, works offline.
     * The unblocked user is never told. A block they hold on the caller still stands.
     */
    fun unblockUser(uid: String, blockedUid: String): AppResult<Unit>

    /**
     * The users [uid] has blocked, live (from the local cache first).
     *
     * Contract: while the listener works the flow never completes. It ends (normally, without an exception) only after
     * a failed read, which is logged. The map keeps the last set it saw; the blocked-people list shows an error.
     */
    fun observeBlockedUids(uid: String): Flow<Set<String>>

    /**
     * [observeBlockedUids] for the blocked-people list: in order, and saying whether the server has answered. Same
     * contract: it ends only after a failed read.
     */
    fun observeBlockList(uid: String): Flow<BlockList>
}
