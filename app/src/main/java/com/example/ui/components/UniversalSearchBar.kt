package com.example.ui.components

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.ui.theme.SortingHelperThemeTokens
import kotlinx.coroutines.flow.drop

@Composable
fun rememberVoicePermissionLauncher(
    onPermissionGranted: () -> Unit,
    onPermissionDenied: (permanentlyDenied: Boolean) -> Unit
): () -> Unit {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onPermissionGranted()
        } else {
            val shouldShowRationale = activity?.let {
                ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.RECORD_AUDIO)
            } ?: true
            onPermissionDenied(!shouldShowRationale)
        }
    }

    return {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (hasPermission) {
            onPermissionGranted()
        } else {
            launcher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun UniversalSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onClear: () -> Unit,
    onVoiceClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    isListening: Boolean = false
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val textFieldState = rememberTextFieldState(initialText = query)
    val latestOnQueryChange by rememberUpdatedState(onQueryChange)
    val latestOnSearchSubmit by rememberUpdatedState(onSearchSubmit)
    val latestQuery by rememberUpdatedState(query)
    val pendingEchoes = remember { ArrayDeque<String>() }
    var lastAppliedExternalQuery by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(textFieldState) {
        snapshotFlow { textFieldState.text.toString() }
            .drop(1)
            .collect { typed ->
                if (lastAppliedExternalQuery == typed) {
                    lastAppliedExternalQuery = null
                } else {
                    lastAppliedExternalQuery = null
                    if (pendingEchoes.size >= 32) {
                        pendingEchoes.removeFirst()
                    }
                    pendingEchoes.addLast(typed)
                    latestOnQueryChange(typed)
                }
            }
    }

    LaunchedEffect(query) {
        val echoIdx = pendingEchoes.indexOfFirst { it == query }
        if (echoIdx >= 0) {
            repeat(echoIdx + 1) {
                if (pendingEchoes.isNotEmpty()) pendingEchoes.removeFirst()
            }
        } else if (textFieldState.text.toString() != query) {
            pendingEchoes.clear()
            lastAppliedExternalQuery = query
            textFieldState.setTextAndPlaceCursorAtEnd(query)
        }
    }

    val themeColors = SortingHelperThemeTokens.colors

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = themeColors.searchInputBackground,
        shadowElevation = if (themeColors.isDark) 0.dp else 3.dp,
        border = BorderStroke(
            width = if (isListening) 2.dp else 1.dp,
            color = if (isListening) MaterialTheme.colorScheme.primary else themeColors.border
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = stringResource(R.string.cd_search_icon),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )

            Spacer(modifier = Modifier.width(10.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (textFieldState.text.isEmpty()) {
                    Text(
                        text = if (isListening) {
                            "Listening… Speak in English (India)"
                        } else {
                            stringResource(R.string.search_placeholder)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isListening) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val fieldModifier = Modifier
                    .fillMaxWidth()
                    .testTag("universal_search_input")
                    .let { if (focusRequester != null) it.focusRequester(focusRequester) else it }

                BasicTextField(
                    state = textFieldState,
                    modifier = fieldModifier,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    onKeyboardAction = {
                        val current = textFieldState.text.toString()
                        if (current != latestQuery) {
                            latestOnQueryChange(current)
                        }
                        keyboardController?.hide()
                        latestOnSearchSubmit()
                    }
                )
            }

            if (textFieldState.text.isNotEmpty() || query.isNotEmpty()) {
                IconButton(
                    onClick = {
                        pendingEchoes.clear()
                        if (textFieldState.text.isNotEmpty()) {
                            lastAppliedExternalQuery = ""
                            textFieldState.clearText()
                        } else {
                            lastAppliedExternalQuery = null
                        }
                        onClear()
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("clear_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.cd_clear_search),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val micScale = if (isListening) {
                val transition = rememberInfiniteTransition(label = "bar_mic_pulse")
                val animatedScale by transition.animateFloat(
                    initialValue = 1.0f,
                    targetValue = 1.12f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(600),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "bar_mic_scale"
                )
                animatedScale
            } else {
                1.0f
            }

            Surface(
                shape = CircleShape,
                color = if (isListening) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                modifier = Modifier
                    .padding(start = 2.dp)
                    .scale(micScale)
                    .minimumInteractiveComponentSize()
            ) {
                IconButton(
                    onClick = {
                        keyboardController?.hide()
                        onVoiceClick()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("voice_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Mic,
                        contentDescription = stringResource(R.string.cd_voice_search),
                        tint = if (isListening) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondary
                    )
                }
            }
        }
    }
}
