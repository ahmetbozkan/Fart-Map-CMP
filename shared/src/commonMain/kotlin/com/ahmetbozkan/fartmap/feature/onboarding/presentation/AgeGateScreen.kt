package com.ahmetbozkan.fartmap.feature.onboarding.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.design.components.FartDialog
import com.ahmetbozkan.fartmap.core.design.components.FartIconButton
import com.ahmetbozkan.fartmap.core.design.displayCaps
import com.ahmetbozkan.fartmap.core.platform.LegalLinks
import com.ahmetbozkan.fartmap.core.presentation.ProblemLine
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.age_blocked_body
import com.ahmetbozkan.fartmap.resources.age_blocked_title
import com.ahmetbozkan.fartmap.resources.age_gate_confirm
import com.ahmetbozkan.fartmap.resources.age_gate_continue
import com.ahmetbozkan.fartmap.resources.age_gate_fix
import com.ahmetbozkan.fartmap.resources.age_gate_keep
import com.ahmetbozkan.fartmap.resources.age_gate_privacy
import com.ahmetbozkan.fartmap.resources.age_gate_question
import com.ahmetbozkan.fartmap.resources.age_gate_terms
import com.ahmetbozkan.fartmap.resources.age_gate_terms_line
import com.ahmetbozkan.fartmap.resources.age_gate_title
import com.ahmetbozkan.fartmap.resources.age_gate_yes
import com.ahmetbozkan.fartmap.resources.auth_failed
import com.ahmetbozkan.fartmap.resources.auth_offline
import com.ahmetbozkan.fartmap.resources.component_back
import com.ahmetbozkan.fartmap.resources.paywall_link_missing
import com.ahmetbozkan.fartmap.resources.paywall_page_failed
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AgeGateEntry(modifier: Modifier = Modifier, viewModel: AgeGateViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pages = LocalUriHandler.current
    LaunchedEffect(viewModel, pages) {
        viewModel.events.collect { event ->
            when (event) {
                is AgeGateEvent.OpenUrl -> try {
                    pages.openUri(event.url)
                } catch (_: IllegalArgumentException) {
                    // No app can open web pages. The ViewModel logs it and says so.
                    viewModel.onAction(AgeGateAction.PageNotOpened)
                }
            }
        }
    }
    // Always taken: this page is the root, and leaving it means signing out.
    BackHandler { viewModel.onAction(AgeGateAction.Back) }
    AgeGateScreen(state = state, onAction = viewModel::onAction, modifier = modifier)
}

/** The birth year, the Terms line and one button (`first-run/screens/birth-year.md`). */
@Composable
fun AgeGateScreen(state: AgeGateState, onAction: (AgeGateAction) -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            val rows = if (hasRoomForFiveRows(maxHeight)) WIDE_ROWS else NARROW_ROWS
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .widthIn(max = MaxContentWidth)
                    .fillMaxWidth()
                    .heightIn(min = maxHeight)
                    .padding(horizontal = Spacing.xxl, vertical = Spacing.lg),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Question(state, onAction, rows)
                Answer(state, onAction)
            }
        }
    }
    state.confirming?.let { UnderThirteenQuestion(it, onAction) }
}

/** Larger text takes the room first, so the wheel gives up two rows before the page scrolls. */
@Composable
private fun hasRoomForFiveRows(height: Dp): Boolean = height / LocalDensity.current.fontScale >= FiveRowsHeight

@Composable
private fun Question(state: AgeGateState, onAction: (AgeGateAction) -> Unit, rows: Int) {
    val type = MaterialTheme.typography
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        FartIconButton(
            icon = "←",
            contentDescription = stringResource(Res.string.component_back),
            onClick = { onAction(AgeGateAction.Back) },
            enabled = !state.isBusy,
            modifier = Modifier.align(Alignment.Start),
        )
        Text(
            text = stringResource(Res.string.age_gate_title).displayCaps(),
            style = type.headlineLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Spacing.md).semantics { heading() },
        )
        Text(
            text = stringResource(Res.string.age_gate_question),
            style = type.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Spacing.sm),
        )
        YearWheel(
            years = state.years,
            year = state.year,
            onYearChange = { onAction(AgeGateAction.YearCentered(it)) },
            enabled = !state.isBusy,
            visibleRows = rows,
            modifier = Modifier.padding(vertical = Spacing.xl).dimmedWhen(state.isBusy),
        )
        Text(
            text = stringResource(Res.string.age_gate_keep),
            style = type.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Answer(state: AgeGateState, onAction: (AgeGateAction) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = Spacing.xl)) {
        ProblemLine(text = state.problem?.text(), isOffline = state.problem == AgeGateProblem.OFFLINE)
        Text(
            text = termsLine(state.links) { onAction(AgeGateAction.OpenPage(it)) },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.md).dimmedWhen(state.isBusy),
        )
        FartButton(
            text = stringResource(Res.string.age_gate_continue),
            onClick = { onAction(AgeGateAction.Continue) },
            enabled = state.canContinue,
            loading = state.isSubmitting,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun AgeGateProblem.text(): String = stringResource(
    when (this) {
        AgeGateProblem.OFFLINE -> Res.string.auth_offline
        AgeGateProblem.FAILED -> Res.string.auth_failed
        AgeGateProblem.PAGE_NOT_OPENED -> Res.string.paywall_page_failed
    },
)

/** The sentence with both page names as links, wherever a translation puts them. Without an address: "(missing)". */
@Composable
private fun termsLine(links: LegalLinks, onOpen: (LegalPage) -> Unit): AnnotatedString {
    val colors = MaterialTheme.colorScheme
    val button = stringResource(Res.string.age_gate_continue)
    val sentence = stringResource(Res.string.age_gate_terms_line, button, TERMS_MARK, PRIVACY_MARK)
    val terms = stringResource(Res.string.age_gate_terms)
    val privacy = stringResource(Res.string.age_gate_privacy)
    val termsMissing = stringResource(Res.string.paywall_link_missing, terms)
    val privacyMissing = stringResource(Res.string.paywall_link_missing, privacy)
    val look = TextLinkStyles(SpanStyle(color = colors.onSurface, textDecoration = TextDecoration.Underline))
    return buildAnnotatedString {
        fun page(page: LegalPage, name: String, missing: String, url: String?) {
            if (url == null) {
                withStyle(SpanStyle(color = colors.error)) { append(missing) }
            } else {
                withLink(LinkAnnotation.Clickable(page.name, look) { onOpen(page) }) { append(name) }
            }
        }
        sentence.forEach { char ->
            when (char.toString()) {
                TERMS_MARK -> page(LegalPage.TERMS, terms, termsMissing, links.termsUrl)
                PRIVACY_MARK -> page(LegalPage.PRIVACY, privacy, privacyMissing, links.privacyUrl)
                else -> append(char)
            }
        }
    }
}

/** Closing it any other way than "Yes" means "Fix it": nobody gets blocked by a tap beside the question. */
@Composable
private fun UnderThirteenQuestion(year: Int, onAction: (AgeGateAction) -> Unit) = FartDialog(
    title = stringResource(Res.string.age_gate_confirm, year.toString()),
    body = null,
    confirmText = stringResource(Res.string.age_gate_yes),
    onConfirm = { onAction(AgeGateAction.ConfirmYear) },
    dismissText = stringResource(Res.string.age_gate_fix),
    onDismiss = { onAction(AgeGateAction.FixYear) },
)

private fun Modifier.dimmedWhen(isDimmed: Boolean): Modifier = if (isDimmed) alpha(DIMMED_ALPHA) else this

/** Under 13 on this install (ContentSafety.md §5): no way forward and no promise of one, the block doesn't end. */
@Composable
fun AgeBlockedScreen(modifier: Modifier = Modifier) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(Spacing.xxxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(Res.string.age_blocked_title).displayCaps(),
                style = MaterialTheme.typography.headlineLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(Res.string.age_blocked_body),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = Spacing.sm),
            )
        }
    }
}

private const val TERMS_MARK = "\u0001"
private const val PRIVACY_MARK = "\u0002"
private const val WIDE_ROWS = 5
private const val NARROW_ROWS = 3
private const val DIMMED_ALPHA = 0.38f
private val FiveRowsHeight = 700.dp
private val MaxContentWidth = 480.dp

private const val PREVIEW_YEAR = 2026
private val previewState = AgeGateState(
    years = wheelYears(PREVIEW_YEAR),
    links = LegalLinks("https://example.com/terms", "https://example.com/privacy"),
)

@Preview
@Composable
internal fun BirthYearOpenedPreview() = FartMapTheme { AgeGateScreen(previewState, {}) }

@Preview
@Composable
internal fun BirthYearChosenPreview() = FartMapTheme { AgeGateScreen(previewState.copy(year = 1998), {}) }

@Preview
@Composable
internal fun BirthYearUnder13Preview() =
    FartMapTheme { AgeGateScreen(previewState.copy(year = 2015, confirming = 2015), {}) }

@Preview
@Composable
internal fun BirthYearSavingPreview() =
    FartMapTheme { AgeGateScreen(previewState.copy(year = 1998, isSubmitting = true), {}) }

@Preview
@Composable
internal fun BirthYearProblemPreview() =
    FartMapTheme { AgeGateScreen(previewState.copy(year = 1998, problem = AgeGateProblem.OFFLINE), {}) }

@Preview
@Composable
internal fun BirthYearMissingLinksPreview() =
    FartMapTheme { AgeGateScreen(previewState.copy(year = 1998, links = LegalLinks(null, null)), {}) }

@Preview
@Composable
internal fun AgeBlockedPreview() = FartMapTheme { AgeBlockedScreen() }
