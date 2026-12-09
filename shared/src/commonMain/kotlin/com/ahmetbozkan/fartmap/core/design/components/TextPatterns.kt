package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.runtime.Composable
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.text_list_pair
import com.ahmetbozkan.fartmap.resources.text_with_state
import org.jetbrains.compose.resources.stringResource

// Translatable sentence patterns (planning/architecture/Localization.md, rule 3): never glue translated words with
// templates in code; word order and punctuation differ by language.

/** "[text], [state]" for screen readers, e.g. "Alien avatar, locked", through a translatable pattern. */
@Composable
fun withState(text: String, state: String?): String =
    if (state.isNullOrEmpty()) text else stringResource(Res.string.text_with_state, text, state)

/** [items] joined with the language's list separator ("A, B, C"); empty for an empty list. */
@Composable
fun localizedList(items: List<String>): String {
    var joined = items.firstOrNull() ?: return ""
    for (index in 1 until items.size) {
        joined = stringResource(Res.string.text_list_pair, joined, items[index])
    }
    return joined
}
