package com.ahmetbozkan.fartmap.core.platform

import android.app.Activity
import android.content.Context
import androidx.core.content.edit
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AgeRestrictedTreatment
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.gms.ads.rewarded.ServerSideVerificationOptions
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.FormError
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.seconds

/**
 * [RewardedAdProvider] on AdMob with Google's consent form (UMP). Consent, SDK start and loading all happen inside
 * [show], so nothing about ads runs for someone who never taps "Watch ad". Ads aren't preloaded for the same reason.
 * An ad request never carries a location or a keyword; the uid goes only into the reward callback options.
 */
internal class AdMobRewardedAdProvider(
    private val context: Context,
    private val adUnitId: String,
    private val activities: CurrentActivityTracker,
    private val logger: Logger,
) : RewardedAdProvider {

    override val isAvailable: Boolean = true

    private val running = Mutex()
    private var isStarted = false

    /** Per device, like the consent choice the UMP SDK keeps, so a sign-out doesn't clear it. */
    private val asked by lazy { context.getSharedPreferences("rewarded_ads", Context.MODE_PRIVATE) }

    private val consent: ConsentInformation by lazy { UserMessagingPlatform.getConsentInformation(context) }

    override suspend fun show(request: RewardedAdRequest): AppResult<RewardedAdResult> {
        if (!running.tryLock()) return AppResult.Failure(AppError.Conflict)
        return try {
            // The ad SDK and the consent form expect the main thread and call back there.
            withContext(Dispatchers.Main) { consentThenShow(request) }
        } finally {
            running.unlock()
        }
    }

    private suspend fun consentThenShow(request: RewardedAdRequest): AppResult<RewardedAdResult> {
        val activity = activities.activity ?: return failure("consent", "no_activity", AppError.Unknown)
        val consentError = askConsent(activity, request.underAge)
        return when {
            consent.canRequestAds() -> {
                start(request.underAge)
                loadThenShow(request)
            }
            consentError != null -> AppResult.Failure(consentError)
            else -> AppResult.Success(RewardedAdResult.NOT_ALLOWED)
        }
    }

    private suspend fun loadThenShow(request: RewardedAdRequest): AppResult<RewardedAdResult> =
        when (val loaded = load()) {
            is AppResult.Failure -> loaded
            is AppResult.Success -> {
                val ad = loaded.value
                // Asked again: the Activity may have been recreated while the form or the ad loaded.
                val host = activities.activity
                when {
                    ad == null -> AppResult.Success(RewardedAdResult.NO_AD)
                    host == null -> failure("show", "no_activity", AppError.Unknown)
                    else -> present(ad.rewarding(request), host)
                }
            }
        }

    /** Google passes both on to our reward callback, which issues the token. */
    private fun RewardedAd.rewarding(request: RewardedAdRequest): RewardedAd = apply {
        setServerSideVerificationOptions(
            ServerSideVerificationOptions.Builder().setUserId(request.uid).setCustomData(request.itemId).build(),
        )
    }

    /**
     * Refreshes the consent state and shows the form where it's required. A failure is returned, but an earlier choice
     * may still allow ads, so the caller looks at `canRequestAds()` first. Under-age users are never asked.
     */
    private suspend fun askConsent(activity: Activity, underAge: Boolean): AppError? {
        asked.edit { putBoolean(KEY_ASKED, true) }
        updateConsent(activity, underAge)?.let { return it }
        val formError = suspendCancellableCoroutine { continuation ->
            UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { continuation.resumeOnce(it) }
        }
        return formError?.let { consentFailed("consent_form", it) }
    }

    private suspend fun updateConsent(activity: Activity, underAge: Boolean): AppError? {
        val parameters = ConsentRequestParameters.Builder().setTagForUnderAgeOfConsent(underAge).build()
        var error: FormError? = null
        val finished = withTimeoutOrNull(TIMEOUT) {
            error = suspendCancellableCoroutine { continuation ->
                consent.requestConsentInfoUpdate(
                    activity,
                    parameters,
                    { continuation.resumeOnce(null) },
                    { continuation.resumeOnce(it) },
                )
            }
        }
        return when {
            finished == null -> failure("consent_update", "timeout", AppError.Timeout).error
            else -> error?.let { consentFailed("consent_update", it) }
        }
    }

    /**
     * The age setting is set before every request, because another account may have signed in. CHILD is Google's
     * replacement for the under-age-of-consent tag: no personalized ads, no advertising id, no third-party trackers.
     */
    private suspend fun start(underAge: Boolean) {
        MobileAds.setRequestConfiguration(
            RequestConfiguration.Builder()
                .setAgeRestrictedTreatment(
                    if (underAge) AgeRestrictedTreatment.CHILD else AgeRestrictedTreatment.UNSPECIFIED,
                )
                .build(),
        )
        if (isStarted) return
        withContext(Dispatchers.IO) { MobileAds.initialize(context) }
        isStarted = true
    }

    /** Null when Google has no ad to show, which is normal and not an error. */
    private suspend fun load(): AppResult<RewardedAd?> {
        val loaded = withTimeoutOrNull(TIMEOUT) {
            suspendCancellableCoroutine<Pair<RewardedAd?, LoadAdError?>> { continuation ->
                RewardedAd.load(
                    context,
                    adUnitId,
                    AdRequest.Builder().build(),
                    object : RewardedAdLoadCallback() {
                        override fun onAdLoaded(ad: RewardedAd) = continuation.resumeOnce(ad to null)

                        override fun onAdFailedToLoad(error: LoadAdError) = continuation.resumeOnce(null to error)
                    },
                )
            }
        } ?: return failure("load", "timeout", AppError.Timeout)
        val (ad, error) = loaded
        return when {
            error == null || isNoFill(error.code) -> AppResult.Success(ad)
            else -> failure("load", error.code.toString(), adLoadError(error.code))
        }
    }

    private suspend fun present(ad: RewardedAd, activity: Activity): AppResult<RewardedAdResult> {
        var earned = false
        val showError = suspendCancellableCoroutine<AdError?> { continuation ->
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() = continuation.resumeOnce(null)

                override fun onAdFailedToShowFullScreenContent(error: AdError) = continuation.resumeOnce(error)
            }
            ad.show(activity) { earned = true }
        }
        ad.fullScreenContentCallback = null
        return when {
            showError != null -> failure("show", showError.code.toString(), AppError.Unknown)
            earned -> AppResult.Success(RewardedAdResult.EARNED)
            else -> AppResult.Success(RewardedAdResult.DISMISSED)
        }
    }

    override suspend fun needsPrivacyOptions(underAge: Boolean): Boolean {
        // Never tapped "Watch ad": there is no choice to change, and Google isn't contacted (decision 6).
        if (!asked.getBoolean(KEY_ASKED, false)) return false
        return running.withLock {
            withContext(Dispatchers.Main) {
                activities.activity?.let { updateConsent(it, underAge) }
                consent.privacyOptionsRequirementStatus == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
            }
        }
    }

    override suspend fun showPrivacyOptions(): AppResult<Unit> = withContext(Dispatchers.Main) {
        val activity = activities.activity ?: return@withContext failure("consent", "no_activity", AppError.Unknown)
        val error = suspendCancellableCoroutine { continuation ->
            UserMessagingPlatform.showPrivacyOptionsForm(activity) { continuation.resumeOnce(it) }
        }
        if (error == null) AppResult.Success(Unit) else AppResult.Failure(consentFailed("privacy_options", error))
    }

    private fun consentFailed(operation: String, error: FormError): AppError =
        failure(operation, error.errorCode.toString(), consentError(error.errorCode)).error

    // Only the SDK's numeric code: its messages can name the ad unit or the device.
    private fun failure(operation: String, code: String, error: AppError): AppResult.Failure {
        logger.warn(
            feature = "rewarded_ads",
            operation = operation,
            event = "rewarded_ad_sdk_failed",
            error = error,
            attributes = mapOf("code" to code),
        )
        return AppResult.Failure(error)
    }

    private companion object {
        val TIMEOUT = 20.seconds
        const val KEY_ASKED = "consent_asked"
    }
}

/** The SDK may call back after the caller gave up (timeout, closed sheet), or twice; only the first answer counts. */
private fun <T> CancellableContinuation<T>.resumeOnce(value: T) {
    if (isActive) resume(value)
}

internal fun isNoFill(code: Int): Boolean =
    code == AdRequest.ERROR_CODE_NO_FILL || code == AdRequest.ERROR_CODE_MEDIATION_NO_FILL

internal fun adLoadError(code: Int): AppError =
    if (code == AdRequest.ERROR_CODE_NETWORK_ERROR) AppError.NetworkUnavailable else AppError.Unknown

internal fun consentError(code: Int): AppError = when (code) {
    FormError.ErrorCode.INTERNET_ERROR -> AppError.NetworkUnavailable
    FormError.ErrorCode.TIME_OUT -> AppError.Timeout
    else -> AppError.Unknown
}
