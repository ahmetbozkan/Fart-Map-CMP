package com.ahmetbozkan.fartmap.core.platform

import java.text.Normalizer

actual fun compatibilityDecompose(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFKD)
