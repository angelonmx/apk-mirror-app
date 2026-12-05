package com.angelonmx.apkmirror.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.angelonmx.apkmirror.app.R

@Composable
fun ScreenTitle(text: String) = Text(
    text, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.semantics { heading() }.padding(bottom = 8.dp),
)

/** One focusable item with one spoken sentence, drawn as a colored card. */
@Composable
fun A11yRow(spoken: String, actionLabel: String, onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.padding(vertical = 4.dp).fillMaxWidth().heightIn(min = 56.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClickLabel = actionLabel, onClick = onClick)
            .clearAndSetSemantics { contentDescription = spoken; role = Role.Button }
            .padding(14.dp),
        content = content,
    )
}

@Composable
fun BigButton(text: String, onClick: () -> Unit) =
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(text) }

/** Shows loading / error with a live region; calls [ok] with the value. */
@Composable
fun <T> LoadView(state: Load<T>, loadingText: String, onRetry: () -> Unit, onVerify: () -> Unit, ok: @Composable (T) -> Unit) {
    when (state) {
        Load.Idle -> {}
        Load.Loading -> Text(loadingText, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        is Load.Fail -> Column {
            Text(state.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
            Spacer(Modifier.height(8.dp))
            BigButton(stringResource(R.string.retry), onRetry)
            if (state.needsVerification) { Spacer(Modifier.height(8.dp)); BigButton(stringResource(R.string.verify_button), onVerify) }
        }
        is Load.Ok -> ok(state.value)
    }
}
