package com.ahmetbozkan.fartmap.core.platform

/** The public pages a subscription needs. Null until the page is published. */
data class LegalLinks(val termsUrl: String?, val privacyUrl: String?) {
    init {
        require(listOfNotNull(termsUrl, privacyUrl).all { it.startsWith("https://") }) { "Legal links must be https" }
    }

    val isComplete: Boolean get() = termsUrl != null && privacyUrl != null

    companion object {
        /** The one place for both addresses, on both platforms (`planning/OwnerTodo.md`). */
        val Published = LegalLinks(termsUrl = null, privacyUrl = null)
    }
}

/**
 * Whether this build may sell all-access (`20-store/screens/paywall.md` decision 5): prod only with both legal pages,
 * dev always, so the paywall can be tested before they exist.
 */
class AllAccessOffer(environment: AppEnvironment, val links: LegalLinks) {
    val isOffered: Boolean = environment == AppEnvironment.DEV || links.isComplete
}
