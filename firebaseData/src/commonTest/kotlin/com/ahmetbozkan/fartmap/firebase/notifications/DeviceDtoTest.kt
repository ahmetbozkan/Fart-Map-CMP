package com.ahmetbozkan.fartmap.firebase.notifications

import com.ahmetbozkan.fartmap.core.domain.notifications.DevicePlatform
import dev.gitlive.firebase.firestore.Timestamp
import kotlin.test.Test
import kotlin.test.assertEquals

class DeviceDtoTest {

    /** Must equal the `hasExactly` set of `match /devices/{deviceId}` in backend/firestore.rules. */
    @Test
    fun deviceFieldsAreExactlyTheRulesSet() {
        val descriptor = DeviceDto.serializer().descriptor

        assertEquals(
            setOf("fcm_token", "platform", "updated_at"),
            (0 until descriptor.elementsCount).map(descriptor::getElementName).toSet(),
        )
    }

    @Test
    fun aDeviceCarriesTheTokenThePlatformNameAndAServerTimestamp() {
        val android = DeviceDocs.device("t", DevicePlatform.ANDROID)

        assertEquals("t", android.fcmToken)
        assertEquals("ANDROID", android.platform)
        assertEquals(Timestamp.ServerTimestamp, android.updatedAt)
        assertEquals("IOS", DeviceDocs.device("t", DevicePlatform.IOS).platform)
    }
}
