package com.ahmetbozkan.fartmap.firebase.config

import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.observability.toAppError
import com.ahmetbozkan.fartmap.core.platform.RemoteConfig
import com.ahmetbozkan.fartmap.core.platform.RemoteConfigKey
import dev.gitlive.firebase.remoteconfig.FirebaseRemoteConfig
import dev.gitlive.firebase.remoteconfig.ValueSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * [RemoteConfig] on Firebase Remote Config (ADR-0024). [start] fetches once per app start (the SDK throttles to twelve
 * hours by itself); until a value arrives, or when one is missing or malformed, [get] serves the key's in-app default.
 */
internal class FirebaseRemoteConfigAdapter(
    private val config: FirebaseRemoteConfig,
    private val logger: Logger,
) : RemoteConfig {

    fun start(scope: CoroutineScope): Job = scope.launch {
        try {
            config.fetchAndActivate()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (
            @Suppress("TooGenericExceptionCaught") // platform SDK exceptions; logged, retried at the next start
            failure: Exception,
        ) {
            logger.warn(
                feature = FEATURE,
                operation = "fetch",
                event = "remote_config_fetch_failed",
                error = failure.toAppError(),
            )
        }
    }

    override fun <T : Any> get(key: RemoteConfigKey<T>): T {
        val value = config.getValue(key.name)
        if (value.getSource() != ValueSource.Remote) return key.default
        return parseRemoteValue(value.asString(), key.default) ?: key.default.also {
            logger.warn(
                feature = FEATURE,
                operation = "get",
                event = "remote_config_value_malformed",
                attributes = mapOf("key" to key.name),
            )
        }
    }

    private companion object {
        const val FEATURE = "remote_config"
    }
}

/** [raw] as the type of [default], or null when it isn't one. A blank string is malformed too. */
@Suppress("UNCHECKED_CAST") // each branch returns the type it just matched
internal fun <T : Any> parseRemoteValue(raw: String, default: T): T? = when (default) {
    is String -> raw.trim().ifEmpty { null }
    is Boolean -> raw.trim().lowercase().toBooleanStrictOrNull()
    is Long -> raw.trim().toLongOrNull()
    is Double -> raw.trim().toDoubleOrNull()
    else -> null
} as T?
