package io.github.ascii2741.xpods.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsTheme
import io.github.ascii2741.xpods.presentation.theme.xpodsCard

@Composable
fun StyledList(
    modifier: Modifier = Modifier,
    title: String? = null,
    description: String? = null,
    content: @Composable StyledListScope.() -> Unit
) {
    val scope = StyledListScope()
    scope.content()

    Column(modifier = modifier) {
        title?.let { StyledListTitle(it) }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .xpodsCard()
                .padding(vertical = 4.dp)
        ) {
            scope.items.forEachIndexed { index, item ->
                item(index, scope.items.size)
            }
        }
        description?.let {
            Text(
                text = it,
                style = Xpods.type.description,
                color = Xpods.colors.textTertiary,
                modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp)
            )
        }
    }
}

/** Section header above a card: overline style in upper case, announced as a heading. */
@Composable
internal fun StyledListTitle(text: String) {
    Text(
        text = text.uppercase(LocalConfiguration.current.locales[0]),
        style = Xpods.type.overline,
        color = Xpods.colors.textTertiary,
        modifier = Modifier
            .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp)
            .semantics { heading() }
    )
}

class StyledListScope {
    internal val items =
        mutableListOf<@Composable (Int, Int) -> Unit>()

    fun item(
        content: @Composable (index: Int, count: Int) -> Unit
    ) {
        items += content
    }
}

@Preview(showBackground = true, uiMode = UI_MODE_NIGHT_YES)
@Composable
fun StyledListDemo() {
    XpodsTheme {
        Column(
            modifier = Modifier
                .background(Xpods.colors.background)
                .padding(16.dp)
        ) {
            StyledList(
                title = "hello",
                description = "Description under the card."
            ) {
                for (i in 0..2) {
                    StyledListItem(
                        name = i.toString(),
                        onClick = {}
                    )
                }
                StyledListItem(name = "Value", description = "Noise control", onClick = {})
                StyledListItem(name = "Selected", selected = true, onClick = {})
                val checked = remember { mutableStateOf(false) }
                StyledToggle(
                    label = "Test",
                    description = "Lorem ipsum dolor sit amet, consectetur adipiscing elit mollit anim id est laborum.",
                    checked = checked.value,
                    onCheckedChange = { checked.value = it },
                )
            }
        }
    }
}
