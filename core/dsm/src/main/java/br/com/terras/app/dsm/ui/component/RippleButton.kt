package br.com.terras.app.dsm.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import br.com.terras.app.dsm.ui.annotation.ThemePreviews
import br.com.terras.app.dsm.ui.component.RippleButtonSize.LARGE
import br.com.terras.app.dsm.ui.component.RippleButtonSize.MEDIUM
import br.com.terras.app.dsm.ui.component.RippleButtonSize.SMALL
import br.com.terras.app.dsm.ui.theme.DSMTheme

enum class RippleButtonSize {
    SMALL, MEDIUM, LARGE
}

enum class RippleButtonVariant {
    PRIMARY, SECONDARY, OUTLINED
}

@Composable
fun RippleButton(
    text: String,
    size: RippleButtonSize = LARGE,
    variant: RippleButtonVariant = RippleButtonVariant.PRIMARY,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val containerColor = when (variant) {
        RippleButtonVariant.PRIMARY -> MaterialTheme.colorScheme.scrim
        RippleButtonVariant.SECONDARY -> MaterialTheme.colorScheme.secondaryContainer
        RippleButtonVariant.OUTLINED -> MaterialTheme.colorScheme.tertiary
    }
    val contentColor = when (variant) {
        RippleButtonVariant.PRIMARY -> Color.White
        RippleButtonVariant.SECONDARY -> MaterialTheme.colorScheme.onSecondaryContainer
        RippleButtonVariant.OUTLINED -> MaterialTheme.colorScheme.surface
    }

    val finalModifier = modifier.then(Modifier.getRippleButtonSize(size))

    if (variant == RippleButtonVariant.OUTLINED) {
        androidx.compose.material3.OutlinedButton(
            onClick = onClick,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                containerColor = containerColor,
                contentColor = contentColor
            ),
            modifier = finalModifier
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = contentColor
            )
        }
    } else {
        Button(
            onClick = onClick,
            colors = ButtonDefaults.buttonColors(containerColor = containerColor),
            modifier = finalModifier
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = contentColor
            )
        }
    }
}

@Composable
private fun Modifier.getRippleButtonSize(size: RippleButtonSize): Modifier {
    val config = LocalConfiguration.current
    return when (size) {
        SMALL -> wrapContentSize()
        MEDIUM -> width(config.screenWidthDp.dp / 2)
        LARGE -> fillMaxWidth().padding(horizontal = 20.dp)
    }
}

@ThemePreviews
@Composable
private fun PeopleActivityPreview() {
    DSMTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                RippleButton(text = "Click me", SMALL) {}
                RippleButton(text = "Click me", MEDIUM) {}
                RippleButton(text = "Click me") {}
            }
        }
    }
}