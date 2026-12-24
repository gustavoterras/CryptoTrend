package br.com.terras.app.dsm.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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

val RippleButtonMinHeight = 48.dp

enum class RippleButtonSize {
    SMALL, MEDIUM, LARGE, FILL
}

enum class RippleButtonVariant {
    PRIMARY, SECONDARY, DESTRUCTIVE
}

@Composable
fun RippleButton(
    text: String,
    size: RippleButtonSize = LARGE,
    variant: RippleButtonVariant = RippleButtonVariant.PRIMARY,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    onClick: () -> Unit
) {
    val resolvedContainerColor = when (variant) {
        RippleButtonVariant.PRIMARY -> MaterialTheme.colorScheme.secondary
        RippleButtonVariant.SECONDARY -> MaterialTheme.colorScheme.secondaryContainer
        RippleButtonVariant.DESTRUCTIVE -> MaterialTheme.colorScheme.error
    }
    val resolvedContentColor = when (variant) {
        RippleButtonVariant.PRIMARY -> Color.White
        RippleButtonVariant.SECONDARY -> MaterialTheme.colorScheme.onSecondaryContainer
        RippleButtonVariant.DESTRUCTIVE -> Color.White
    }

    val finalModifier = modifier
        .then(Modifier.getRippleButtonSize(size))
        .defaultMinSize(minHeight = RippleButtonMinHeight)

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
            }
            if (text.isNotEmpty()) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (variant == RippleButtonVariant.SECONDARY) FontWeight.SemiBold else FontWeight.Bold,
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
        shape = CircleShape,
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
                RippleButton(text = "Destructive Fill", size = FILL, variant = RippleButtonVariant.DESTRUCTIVE) {}
                RippleButton(text = "Loading", size = FILL, isLoading = true) {}
            }
        }
    }
}