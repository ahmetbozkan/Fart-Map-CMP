package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.platform.ContactHandoff
import com.ahmetbozkan.fartmap.core.platform.EmailDraft

class FakeContactHandoff : ContactHandoff {
    override val appVersion = "1.2"
    override val phoneType = "Pixel 9, Android 16"
    var hasMailApp = true
    val drafts = mutableListOf<EmailDraft>()
    val copied = mutableListOf<String>()

    override suspend fun compose(draft: EmailDraft): Boolean {
        if (hasMailApp) drafts += draft
        return hasMailApp
    }

    override fun copy(text: String) {
        copied += text
    }
}
