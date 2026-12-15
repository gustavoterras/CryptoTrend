package br.com.terras.app.dsm.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.terras.app.dsm.ui.component.RippleTextFieldSize.LARGE
import br.com.terras.app.dsm.ui.component.RippleTextFieldSize.MEDIUM
import br.com.terras.app.dsm.ui.component.RippleTextFieldSize.SMALL
import kotlinx.coroutines.delay

enum class RippleTextFieldSize {
    SMALL, MEDIUM, LARGE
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
    placeholder: String? = null,
    animatedHints: List<String> = emptyList(),
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    errorMessage: String? = null,
    helperText: String? = null,
    singleLine: Boolean = true,
    size: RippleTextFieldSize = LARGE,
    variant: RippleTextFieldVariant = RippleTextFieldVariant.OUTLINED,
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
        value.isEmpty() && animatedHints.isNotEmpty() -> {
            { Text(displayedHint.ifEmpty { placeholder ?: "" }, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)) }
        }
        placeholder != null -> {
            { Text(placeholder, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)) }
        }
        else -> null
    }

    val colors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = when (variant) {
            RippleTextFieldVariant.PRIMARY -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)
            RippleTextFieldVariant.OUTLINED -> MaterialTheme.colorScheme.primary
            RippleTextFieldVariant.FILLED -> MaterialTheme.colorScheme.tertiary
        },
        unfocusedContainerColor = when (variant) {
            RippleTextFieldVariant.PRIMARY -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.3f)
            RippleTextFieldVariant.OUTLINED -> MaterialTheme.colorScheme.primary
            RippleTextFieldVariant.FILLED -> MaterialTheme.colorScheme.tertiary
        },
        disabledContainerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.1f),
        focusedBorderColor = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.scrim,
        unfocusedBorderColor = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
        errorBorderColor = MaterialTheme.colorScheme.error,
        focusedTextColor = MaterialTheme.colorScheme.surface,
        unfocusedTextColor = MaterialTheme.colorScheme.surface,
        focusedLabelColor = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.scrim,
        unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Column(modifier = sizingModifier) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            enabled = true,
            readOnly = false,
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            label = label?.let { { Text(it) } },
            placeholder = actualPlaceholder,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            isError = isError,
            singleLine = singleLine,
            shape = RoundedCornerShape(12.dp),
            colors = colors,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions
        )

        if (isError && !errorMessage.isNullOrBlank()) {
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 12.dp, top = 4.dp)
            )
        } else if (!helperText.isNullOrBlank()) {
            Text(
                text = helperText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, top = 4.dp)
            )
        }
    }
}

@Composable
private fun Modifier.getRippleTextFieldSize(size: RippleTextFieldSize): Modifier {
    val config = LocalConfiguration.current
    return when (size) {
        SMALL -> wrapContentSize()
        MEDIUM -> width(config.screenWidthDp.dp / 2)
        LARGE -> fillMaxWidth().padding(horizontal = 18.dp)
    }
}
