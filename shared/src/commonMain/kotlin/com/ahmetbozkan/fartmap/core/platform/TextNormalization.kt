package com.ahmetbozkan.fartmap.core.platform

/** Unicode NFKD (compatibility decomposition) of [text], as JavaScript's `normalize("NFKD")` on the server. */
expect fun compatibilityDecompose(text: String): String
