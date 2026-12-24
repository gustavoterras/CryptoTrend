package br.com.terras.app.dsm.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import br.com.terras.app.dsm.ui.component.RippleTextFieldSize.FILL
import br.com.terras.app.dsm.ui.component.RippleTextFieldSize.LARGE
import br.com.terras.app.dsm.ui.component.RippleTextFieldSize.MEDIUM
import br.com.terras.app.dsm.ui.component.RippleTextFieldSize.SMALL
import kotlinx.coroutines.delay

enum class RippleTextFieldSize {
    SMALL, MEDIUM, LARGE, FILL
}

enum class RippleTextFieldVariant {
    PRIMARY, OUTLINED, FILLED
}

@Composable
fun RippleTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    labelContent: (@Composable () -> Unit)? = null,
    placeholder: String? = null,
    placeholderContent: (@Composable () -> Unit)? = null,
    animatedHints: List<String> = emptyList(),
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    prefix: @Composable (() -> Unit)? = null,
    suffix: @Composable (() -> Unit)? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    isError: Boolean = false,
    errorMessage: String? = null,
    helperText: String? = null,
    helperColor: Color? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    shape: Shape = RoundedCornerShape(14.dp),
    textStyle: TextStyle? = null,
    size: RippleTextFieldSize = FILL,
    variant: RippleTextFieldVariant = RippleTextFieldVariant.OUTLINED,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default
) {
    val sizingModifier = modifier.then(Modifier.getRippleTextFieldSize(size))

    var hintIndex by remember { mutableIntStateOf(0) }
    var displayedHint by remember { mutableStateOf("") }

    LaunchedEffect(animatedHints, value) {
        if (animatedHints.isEmpty() || value.isNotEmpty()) {
            displayedHint = ""
            return@LaunchedEffect
        }
        while (true) {
            val targetHint = animatedHints[hintIndex % animatedHints.size]
            for (i in 1..targetHint.length) {
                if (value.isNotEmpty()) break
                displayedHint = targetHint.take(i)
                delay(42L)
            }
            delay(2000L)
            for (i in targetHint.length downTo 0) {
                if (value.isNotEmpty()) break
                displayedHint = targetHint.take(i)
                delay(22L)
            }
            delay(250L)
            hintIndex = (hintIndex + 1) % animatedHints.size
        }
    }

    val actualPlaceholder: (@Composable () -> Unit)? = when {
        placeholderContent != null -> placeholderContent
        value.isEmpty() && animatedHints.isNotEmpty() -> {
            {
                Text(
                    text = displayedHint.ifEmpty { placeholder ?: "" },
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                )
            }
        }
        placeholder != null -> {
            {
                Text(
                    text = placeholder,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                )
            }
        }
        else -> null
    }

    val actualLabel: (@Composable () -> Unit)? = labelContent ?: label?.let { { Text(it) } }

    val actualSupportingText: (@Composable () -> Unit)? = when {
        isError && !errorMessage.isNullOrBlank() -> {
            {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
        !helperText.isNullOrBlank() -> {
            {
                Text(
                    text = helperText,
                    style = MaterialTheme.typography.labelSmall,
                    color = helperColor ?: MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        else -> null
    }

    val colors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = when (variant) {
            RippleTextFieldVariant.PRIMARY -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)
            RippleTextFieldVariant.OUTLINED -> Color.Transparent
            RippleTextFieldVariant.FILLED -> MaterialTheme.colorScheme.tertiary
        },
        unfocusedContainerColor = when (variant) {
            RippleTextFieldVariant.PRIMARY -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.3f)
            RippleTextFieldVariant.OUTLINED -> Color.Transparent
            RippleTextFieldVariant.FILLED -> MaterialTheme.colorScheme.tertiary
        },
        disabledContainerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.12f),
        focusedBorderColor = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.scrim,
        unfocusedBorderColor = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
        disabledBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        errorBorderColor = MaterialTheme.colorScheme.error,
        focusedTextColor = MaterialTheme.colorScheme.surface,
        unfocusedTextColor = MaterialTheme.colorScheme.surface,
        disabledTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
        focusedLabelColor = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.scrim,
        unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        cursorColor = MaterialTheme.colorScheme.scrim
    )

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = sizingModifier,
        enabled = enabled,
        readOnly = readOnly,
        textStyle = textStyle ?: MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
        label = actualLabel,
        placeholder = actualPlaceholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        prefix = prefix,
        suffix = suffix,
        supportingText = actualSupportingText,
        isError = isError,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        shape = shape,
        colors = colors,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions
    )
}

private fun Modifier.getRippleTextFieldSize(size: RippleTextFieldSize): Modifier {
    return when (size) {
        SMALL -> wrapContentWidth()
        MEDIUM -> fillMaxWidth(0.5f)
        LARGE -> fillMaxWidth().padding(horizontal = 18.dp)
        FILL -> fillMaxWidth()
    }
}
