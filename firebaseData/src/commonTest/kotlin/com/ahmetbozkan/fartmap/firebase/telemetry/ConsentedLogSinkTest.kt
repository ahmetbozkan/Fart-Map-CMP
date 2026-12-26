package com.ahmetbozkan.fartmap.firebase.telemetry

import com.ahmetbozkan.fartmap.core.observability.LogRecord
import com.ahmetbozkan.fartmap.core.observability.LogSink
import com.ahmetbozkan.fartmap.core.observability.Severity
import kotlin.test.Test
import kotlin.test.assertEquals

/** PRIV-03: nothing recorded without a "yes" may reach Crashlytics, because it would be sent after a later one. */
class ConsentedLogSinkTest {
    private val received = mutableListOf<String>()
    private val switch = CollectionSwitch()
    private val sink = ConsentedLogSink(switch, LogSink { received += it.eventName })

    private fun emit(name: String) = sink.emit(
        LogRecord(
            eventName = name,
            severity = Severity.ERROR,
            feature = "test",
            operation = "test",
            errorCategory = null,
            correlationId = null,
            timestampMillis = 0,
            attributes = emptyMap(),
            throwable = null,
        )
    )

    @Test
    fun recordsPassOnlyWhileCollectionIsOn() {
        emit("before the answer")
        switch.isOn = true
        emit("after a yes")
        switch.isOn = false
        emit("after a no")

        assertEquals(listOf("after a yes"), received)
    }
}
