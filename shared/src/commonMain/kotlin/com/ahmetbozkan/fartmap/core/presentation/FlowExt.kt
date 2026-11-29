package com.ahmetbozkan.fartmap.core.presentation

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

/** Null until the first value: lets `combine` run before every source has spoken, with "not arrived yet" as null. */
fun <T : Any> Flow<T>.nullUntilFirst(): Flow<T?> = map<T, T?> { it }.onStart { emit(null) }
