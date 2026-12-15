package com.ahmetbozkan.fartmap.firebase.firestore

private val SAFE_DOC_ID = Regex("^[A-Za-z0-9][A-Za-z0-9_-]{0,127}$")

/**
 * True when [id] is safe as one document path segment: no `/`, no `.`/`..`, no reserved `__…__`, at most 128 chars.
 * Firebase uids and auto ids pass. `document()` throws on a bad segment, so ids are checked before reaching it.
 */
internal fun isSafeDocId(id: String): Boolean = SAFE_DOC_ID.matches(id)
