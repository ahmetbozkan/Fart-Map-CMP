package com.ahmetbozkan.fartmap.firebase.rewards

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.coroutines.cancellation.CancellationException

/**
 * Tokens named by a fart this app run handed off. The server marks a token as used only after the fart has synced, so
 * until then (offline: for hours) a second fart could name the same token, and the server would refuse that fart. A
 * refused fart gives its tokens back. In memory only: after a restart the server's answer decides.
 */
class SpentUnlockTokens {
    private val spent = MutableStateFlow<Set<String>>(emptySet())
    val ids: StateFlow<Set<String>> = spent.asStateFlow()

    fun spend(tokenIds: Collection<String>) = spent.update { it + tokenIds }

    /** Runs the fart's [write]; when the server refuses it, [tokenIds] can be used again. The failure goes on. */
    suspend fun givingBackOnRefusal(tokenIds: Collection<String>, write: suspend () -> Unit) {
        var isRefused = true
        try {
            write()
            isRefused = false
        } catch (cancelled: CancellationException) {
            isRefused = false // signed out: the write may still have reached the server
            throw cancelled
        } finally {
            if (isRefused) spent.update { it - tokenIds.toSet() }
        }
    }
}
