package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.domain.safety.BlockList
import com.ahmetbozkan.fartmap.core.domain.safety.ReportReason
import com.ahmetbozkan.fartmap.core.domain.safety.SafetyRepository
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformWhile

/**
 * Records report and block hand-offs; [result] is what the next one returns. The blocked-uid list is pushed by the
 * test with [emitBlocked] (nothing is emitted until then, like a listener waiting for its first snapshot);
 * [failBlocked] ends the flow as a failed listener does, and is the only way it ends (the
 * [SafetyRepository.observeBlockedUids] contract).
 */
class FakeSafetyRepository : SafetyRepository {
    val reports = mutableListOf<Pair<String, ReportReason>>()
    val blocks = mutableListOf<String>()

    /** (caller, unblocked) per unblock hand-off. */
    val unblocks = mutableListOf<Pair<String, String>>()
    var result: AppResult<Unit> = AppResult.Success(Unit)
    var observeCount = 0
        private set

    private sealed interface Signal {
        data class Listed(val list: BlockList) : Signal

        data object End : Signal
    }

    private val blocked = MutableSharedFlow<Signal>(replay = 1)

    override fun reportFart(uid: String, fartId: String, reason: ReportReason): AppResult<Unit> {
        reports += fartId to reason
        return result
    }

    /** (reported uid, reason) per user report. */
    val userReports = mutableListOf<Pair<String, ReportReason>>()

    override fun reportUser(uid: String, targetUid: String, reason: ReportReason): AppResult<Unit> {
        userReports += targetUid to reason
        return result
    }

    override fun blockUser(uid: String, blockedUid: String): AppResult<Unit> {
        blocks += blockedUid
        return result
    }

    override fun unblockUser(uid: String, blockedUid: String): AppResult<Unit> {
        unblocks += uid to blockedUid
        return result
    }

    override fun observeBlockedUids(uid: String): Flow<Set<String>> = observeBlockList(uid).map { it.uids.toSet() }

    override fun observeBlockList(uid: String): Flow<BlockList> {
        observeCount++
        return blocked.transformWhile { signal ->
            if (signal is Signal.Listed) emit(signal.list)
            signal is Signal.Listed
        }
    }

    /** The server's answer, newest block first. */
    suspend fun emitBlocked(vararg uids: String) = blocked.emit(Signal.Listed(BlockList(uids.toList())))

    /** Only the phone's copy: the server hasn't answered. */
    suspend fun emitCachedBlocked(vararg uids: String) =
        blocked.emit(Signal.Listed(BlockList(uids.toList(), fromCache = true)))

    /** [emitBlocked] for set-up outside a coroutine: the replay keeps it for the next subscriber. */
    fun startBlocked(vararg uids: String) {
        blocked.tryEmit(Signal.Listed(BlockList(uids.toList())))
    }

    suspend fun failBlocked() = blocked.emit(Signal.End)

    /** Drops the replayed value, so the next subscriber starts with nothing (a listener with no snapshot yet). */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun resetReplay() = blocked.resetReplayCache()
}
