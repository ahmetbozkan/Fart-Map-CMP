package com.ahmetbozkan.fartmap.feature.logfart.presentation

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import com.ahmetbozkan.fartmap.core.design.components.FartTextField
import com.ahmetbozkan.fartmap.core.domain.moderation.BannedTermMatch
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.log_description_blocked
import com.ahmetbozkan.fartmap.resources.log_description_placeholder_1
import com.ahmetbozkan.fartmap.resources.log_description_placeholder_2
import com.ahmetbozkan.fartmap.resources.log_description_placeholder_3
import com.ahmetbozkan.fartmap.resources.log_description_placeholder_4
import com.ahmetbozkan.fartmap.resources.log_description_title
import org.jetbrains.compose.resources.stringResource

private val placeholders = listOf(
    Res.string.log_description_placeholder_1,
    Res.string.log_description_placeholder_2,
    Res.string.log_description_placeholder_3,
    Res.string.log_description_placeholder_4,
)

/** The story (log-sheet decision 9): 280 characters with a counter; a banned term is underlined with one error line. */
@Composable
internal fun StorySection(state: LogFartState, onChange: (String) -> Unit) {
    val title = stringResource(Res.string.log_description_title)
    val flagged = state.storyFlags.isNotEmpty()
    val underline = MaterialTheme.colorScheme.error
    val transformation = remember(state.storyFlags, underline) { FlaggedWords(state.storyFlags, underline) }
    SheetSection(title = title) {
        FartTextField(
            value = state.description,
            onValueChange = onChange,
            readOnly = !state.isEditable,
            minLines = STORY_MIN_LINES,
            placeholder = stringResource(placeholders[state.placeholderIndex.mod(placeholders.size)]),
            maxLength = DESCRIPTION_SOFT_MAX,
            error = if (flagged) stringResource(Res.string.log_description_blocked) else null,
            visualTransformation = transformation,
            modifier = Modifier.semantics { contentDescription = title },
        )
    }
}

/** Underlines each flagged range in [color]; the text itself is unchanged, so offsets map one to one. */
private class FlaggedWords(private val flags: List<BannedTermMatch>, private val color: Color) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        if (flags.isEmpty()) return TransformedText(text, OffsetMapping.Identity)
        val styled = buildAnnotatedString {
            append(text)
            flags.forEach { flag ->
                val start = flag.start.coerceIn(0, text.length)
                val end = flag.end.coerceIn(start, text.length)
                addStyle(SpanStyle(color = color, textDecoration = TextDecoration.Underline), start, end)
            }
        }
        return TransformedText(styled, OffsetMapping.Identity)
    }

    override fun equals(other: Any?): Boolean = other is FlaggedWords && other.flags == flags && other.color == color

    override fun hashCode(): Int = flags.hashCode() * HASH_PRIME + color.hashCode()
}

private const val HASH_PRIME = 31
private const val STORY_MIN_LINES = 2
