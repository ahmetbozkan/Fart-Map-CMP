package com.ahmetbozkan.fartmap.core.domain.session

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How far deleting the account has come, for the screens outside the one that started it. In memory only: a killed app
 * forgets it.
 *
 * [Stage.STARTED] stays after a deletion that broke off. The server may have removed the profile by then, which looks
 * like an account that never passed the age gate, so the root asks this before it shows that gate.
 */
class DeletionProgress {
    enum class Stage { NONE, STARTED, DONE }

    private val mutableStage = MutableStateFlow(Stage.NONE)
    val stage: StateFlow<Stage> = mutableStage.asStateFlow()

    val isStarted: Boolean get() = stage.value != Stage.NONE

    fun start() {
        mutableStage.value = Stage.STARTED
    }

    fun finish() {
        mutableStage.value = Stage.DONE
    }

    /** The session ended: the next account has nothing to finish. A [Stage.DONE] stays for the goodbye note. */
    fun forgetUnfinished() {
        mutableStage.compareAndSet(expect = Stage.STARTED, update = Stage.NONE)
    }

    /** True for the one caller that gets to say goodbye. */
    fun takeDone(): Boolean = mutableStage.compareAndSet(expect = Stage.DONE, update = Stage.NONE)
}
