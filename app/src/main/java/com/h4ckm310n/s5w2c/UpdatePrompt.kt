package com.h4ckm310n.s5w2c

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.Html
import android.util.TypedValue
import android.widget.TextView
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

@Composable
internal fun UpdatePrompt(state: UpdateCheck) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var resumed by remember(lifecycle) {
        mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    if (!resumed) return

    val context = LocalContext.current
    when (state) {
        is UpdateCheck.Available -> AlertDialog(
            onDismissRequest = AppUpdates::dismiss,
            title = { Text(stringResource(R.string.update_available, state.version)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.update_installed_version, BuildConfig.VERSION_NAME),
                        style = MaterialTheme.typography.bodySmall
                    )
                    ReleaseNotesText(
                        notes = state.notes,
                        modifier = Modifier.weight(1f, fill = false)
                            .heightIn(max = 260.dp).verticalScroll(rememberScrollState())
                    )
                    if (state.apkUrl != null) {
                        TextButton(onClick = { context.openProjectLink(state.releaseUrl) }) {
                            Text(stringResource(R.string.update_release_page))
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (context.openProjectLink(state.apkUrl ?: state.releaseUrl)) AppUpdates.dismiss()
                }) {
                    Text(stringResource(if (state.apkUrl != null) R.string.update_download else R.string.update_release_page))
                }
            },
            dismissButton = {
                TextButton(onClick = AppUpdates::dismiss) { Text(stringResource(R.string.update_later)) }
            }
        )
        UpdateCheck.UpToDate, UpdateCheck.NoRelease, UpdateCheck.Failed -> AlertDialog(
            onDismissRequest = AppUpdates::dismiss,
            title = { Text(stringResource(R.string.update_check)) },
            text = {
                val message = when (state) {
                    UpdateCheck.UpToDate -> R.string.update_up_to_date
                    UpdateCheck.NoRelease -> R.string.update_channel_empty
                    else -> R.string.update_check_failed
                }
                Text(stringResource(message))
            },
            confirmButton = {
                TextButton(onClick = AppUpdates::dismiss) { Text(stringResource(R.string.update_close)) }
            }
        )
        UpdateCheck.Idle, UpdateCheck.Checking -> Unit
    }
}

@Composable
private fun ReleaseNotesText(notes: ReleaseNotes, modifier: Modifier) {
    when {
        notes.body.isBlank() -> Text(stringResource(R.string.update_no_notes), modifier = modifier)
        notes.isHtml -> {
            val text = remember(notes.body) {
                val formatted = Html.fromHtml(notes.body, Html.FROM_HTML_SEPARATOR_LINE_BREAK_LIST_ITEM)
                formatted.subSequence(0, formatted.indexOfLast { !it.isWhitespace() } + 1)
            }
            val color = LocalContentColor.current.toArgb()
            val fontSize = LocalTextStyle.current.fontSize.value
            AndroidView(
                factory = { TextView(it).apply { includeFontPadding = false } },
                modifier = modifier,
                update = { view ->
                    view.text = text
                    view.setTextColor(color)
                    view.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSize)
                }
            )
        }
        else -> Text(
            text = remember(notes.body) { formatReleaseNotes(notes.body) },
            modifier = modifier
        )
    }
}

private val noteHeading = Regex("""^#{1,6}\s+(.+)$""")
private val noteBold = Regex("""\*\*(.+?)\*\*""")

private fun formatReleaseNotes(notes: String) = buildAnnotatedString {
    notes.lineSequence().forEachIndexed { index, line ->
        if (index > 0) append('\n')
        val heading = noteHeading.matchEntire(line)
        if (heading != null) {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(heading.groupValues[1]) }
        } else {
            val text = if (line.startsWith("- ") || line.startsWith("* ")) "• ${line.drop(2)}" else line
            var start = 0
            noteBold.findAll(text).forEach { bold ->
                append(text.substring(start, bold.range.first))
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(bold.groupValues[1]) }
                start = bold.range.last + 1
            }
            append(text.substring(start))
        }
    }
}

internal fun Context.openProjectLink(url: String): Boolean = try {
    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    true
} catch (_: ActivityNotFoundException) {
    Toast.makeText(this, R.string.project_link_unavailable, Toast.LENGTH_SHORT).show()
    false
}
