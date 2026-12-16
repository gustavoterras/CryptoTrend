package br.com.terras.app.dsm.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.component.RippleButtonSize.FILL
import br.com.terras.app.dsm.ui.component.RippleButtonSize.LARGE
import br.com.terras.app.dsm.ui.component.RippleButtonSize.MEDIUM
import br.com.terras.app.dsm.ui.component.RippleButtonSize.SMALL
import br.com.terras.app.dsm.ui.theme.DSMTheme

enum class RippleButtonSize {
    SMALL, MEDIUM, LARGE, FILL
}

enum class RippleButtonVariant {
    PRIMARY, SECONDARY
}

@Composable
fun RippleButton(
    text: String,
    size: RippleButtonSize = LARGE,
    variant: RippleButtonVariant = RippleButtonVariant.PRIMARY,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null,
    shape: Shape = CircleShape,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
    containerColor: Color? = null,
    contentColor: Color? = null,
    onClick: () -> Unit
) {
    val resolvedContainerColor = containerColor ?: when (variant) {
        RippleButtonVariant.PRIMARY -> MaterialTheme.colorScheme.secondary
        RippleButtonVariant.SECONDARY -> MaterialTheme.colorScheme.secondaryContainer
    }
    val resolvedContentColor = contentColor ?: when (variant) {
        RippleButtonVariant.PRIMARY -> Color.White
        RippleButtonVariant.SECONDARY -> MaterialTheme.colorScheme.onSecondaryContainer
    }

    val finalModifier = modifier
        .then(Modifier.getRippleButtonSize(size))

    val effectiveEnabled = enabled && !isLoading

    val buttonContent: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = resolvedContentColor
                )
                if (text.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(8.dp))
                }
            } else if (leadingIcon != null) {
                leadingIcon()
                if (text.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(8.dp))
                }
            }
            if (text.isNotEmpty()) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (variant == RippleButtonVariant.PRIMARY) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (effectiveEnabled) resolvedContentColor else resolvedContentColor.copy(alpha = 0.55f),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    Button(
        onClick = onClick,
        enabled = effectiveEnabled,
        shape = shape,
        contentPadding = contentPadding,
        colors = ButtonDefaults.buttonColors(
            containerColor = resolvedContainerColor,
            contentColor = resolvedContentColor,
            disabledContainerColor = resolvedContainerColor.copy(alpha = 0.38f),
            disabledContentColor = resolvedContentColor.copy(alpha = 0.55f)
        ),
        modifier = finalModifier
    ) {
        buttonContent()
    }
}

private fun Modifier.getRippleButtonSize(size: RippleButtonSize): Modifier {
    return when (size) {
        SMALL -> wrapContentWidth()
        MEDIUM -> fillMaxWidth(0.5f)
        LARGE -> fillMaxWidth().padding(horizontal = 20.dp)
        FILL -> fillMaxWidth()
    }
}

@ThemePreviews
@Composable
private fun RippleButtonPreview() {
    DSMTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(16.dp)
            ) {
                RippleButton(text = "Small", size = SMALL) {}
                RippleButton(text = "Medium", size = MEDIUM) {}
                RippleButton(text = "Primary Fill", size = FILL) {}
                RippleButton(text = "Secondary Fill", size = FILL, variant = RippleButtonVariant.SECONDARY) {}
                RippleButton(text = "Loading", size = FILL, isLoading = true) {}
            }
        }
    }
}