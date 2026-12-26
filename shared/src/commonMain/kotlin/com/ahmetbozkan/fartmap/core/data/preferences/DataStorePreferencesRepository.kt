package com.ahmetbozkan.fartmap.core.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesSerializer
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.ahmetbozkan.fartmap.core.domain.feed.FeedSegment
import com.ahmetbozkan.fartmap.core.domain.map.MapFilter
import com.ahmetbozkan.fartmap.core.domain.preferences.PreferencesRepository
import com.ahmetbozkan.fartmap.core.domain.preferences.TelemetryConsent
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.observability.toAppError
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import okio.FileSystem
import okio.IOException
import okio.Path.Companion.toPath

/**
 * DataStore-backed preferences (LocalData.md §5). One file per install; never secrets or others' coordinates.
 * Storage errors (disk full, corrupt file) are logged and turned into safe defaults or typed failures.
 */
@Suppress("TooManyFunctions") // a getter and a setter per preference
class DataStorePreferencesRepository(
    private val store: DataStore<Preferences>,
    private val logger: Logger,
) : PreferencesRepository {

    override suspend fun consumeFirstOpen(): Boolean = guarded("consume_first_open", fallback = false) {
        var first = false
        store.edit { prefs ->
            first = prefs[FIRST_OPEN_DONE] != true
            prefs[FIRST_OPEN_DONE] = true
        }
        first
    }

    override suspend fun lastVisibilityMode(): VisibilityMode? = guarded("read_visibility", fallback = null) {
        store.data.first()[LAST_VISIBILITY_MODE]?.let(VisibilityMode::fromWire)
    }

    override suspend fun setLastVisibilityMode(mode: VisibilityMode): AppResult<Unit> = write("write_visibility") {
        store.edit { it[LAST_VISIBILITY_MODE] = mode.wireName }
    }

    override suspend fun lastLogAtEpochMs(): Long? = guarded("read_last_log", fallback = null) {
        store.data.first()[LAST_LOG_AT_MS]
    }

    override suspend fun setLastLogAtEpochMs(epochMs: Long): AppResult<Unit> = write("write_last_log") {
        store.edit { it[LAST_LOG_AT_MS] = epochMs }
    }

    override suspend fun mapFilter(): MapFilter = guarded("read_map_filter", fallback = MapFilter.DEFAULT) {
        MapFilter.fromWire(store.data.first()[MAP_FILTER_LAST_SELECTED])
    }

    override suspend fun setMapFilter(filter: MapFilter): AppResult<Unit> = write("write_map_filter") {
        store.edit { it[MAP_FILTER_LAST_SELECTED] = filter.wireName }
    }

    override suspend fun feedSegment(): FeedSegment? = guarded("read_feed_segment", fallback = null) {
        FeedSegment.fromWire(store.data.first()[FEED_SEGMENT_LAST_SELECTED])
    }

    override suspend fun setFeedSegment(segment: FeedSegment): AppResult<Unit> = write("write_feed_segment") {
        store.edit { it[FEED_SEGMENT_LAST_SELECTED] = segment.wireName }
    }

    override suspend fun consumeAccountLinkNudge(): Boolean = guarded("consume_link_nudge", fallback = false) {
        var first = false
        store.edit { prefs ->
            first = prefs[ACCOUNT_LINK_NUDGE_SHOWN] != true
            prefs[ACCOUNT_LINK_NUDGE_SHOWN] = true
        }
        first
    }

    override suspend fun consumeFirstLogLine(): Boolean = guarded("consume_first_log_line", fallback = false) {
        var first = false
        store.edit { prefs ->
            first = prefs[FIRST_LOG_LINE_SHOWN] != true
            prefs[FIRST_LOG_LINE_SHOWN] = true
        }
        first
    }

    override suspend fun isStarterPackOfferDue(): Boolean = guarded("read_starter_offer", fallback = false) {
        store.data.first().starterOfferDue()
    }

    override suspend fun consumeStarterPackOffer(): Boolean = guarded("consume_starter_offer", fallback = false) {
        var due = false
        store.edit { prefs ->
            due = prefs.starterOfferDue()
            if (due) prefs[STARTER_PACK_OFFER_SHOWN] = true
        }
        due
    }

    private fun Preferences.starterOfferDue(): Boolean =
        this[FIRST_LOG_LINE_SHOWN] == true && this[STARTER_PACK_OFFER_SHOWN] != true

    override suspend fun consumeFirstMapVisit(): Boolean = guarded("consume_map_visit", fallback = false) {
        var first = false
        store.edit { prefs ->
            first = prefs[MAP_VISITED] != true
            prefs[MAP_VISITED] = true
        }
        first
    }

    override suspend fun isMapHintDue(): Boolean = guarded("read_map_hint", fallback = false) {
        store.data.first()[MAP_HINT_SHOWN] != true
    }

    override suspend fun setMapHintShown(): AppResult<Unit> = write("write_map_hint") {
        store.edit { it[MAP_HINT_SHOWN] = true }
    }

    override val playMarkerSounds: Flow<Boolean> = store.data
        .map { it[PLAY_MARKER_SOUNDS_ENABLED] != false }
        .catch { failure ->
            if (failure !is IOException) throw failure
            logFailure("read_marker_sounds", failure)
            emit(true)
        }

    override suspend fun setPlayMarkerSounds(enabled: Boolean): AppResult<Unit> = write("write_marker_sounds") {
        store.edit { it[PLAY_MARKER_SOUNDS_ENABLED] = enabled }
    }

    override val telemetryConsent: Flow<TelemetryConsent> = store.data
        .map { TelemetryConsent.fromWire(it[TELEMETRY_CONSENT]) }
        .catch { failure ->
            if (failure !is IOException) throw failure
            logFailure("read_telemetry_consent", failure)
            emit(TelemetryConsent.UNAVAILABLE)
        }

    override suspend fun setTelemetryConsent(granted: Boolean): AppResult<Unit> = write("write_telemetry_consent") {
        val value = if (granted) TelemetryConsent.GRANTED else TelemetryConsent.DENIED
        store.edit { it[TELEMETRY_CONSENT] = checkNotNull(value.wireName) }
    }

    override suspend fun clearUserScoped(): AppResult<Unit> = write("clear_user_scoped") {
        store.edit { prefs -> USER_SCOPED_KEYS.forEach { prefs.remove(it) } }
    }

    // A storage error reads as "not blocked": the age gate still runs for every new session, while a false "blocked"
    // would lock every user out on a disk error.
    override val ageGateBlocked: Flow<Boolean> = store.data
        .map { it[AGE_GATE_BLOCKED] == true }
        .catch { failure ->
            if (failure !is IOException) throw failure
            logFailure("read_age_gate", failure)
            emit(false)
        }

    // A storage error asks: a false "already asked" would block for good on a disk error.
    override suspend fun consumeAgeQuestion(): Boolean = guarded("consume_age_question", fallback = true) {
        var first = false
        store.edit { prefs ->
            first = prefs[AGE_QUESTION_ASKED] != true
            prefs[AGE_QUESTION_ASKED] = true
        }
        first
    }

    override suspend fun blockAgeGate(): AppResult<Unit> = write("block_age_gate") {
        store.edit { it[AGE_GATE_BLOCKED] = true }
    }

    private suspend fun write(operation: String, block: suspend () -> Unit): AppResult<Unit> = try {
        block()
        AppResult.Success(Unit)
    } catch (failure: IOException) {
        AppResult.Failure(logFailure(operation, failure))
    }

    // DataStore reports disk and corruption problems as IOException (CorruptionException extends it).
    private suspend fun <T> guarded(operation: String, fallback: T, block: suspend () -> T): T = try {
        block()
    } catch (failure: IOException) {
        logFailure(operation, failure)
        fallback
    }

    private fun logFailure(operation: String, failure: IOException): AppError {
        val error = failure.toAppError()
        logger.error(
            feature = "preferences",
            operation = operation,
            event = "preferences_failed",
            error = error,
            throwable = failure
        )
        return error
    }

    companion object {
        const val FILE_NAME = "fartmap.preferences_pb"

        // Device-scoped: survives sign-out.
        private val FIRST_OPEN_DONE = booleanPreferencesKey("first_open_done")
        private val AGE_GATE_BLOCKED = booleanPreferencesKey("age_gate_blocked")
        private val AGE_QUESTION_ASKED = booleanPreferencesKey("age_question_asked")
        private val MAP_VISITED = booleanPreferencesKey("map_visited")
        private val MAP_HINT_SHOWN = booleanPreferencesKey("map_hint_shown")
        private val MAP_FILTER_LAST_SELECTED = stringPreferencesKey("map_filter_last_selected")
        private val FEED_SEGMENT_LAST_SELECTED = stringPreferencesKey("feed_segment_last_selected")
        private val PLAY_MARKER_SOUNDS_ENABLED = booleanPreferencesKey("play_marker_sounds_enabled")
        private val TELEMETRY_CONSENT = stringPreferencesKey("telemetry_consent")

        /** The unconfirmed-wipe mark, read and written by `DataStoreLocalResetMarker` (STORY-01-07-01). */
        internal val LOCAL_RESET_PENDING = booleanPreferencesKey("local_reset_pending")

        /** Spent by `DataStoreNotificationPromptMarker`; device-scoped, as the OS permission belongs to the install. */
        internal val NOTIFICATION_PERMISSION_PROMPTED = booleanPreferencesKey("notification_permission_prompted")

        /** Device-scoped: the token belongs to the install. Read and written by `DataStorePushDeviceIdStore`. */
        internal val PUSH_TOKEN_ROTATION_PENDING = booleanPreferencesKey("push_token_rotation_pending")

        /** Created by `DataStorePushDeviceIdStore`; user-scoped, so two accounts never share a device id. */
        internal val PUSH_DEVICE_ID = stringPreferencesKey("push_device_id")

        // User-scoped: wiped on sign-out. Every new user key must be added to USER_SCOPED_KEYS.
        private val LAST_VISIBILITY_MODE = stringPreferencesKey("last_visibility_mode")

        /** The Log Fart draft, read and written by `DataStoreLogDraftRepository` (STORY-01-04-04). */
        internal val LOG_DRAFT = stringPreferencesKey("log_draft")
        private val ACCOUNT_LINK_NUDGE_SHOWN = booleanPreferencesKey("account_link_nudge_shown_at")

        /** The last handed-off log, kept until the next one (`DataStoreLogDraftRepository`, logged-confirmation 5). */
        internal val LOG_SENT_COPY = stringPreferencesKey("log_sent_copy")

        /** Set once the confirmation card has shown its first-log line (logged-confirmation decision 3). */
        private val FIRST_LOG_LINE_SHOWN = booleanPreferencesKey("first_log_line_shown")

        /** Set as the starter pack sheet appears, once per user (`starter-pack.md` decision 6). */
        private val STARTER_PACK_OFFER_SHOWN = booleanPreferencesKey("starter_pack_offer_shown")

        /** The log sheet's cooldown clock (ADR-0033). */
        private val LAST_LOG_AT_MS = longPreferencesKey("last_log_at_ms")
        private val USER_SCOPED_KEYS: List<Preferences.Key<*>> =
            listOf(
                LAST_VISIBILITY_MODE,
                FEED_SEGMENT_LAST_SELECTED,
                LOG_DRAFT,
                LOG_SENT_COPY,
                ACCOUNT_LINK_NUDGE_SHOWN,
                FIRST_LOG_LINE_SHOWN,
                STARTER_PACK_OFFER_SHOWN,
                PUSH_DEVICE_ID,
                LAST_LOG_AT_MS,
            )

        /**
         * Creates the store at [path] (an absolute file path from the platform module). Create once per process.
         * Okio storage on every platform: it is what iOS uses anyway, and its atomic move also works on Windows JVM
         * hosts, where the default JVM file storage cannot replace an existing file.
         */
        fun createStore(path: String): DataStore<Preferences> = PreferenceDataStoreFactory.create(
            storage = OkioStorage(FileSystem.SYSTEM, PreferencesSerializer) { path.toPath() },
        )
    }
}
