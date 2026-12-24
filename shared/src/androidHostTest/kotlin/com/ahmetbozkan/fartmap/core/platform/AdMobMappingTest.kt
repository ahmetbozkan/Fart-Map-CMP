package com.ahmetbozkan.fartmap.core.platform

import com.ahmetbozkan.fartmap.core.observability.AppError
import com.google.android.gms.ads.AdRequest
import com.google.android.ump.FormError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AdMobMappingTest {
    @Test
    fun noFillIsNormalNotAnError() {
        assertTrue(isNoFill(AdRequest.ERROR_CODE_NO_FILL))
        assertTrue(isNoFill(AdRequest.ERROR_CODE_MEDIATION_NO_FILL))
        assertFalse(isNoFill(AdRequest.ERROR_CODE_INVALID_REQUEST))
    }

    @Test
    fun sdkErrorsMapToTypedErrors() {
        assertEquals(AppError.NetworkUnavailable, adLoadError(AdRequest.ERROR_CODE_NETWORK_ERROR))
        assertEquals(AppError.Unknown, adLoadError(AdRequest.ERROR_CODE_INVALID_REQUEST))
        assertEquals(AppError.NetworkUnavailable, consentError(FormError.ErrorCode.INTERNET_ERROR))
        assertEquals(AppError.Timeout, consentError(FormError.ErrorCode.TIME_OUT))
        assertEquals(AppError.Unknown, consentError(FormError.ErrorCode.INVALID_OPERATION))
    }
}
