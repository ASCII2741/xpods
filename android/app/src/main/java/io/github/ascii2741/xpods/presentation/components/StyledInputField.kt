package io.github.ascii2741.xpods.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.presentation.XpodsIcons
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.presentation.theme.XpodsShapes


@Composable
fun StyledInputField(
    inputState: TextFieldState,
    focusRequester: FocusRequester,
    placeholder: String = "",
    singleLine: Boolean = true
) {
    val colors = Xpods.colors
    val shape = XpodsShapes.input
    val textStyle = Xpods.type.body.copy(color = colors.text)
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val showClear = singleLine && inputState.text.isNotEmpty()

    BasicTextField(
        state = inputState,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester),
        textStyle = textStyle,
        lineLimits = if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.Default,
        interactionSource = interactionSource,
        cursorBrush = SolidColor(colors.accentStart),
        decorator = { innerTextField ->
            Row(
                modifier = Modifier
                    .drawBehind {
                        // Focus halo: the field's own shape grown by 4dp, behind the opaque fill.
                        if (focused) {
                            val halo = 4.dp.toPx()
                            translate(-halo, -halo) {
                                drawOutline(
                                    shape.createOutline(
                                        Size(size.width + 2 * halo, size.height + 2 * halo),
                                        layoutDirection,
                                        this
                                    ),
                                    colors.accentStart.copy(alpha = 0.12f)
                                )
                            }
                        }
                    }
                    .heightIn(min = if (singleLine) 56.dp else 120.dp)
                    .background(colors.backgroundDeep, shape)
                    .border(1.5.dp, if (focused) colors.accentStart else colors.outline, shape)
                    .padding(start = 16.dp, end = if (showClear) 4.dp else 16.dp),
                verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 16.dp)
                ) {
                    if (inputState.text.isEmpty()) {
                        Text(text = placeholder, style = textStyle, color = colors.textTertiary)
                    }
                    innerTextField()
                }
                if (showClear) {
                    Box(
                        modifier = Modifier
                            .size(XpodsDimens.touchTarget)
                            .clip(XpodsShapes.control)
                            .clickable(role = Role.Button) { inputState.clearText() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = XpodsIcons.Clear,
                            contentDescription = stringResource(R.string.live_translation_clear),
                            modifier = Modifier.size(20.dp),
                            tint = colors.textTertiary
                        )
                    }
                }
            }
        }
    )
}
