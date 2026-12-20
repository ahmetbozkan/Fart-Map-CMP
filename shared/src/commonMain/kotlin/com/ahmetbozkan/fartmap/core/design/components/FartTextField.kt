package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.ahmetbozkan.fartmap.core.design.NumericFamily
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.component_counter
import com.ahmetbozkan.fartmap.resources.component_over_limit
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val FieldMinHeight = 52.dp

/**
 * The text input (`c-field`). With [maxLength] it shows a "n/max" counter; past it the field turns error and says how
 * to fix it (the limit is soft: typing isn't cut off, the caller blocks submit). [error] shows other errors.
 *
 * The cursor and selection live here, not in the caller's state: [value] usually comes back from a ViewModel a frame
 * later, and a String-only field would reset the cursor on that round trip. [value] is adopted only when it really
 * differs from what was typed (a restored draft, a cut at the limit). [minLines] sets the resting height.
 */
@Composable
fun FartTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    maxLength: Int? = null,
    error: String? = null,
    helper: String? = null,
    singleLine: Boolean = false,
    minLines: Int = 1,
    readOnly: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    val field = rememberFieldValue(value)
    val colors = MaterialTheme.colorScheme
    val over = ComponentMath.isOverLimit(value.length, maxLength)
    val message = when {
        over && maxLength != null -> stringResource(Res.string.component_over_limit, maxLength)
        else -> error ?: helper
    }
    val counterDescription = maxLength?.let {
        pluralStringResource(
            Res.plurals.component_counter,
            it,
            value.length,
            it
        )
    }
    OutlinedTextField(
        value = field.value,
        onValueChange = { next ->
            val changed = next.text != field.value.text
            field.value = next
            if (changed) onValueChange(next.text)
        },
        modifier = modifier.fillMaxWidth().heightIn(min = FieldMinHeight),
        label = label?.let { { Text(it) } },
        placeholder = placeholder?.let { { Text(it) } },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else minLines,
        readOnly = readOnly,
        visualTransformation = visualTransformation,
        isError = over || error != null,
        shape = MaterialTheme.shapes.medium,
        textStyle = MaterialTheme.typography.bodyLarge,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.surfaceContainerHigh,
            unfocusedContainerColor = colors.surfaceContainerHigh,
            errorContainerColor = colors.surfaceContainerHigh,
            focusedBorderColor = colors.primary,
            unfocusedBorderColor = colors.outline,
            unfocusedPlaceholderColor = colors.onSurfaceVariant,
            focusedPlaceholderColor = colors.onSurfaceVariant,
        ),
        supportingText = if (message != null || maxLength != null) {
            {
                SupportingRow(
                    message = message,
                    counter = maxLength?.let { "${value.length}/$it" },
                    counterDescription
                )
            }
        } else {
            null
        },
    )
}

/** The typed text with its cursor; [value] replaces it only when it really differs (see [FartTextField]). */
@Composable
private fun rememberFieldValue(value: String): MutableState<TextFieldValue> {
    val field = remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    LaunchedEffect(value) {
        if (value != field.value.text) field.value = TextFieldValue(value, TextRange(value.length))
    }
    return field
}

@Composable
private fun SupportingRow(message: String?, counter: String?, counterDescription: String?) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(text = message.orEmpty(), modifier = Modifier.weight(1f))
        if (counter != null) {
            Text(
                text = counter,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = NumericFamily),
                modifier = Modifier.semantics { if (counterDescription != null) contentDescription = counterDescription },
            )
        }
    }
}
