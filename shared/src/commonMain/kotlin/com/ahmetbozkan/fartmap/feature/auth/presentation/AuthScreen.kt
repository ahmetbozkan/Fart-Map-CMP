package com.ahmetbozkan.fartmap.feature.auth.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.ButtonVariant
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.design.components.Notice
import com.ahmetbozkan.fartmap.core.design.displayCaps
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.auth_account_deleted
import com.ahmetbozkan.fartmap.resources.auth_failed
import com.ahmetbozkan.fartmap.resources.auth_google
import com.ahmetbozkan.fartmap.resources.auth_no_account
import com.ahmetbozkan.fartmap.resources.auth_offline
import com.ahmetbozkan.fartmap.resources.auth_private
import com.ahmetbozkan.fartmap.resources.auth_returning
import com.ahmetbozkan.fartmap.resources.auth_start
import com.ahmetbozkan.fartmap.resources.auth_tagline
import com.ahmetbozkan.fartmap.resources.auth_title
import com.ahmetbozkan.fartmap.resources.ic_google
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun AuthEntryRoute(modifier: Modifier = Modifier, viewModel: AuthViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                AuthEvent.AccountDeleted ->
                    snackbar.showSnackbar(getString(Res.string.auth_account_deleted), duration = SnackbarDuration.Long)
            }
        }
    }
    AuthScreen(state = state, onAction = viewModel::onAction, snackbarHostState = snackbar, modifier = modifier)
}

/** The welcome page (`first-run/screens/welcome.md`): a drawn map, one big guest start, and Google below it. */
@Composable
fun AuthScreen(
    state: AuthState,
    onAction: (AuthAction) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints {
            PictureOverContent(
                picture = { WelcomePicture() },
                modifier = Modifier.verticalScroll(rememberScrollState()).fillMaxWidth().heightIn(min = maxHeight),
            ) {
                Box(Modifier.fillMaxWidth().safeDrawingPadding(), contentAlignment = Alignment.Center) {
                    WelcomeContent(state, onAction, Modifier.widthIn(max = MaxContentWidth).padding(Spacing.xxl))
                }
            }
            SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter).safeDrawingPadding())
        }
    }
}

/**
 * [content] at the bottom, [picture] in the room that is left above it. Larger text therefore shrinks the picture first;
 * once it is gone the page grows past the screen and scrolls (decision 7).
 */
@Composable
private fun PictureOverContent(
    picture: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(contents = listOf(picture, content), modifier = modifier) { (pictures, contents), constraints ->
        val body = contents.first().measure(constraints.copy(minHeight = 0))
        val height = maxOf(constraints.minHeight, body.height)
        val pictureHeight = height - body.height
        // The picture runs a little behind the title, where it has already faded out.
        val overlap = if (pictureHeight == 0) 0 else PictureOverlap.roundToPx().coerceAtMost(body.height)
        val art = pictures.first().measure(Constraints.fixed(constraints.maxWidth, pictureHeight + overlap))
        layout(constraints.maxWidth, height) {
            art.place(0, 0)
            body.place(0, height - body.height)
        }
    }
}

@Composable
private fun WelcomeContent(state: AuthState, onAction: (AuthAction) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = stringResource(Res.string.auth_title).displayCaps(),
            style = type.displayMedium,
            color = colors.primary,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(Res.string.auth_tagline),
            style = type.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Spacing.xs),
        )
        Row(
            modifier = Modifier.padding(top = Spacing.sm, bottom = Spacing.xl),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Text(PRIVATE_ICON, style = type.bodyMedium, modifier = Modifier.clearAndSetSemantics { })
            Text(stringResource(Res.string.auth_private), style = type.bodyMedium, color = colors.onSurfaceVariant)
        }
        // Always composed, so a screen reader announces the line when it appears.
        Box(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
            state.problem?.let { ProblemLine(it, Modifier.padding(bottom = Spacing.md)) }
        }
        FartButton(
            text = stringResource(Res.string.auth_start),
            onClick = { onAction(AuthAction.ContinueWithoutAccount) },
            enabled = state.isEnabled(AuthMethod.GUEST),
            loading = state.inProgress == AuthMethod.GUEST,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = stringResource(Res.string.auth_no_account),
            style = type.bodySmall,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Spacing.sm),
        )
        Text(
            text = stringResource(Res.string.auth_returning),
            style = type.labelLarge,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Spacing.xl, bottom = Spacing.sm),
        )
        FartButton(
            text = stringResource(Res.string.auth_google),
            onClick = { onAction(AuthAction.ContinueWithGoogle) },
            variant = ButtonVariant.Secondary,
            enabled = state.isEnabled(AuthMethod.GOOGLE),
            loading = state.inProgress == AuthMethod.GOOGLE,
            leadingIcon = { Image(painterResource(Res.drawable.ic_google), null, Modifier.size(Spacing.xl)) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ProblemLine(problem: AppError, modifier: Modifier = Modifier) {
    val offline = problem == AppError.NetworkUnavailable
    Notice(
        text = stringResource(if (offline) Res.string.auth_offline else Res.string.auth_failed),
        icon = if (offline) OFFLINE_ICON else FAILED_ICON,
        outline = MaterialTheme.colorScheme.error,
        modifier = modifier,
    )
}

private val MaxContentWidth = 480.dp
private val PictureOverlap = 72.dp
private const val PRIVATE_ICON = "🔒" // strings-ok: a decorative glyph, not text
private const val OFFLINE_ICON = "📡" // strings-ok: a decorative glyph, not text
private const val FAILED_ICON = "💨" // strings-ok: a decorative glyph, not text

@Preview
@Composable
internal fun WelcomePreview() = FartMapTheme { AuthScreen(AuthState(), {}) }

@Preview
@Composable
internal fun WelcomeStartingPreview() = FartMapTheme { AuthScreen(AuthState(inProgress = AuthMethod.GUEST), {}) }

@Preview
@Composable
internal fun WelcomeGooglePreview() = FartMapTheme { AuthScreen(AuthState(inProgress = AuthMethod.GOOGLE), {}) }

@Preview
@Composable
internal fun WelcomeOfflinePreview() =
    FartMapTheme { AuthScreen(AuthState(problem = AppError.NetworkUnavailable), {}) }

@Preview
@Composable
internal fun WelcomeFailedPreview() = FartMapTheme { AuthScreen(AuthState(problem = AppError.Unknown), {}) }
