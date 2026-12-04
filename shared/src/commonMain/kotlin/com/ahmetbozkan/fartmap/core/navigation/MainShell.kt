package com.ahmetbozkan.fartmap.core.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.components.messageResource
import com.ahmetbozkan.fartmap.core.domain.fart.LoggedFart
import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import com.ahmetbozkan.fartmap.feature.logfart.presentation.LogFartEntry
import com.ahmetbozkan.fartmap.feature.map.presentation.MapRoute
import com.ahmetbozkan.fartmap.feature.profile.presentation.ProfileRoute
import com.ahmetbozkan.fartmap.feature.rank.presentation.RankRoute
import com.ahmetbozkan.fartmap.feature.settings.presentation.BlockedPeopleHost
import com.ahmetbozkan.fartmap.feature.settings.presentation.SettingsHost
import com.ahmetbozkan.fartmap.feature.social.presentation.SocialRoute
import com.ahmetbozkan.fartmap.feature.wardrobe.presentation.WardrobeHost
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.avatar_rejected
import com.ahmetbozkan.fartmap.resources.consent_accept
import com.ahmetbozkan.fartmap.resources.consent_body
import com.ahmetbozkan.fartmap.resources.consent_decline
import com.ahmetbozkan.fartmap.resources.consent_title
import com.ahmetbozkan.fartmap.resources.ic_tab_map
import com.ahmetbozkan.fartmap.resources.ic_tab_profile
import com.ahmetbozkan.fartmap.resources.ic_tab_rank
import com.ahmetbozkan.fartmap.resources.ic_tab_social
import com.ahmetbozkan.fartmap.resources.link_card_conflict
import com.ahmetbozkan.fartmap.resources.link_card_success
import com.ahmetbozkan.fartmap.resources.link_nudge_body
import com.ahmetbozkan.fartmap.resources.link_nudge_confirm
import com.ahmetbozkan.fartmap.resources.link_nudge_dismiss
import com.ahmetbozkan.fartmap.resources.link_nudge_title
import com.ahmetbozkan.fartmap.resources.log_offline
import com.ahmetbozkan.fartmap.resources.log_rejected
import com.ahmetbozkan.fartmap.resources.log_success
import com.ahmetbozkan.fartmap.resources.notification_prompt_body
import com.ahmetbozkan.fartmap.resources.notification_prompt_confirm
import com.ahmetbozkan.fartmap.resources.notification_prompt_dismiss
import com.ahmetbozkan.fartmap.resources.notification_prompt_title
import com.ahmetbozkan.fartmap.resources.tab_map
import com.ahmetbozkan.fartmap.resources.tab_profile
import com.ahmetbozkan.fartmap.resources.tab_rank
import com.ahmetbozkan.fartmap.resources.tab_social
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

private data class TabItem(val route: TabRoute, val label: StringResource, val icon: DrawableResource)

/** Full screens pushed over a tab; they hide the bottom bar. */
private val pushedRoutes = listOf(
    LogFartRoute::class,
    WardrobeRoute::class,
    SettingsRoute::class,
    BlockedPeopleRoute::class,
)

private val tabItems = listOf(
    TabItem(TabRoute.Map, Res.string.tab_map, Res.drawable.ic_tab_map),
    TabItem(TabRoute.Social, Res.string.tab_social, Res.drawable.ic_tab_social),
    TabItem(TabRoute.Rank, Res.string.tab_rank, Res.drawable.ic_tab_rank),
    TabItem(TabRoute.Profile, Res.string.tab_profile, Res.drawable.ic_tab_profile),
)

/**
 * The four-tab root (ADR-0020), Map first and default. Each tab keeps its own back stack; reselecting the current
 * tab does nothing, and Back from a non-Map tab returns to Map before leaving the app.
 *
 * Log Fart (STORY-01-04-02) opens over the Map tab without the bottom bar. Its result comes back here: the shell pops
 * it, shows the snackbar and hands the [LoggedFart] to the map once, so features never import each other. Server
 * rejections of fart writes ([MainShellViewModel]) show up in the same snackbar host.
 *
 * The Social tab (STORY-01-07-07) hands the map a camera the same way ("View on Map": the shell switches to the Map tab
 * and passes the camera once), and its empty state opens Log Fart over the Map tab, where Log Fart lives.
 *
 * A deep link (STORY-01-08-04, a tapped push or a `fartmap://` URL) waits in [DeepLinkInbox] until this shell is
 * composed, which needs an Active session past the age gate. The shell then switches to the Map tab, hands the link
 * over once and consumes it; the map re-checks whether this user may see the fart. While Log Fart is open the link
 * stays in the inbox, so the draft is never thrown away.
 */
@Composable
fun MainShell(
    modifier: Modifier = Modifier,
    viewModel: MainShellViewModel = koinViewModel(),
    deepLinks: DeepLinkInbox = koinInject(),
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var lastLogged by remember { mutableStateOf<LoggedFart?>(null) }
    var mapFocus by remember { mutableStateOf<MapCamera?>(null) }
    var mapOpen by rememberDeepLinkHandOff(deepLinks, navController)
    // Pushed full screens hide the bar (the tabs are flat destinations; a pushed screen would un-highlight its tab).
    val showTabBar = pushedRoutes.none { destination?.hasRoute(it) == true }
    val state by viewModel.state.collectAsStateWithLifecycle()
    ShellEffects(state, viewModel::onAction, viewModel.events, snackbar)

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { if (showTabBar) TabBar(destination = destination, navController = navController) },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = TabRoute.default,
            modifier = Modifier.padding(padding),
        ) {
            composable<TabRoute.Map> {
                MapRoute(
                    onOpenLogFart = { camera -> navController.navigate(LogFartRoute.from(camera)) },
                    logged = lastLogged,
                    onLoggedConsume = { lastLogged = null },
                    focus = mapFocus,
                    onFocusConsume = { mapFocus = null },
                    openFart = mapOpen,
                    onOpenFartConsume = { mapOpen = null },
                )
            }
            socialTab(navController, onFocusMap = { mapFocus = it })
            composable<TabRoute.Rank> { RankRoute() }
            composable<TabRoute.Profile> {
                ProfileRoute(
                    onOpenWardrobe = { navController.navigate(WardrobeRoute) },
                    onOpenSettings = { navController.navigate(SettingsRoute) },
                )
            }
            profileScreens(navController)
            logFartScreen(navController) { logged ->
                lastLogged = logged
                navController.popBackStack()
                viewModel.onAction(MainShellAction.LogHandedOff(logged.queuedOffline))
                scope.launch {
                    val message = if (logged.queuedOffline) Res.string.log_offline else Res.string.log_success
                    snackbar.showSnackbar(getString(message))
                }
            }
        }
    }
}

/**
 * Takes each pending deep link while the shell is shown: switches to the Map tab, holds the link in the returned state
 * until the map takes it (it sets the state back to null) and consumes it from the inbox (STORY-01-08-04).
 */
@Composable
private fun rememberDeepLinkHandOff(
    deepLinks: DeepLinkInbox,
    navController: NavHostController,
): MutableState<FartLink?> {
    val open = remember { mutableStateOf<FartLink?>(null) }
    LaunchedEffect(deepLinks, navController) {
        deepLinks.pending.filterNotNull().collect { link ->
            // Waits for the NavHost to set its graph (a cold start has the link before the first layout) and for Log
            // Fart to close: switching tabs over it would restore it straight away.
            navController.currentBackStackEntryFlow.first { !it.destination.hasRoute(LogFartRoute::class) }
            open.value = link
            navController.switchTab(TabRoute.Map)
            deepLinks.consume(link)
        }
    }
    return open
}

/**
 * The Social tab's hand-offs to the Map tab: "View on Map" passes the camera through [onFocusMap] and switches tabs;
 * the empty state's CTA switches to the Map tab and opens Log Fart there.
 */
private fun NavGraphBuilder.socialTab(navController: NavHostController, onFocusMap: (MapCamera) -> Unit) {
    composable<TabRoute.Social> {
        SocialRoute(
            onViewOnMap = { camera ->
                onFocusMap(camera)
                navController.switchTab(TabRoute.Map)
            },
            onOpenLogFart = { camera ->
                navController.switchTab(TabRoute.Map)
                navController.navigate(LogFartRoute.from(camera))
            },
        )
    }
}

/** Log Fart over the Map tab; [onFinish] gets the logged fart (the shell pops it and hands it to the map). */
private fun NavGraphBuilder.logFartScreen(navController: NavHostController, onFinish: (LoggedFart) -> Unit) {
    composable<LogFartRoute> { entry ->
        LogFartEntry(
            startCamera = entry.toRoute<LogFartRoute>().startCamera(),
            onFinish = onFinish,
            onClose = { navController.popBackStack() },
        )
    }
}

/** The full screens pushed from the Profile tab: Wardrobe, Settings and Settings → Blocked people. */
private fun NavGraphBuilder.profileScreens(navController: NavHostController) {
    composable<WardrobeRoute> { WardrobeHost(onClose = { navController.popBackStack() }) }
    composable<SettingsRoute> {
        SettingsHost(
            onClose = { navController.popBackStack() },
            onOpenBlockedPeople = { navController.navigate(BlockedPeopleRoute) },
        )
    }
    composable<BlockedPeopleRoute> { BlockedPeopleHost(onClose = { navController.popBackStack() }) }
}

/** The consent dialog, else the link nudge, else the notification soft-ask; and the snackbars for shell events. */
@Composable
private fun ShellEffects(
    state: MainShellState,
    onAction: (MainShellAction) -> Unit,
    events: Flow<MainShellEvent>,
    snackbar: SnackbarHostState,
) {
    if (state.consentPrompt) {
        ConsentDialog(
            onAccept = { onAction(MainShellAction.AnswerConsent(granted = true)) },
            onDecline = { onAction(MainShellAction.AnswerConsent(granted = false)) },
        )
    } else if (state.showLinkNudge) {
        LinkNudgeDialog(
            linking = state.linkNudge == LinkNudge.LINKING,
            onAccept = { onAction(MainShellAction.AcceptLinkNudge) },
            onDismiss = { onAction(MainShellAction.DismissLinkNudge) },
        )
    } else if (state.showNotificationPrompt) {
        NotificationPromptDialog(
            onAccept = { onAction(MainShellAction.AcceptNotificationPrompt) },
            onDismiss = { onAction(MainShellAction.DismissNotificationPrompt) },
        )
    }
    LaunchedEffect(events) {
        events.collect { event ->
            // Launched, so a showing snackbar never holds back the collector (the host queues the messages).
            launch { snackbar.showSnackbar(getString(event.messageResource())) }
        }
    }
}

private fun MainShellEvent.messageResource(): StringResource = when (this) {
    MainShellEvent.FartRejected -> Res.string.log_rejected
    MainShellEvent.AvatarRejected -> Res.string.avatar_rejected
    MainShellEvent.LinkNudgeLinked -> Res.string.link_card_success
    MainShellEvent.LinkNudgeConflict -> Res.string.link_card_conflict
    is MainShellEvent.LinkNudgeFailed -> error.messageResource()
    is MainShellEvent.ConsentSaveFailed -> error.messageResource()
}

/**
 * The one-time telemetry consent question (PRIV-03, owner issue #43). Both answers are the same button style, so
 * neither is pushed; Back or tapping outside counts as "No thanks".
 */
@Composable
private fun ConsentDialog(onAccept: () -> Unit, onDecline: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDecline,
        title = { Text(stringResource(Res.string.consent_title)) },
        text = { Text(stringResource(Res.string.consent_body)) },
        confirmButton = { TextButton(onClick = onAccept) { Text(stringResource(Res.string.consent_accept)) } },
        dismissButton = { TextButton(onClick = onDecline) { Text(stringResource(Res.string.consent_decline)) } },
    )
}

@Preview
@Composable
private fun ConsentDialogPreview() = FartMapTheme { ConsentDialog(onAccept = {}, onDecline = {}) }

@Preview
@Composable
private fun ConsentDialogDarkPreview() = FartMapTheme(darkTheme = true) { ConsentDialog(onAccept = {}, onDecline = {}) }

/** The one-time "link your account" offer (ADR-0018 §3). Dismissible; while linking, the buttons are disabled. */
@Composable
private fun LinkNudgeDialog(linking: Boolean, onAccept: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = { if (!linking) onDismiss() },
        title = { Text(stringResource(Res.string.link_nudge_title)) },
        text = { Text(stringResource(Res.string.link_nudge_body)) },
        confirmButton = {
            TextButton(onClick = onAccept, enabled = !linking) { Text(stringResource(Res.string.link_nudge_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !linking) { Text(stringResource(Res.string.link_nudge_dismiss)) }
        },
    )
}

@Preview
@Composable
private fun LinkNudgeDialogPreview() = FartMapTheme { LinkNudgeDialog(linking = false, onAccept = {}, onDismiss = {}) }

@Preview
@Composable
private fun LinkNudgeDialogLinkingPreview() =
    FartMapTheme(darkTheme = true) { LinkNudgeDialog(linking = true, onAccept = {}, onDismiss = {}) }

/** The soft-ask before the OS notification prompt (ADR-0023). "Not now" and dismiss leave the OS prompt unused. */
@Composable
private fun NotificationPromptDialog(onAccept: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.notification_prompt_title)) },
        text = { Text(stringResource(Res.string.notification_prompt_body)) },
        confirmButton = {
            TextButton(onClick = onAccept) { Text(stringResource(Res.string.notification_prompt_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.notification_prompt_dismiss)) }
        },
    )
}

@Preview
@Composable
private fun NotificationPromptDialogPreview() =
    FartMapTheme { NotificationPromptDialog(onAccept = {}, onDismiss = {}) }

@Preview
@Composable
private fun NotificationPromptDialogDarkPreview() =
    FartMapTheme(darkTheme = true) { NotificationPromptDialog(onAccept = {}, onDismiss = {}) }

@Composable
private fun TabBar(destination: NavDestination?, navController: NavHostController) {
    NavigationBar {
        tabItems.forEach { item ->
            val label = stringResource(item.label)
            NavigationBarItem(
                selected = destination?.hierarchy?.any { it.hasRoute(item.route::class) } == true,
                onClick = { navController.switchTab(item.route) },
                icon = { Icon(painterResource(item.icon), contentDescription = label) },
                label = { Text(label) },
            )
        }
    }
}

/** Switches to [route]'s tab the way the tab bar does: each tab keeps its own back stack. */
private fun NavHostController.switchTab(route: TabRoute) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
