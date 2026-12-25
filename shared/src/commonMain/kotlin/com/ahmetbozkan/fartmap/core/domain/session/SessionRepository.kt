package com.ahmetbozkan.fartmap.core.domain.session

import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.flow.StateFlow

/** Who is using the app right now; drives the start destination (Architecture.md §7, ADR-0018). */
sealed interface SessionState {
    data object Loading : SessionState

    data object SignedOut : SessionState

    /** Signed in, but the 13+ age gate hasn't been passed yet (ContentSafety.md §5). */
    data class NeedsAgeBand(val kind: Kind) : SessionState

    /** An under-13 birth year was declared on this install; the app stays closed. */
    data object AgeBlocked : SessionState

    /**
     * Only ADULT or TEEN: an Active session always has a declared age band. [uid] travels with the state so consumers
     * never pair a new user with the previous user's Active state.
     */
    data class Active(val uid: String, val kind: Kind, val ageBand: AgeBand) : SessionState

    enum class Kind { ANONYMOUS, LINKED }
}

/** What the age gate decided for a declared birth year. */
enum class AgeGateOutcome { ADMITTED, BLOCKED }

/** How an interactive provider sign-in ended. Cancelling the sheet is not an error. */
enum class SignInOutcome { SIGNED_IN, CANCELLED }

/** How linking a provider to a guest session ended. Cancelling the sheet is not an error. */
enum class LinkOutcome { LINKED, CANCELLED }

/** The session source of truth (Firebase Auth + the owner-only account doc, ADR-0018/0025). */
interface SessionRepository {
    val session: StateFlow<SessionState>

    /** "Continue without account": starts an anonymous session. Online-only for the first sign-in. */
    suspend fun continueAnonymously(): AppResult<Unit>

    /**
     * "Continue with Google" from the signed-out auth entry (Apple is Phase 2). A new Google uid then needs the age
     * gate; an existing account goes straight to Active. Online-only, never queued.
     */
    suspend fun signInWithGoogle(): AppResult<SignInOutcome>

    /**
     * Links Google to the current guest session (ADR-0018 §3): same uid, so content, entitlements and settings stay,
     * and the session moves from `Active(ANONYMOUS)` to `Active(LINKED)` without leaving Active. `Conflict` when that
     * Google account already has its own Fart Map account; the guest session stays. Online-only, never queued.
     */
    suspend fun linkGoogle(): AppResult<LinkOutcome>

    /**
     * Passes the age gate with a self-declared [birthYear]. 13+ writes the age band (never the year) to the account
     * doc; under 13 signs out and closes the app on this install.
     * [acceptedTermsVersion] is the Terms version shown next to the button; null when no Terms were shown.
     */
    suspend fun declareBirthYear(birthYear: Int, acceptedTermsVersion: Int? = null): AppResult<AgeGateOutcome>

    suspend fun signOut(): AppResult<Unit>
}
