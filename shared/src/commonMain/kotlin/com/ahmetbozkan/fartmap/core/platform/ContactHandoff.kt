package com.ahmetbozkan.fartmap.core.platform

/** The one public support address (settings-safety decision 3). Null until it exists. */
data class SupportContact(val email: String?) {
    init {
        require(email == null || '@' in email) { "The support contact must be an email address" }
    }

    companion object {
        /** The one place for it, on both platforms (`planning/OwnerTodo.md`). Never a personal address. */
        val Published = SupportContact(email = null)
    }
}

data class EmailDraft(val to: String, val subject: String, val body: String)

/** Handing a message over to the phone's own mail app. Never throws. */
interface ContactHandoff {
    /** As the store shows it, like "1.0". */
    val appVersion: String

    /** The phone's model and system version, like "Pixel 9, Android 16". Nothing that identifies one phone. */
    val phoneType: String

    /** Opens the mail app with [draft]; the user sends it or not. False when no app can write mails. */
    suspend fun compose(draft: EmailDraft): Boolean

    fun copy(text: String)
}

/** RFC 6068, with every reserved character percent-encoded. */
fun EmailDraft.toMailtoUri(): String {
    val address = to.encoded(keep = "@")
    return "mailto:$address?subject=${subject.encoded()}&body=${body.encoded()}"
}

private fun String.encoded(keep: String = ""): String = buildString {
    this@encoded.replace("\n", "\r\n").encodeToByteArray().forEach { byte ->
        val char = (byte.toInt() and BYTE_MASK).toChar()
        if (char in UNRESERVED || char in keep) {
            append(char)
        } else {
            append('%').append(char.code.toString(HEX).uppercase().padStart(2, '0'))
        }
    }
}

private const val BYTE_MASK = 0xFF
private const val HEX = 16
private val UNRESERVED = ('a'..'z') + ('A'..'Z') + ('0'..'9') + "-._~".toList()
