package com.ahmetbozkan.fartmap.catalog

import com.ahmetbozkan.fartmap.core.platform.CURRENT_TERMS_VERSION
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** The version an account stores must be the one printed on the public Terms page. JVM host only: it reads the page. */
class TermsVersionParityTest {

    private fun termsPage(): String =
        generateSequence(File(System.getProperty("user.dir") ?: ".").absoluteFile) { it.parentFile }
            .map { File(it, "backend/hosting/public/terms.html") }
            .first { it.isFile }
            .readText()

    @Test
    fun theAppAcceptsTheVersionOnThePage() {
        val onPage = Regex("""Version (\d+), in effect from""").findAll(termsPage()).map { it.groupValues[1].toInt() }
        assertEquals(listOf(CURRENT_TERMS_VERSION), onPage.toList())
    }
}
