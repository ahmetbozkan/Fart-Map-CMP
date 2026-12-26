package com.ahmetbozkan.fartmap.core.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.ahmetbozkan.fartmap.core.design.ComponentSize
import com.ahmetbozkan.fartmap.core.design.components.FartNavBar
import com.ahmetbozkan.fartmap.core.design.components.IdleNudgeBubble
import com.ahmetbozkan.fartmap.core.design.components.LogFartAction
import com.ahmetbozkan.fartmap.core.design.components.LogHintBubble
import com.ahmetbozkan.fartmap.core.design.components.LoggedCard
import com.ahmetbozkan.fartmap.core.design.components.LoggedCardQuestion
import com.ahmetbozkan.fartmap.core.design.components.NavItem
import com.ahmetbozkan.fartmap.core.design.components.avatarGlyph
import com.ahmetbozkan.fartmap.core.design.components.gallery.ComponentGalleryScreen
import com.ahmetbozkan.fartmap.core.design.components.messageResource
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPick
import com.ahmetbozkan.fartmap.core.domain.fart.LoggedFart
import com.ahmetbozkan.fartmap.core.domain.share.ShareSubject
import com.ahmetbozkan.fartmap.core.domain.share.ShareSurface
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent.LogEntry
import com.ahmetbozkan.fartmap.core.presentation.firstmap.FirstMapAction
import com.ahmetbozkan.fartmap.core.presentation.firstmap.FirstMapEvent
import com.ahmetbozkan.fartmap.core.presentation.firstmap.FirstMapViewModel
import com.ahmetbozkan.fartmap.core.presentation.firstmap.StatsQuestionSheet
import com.ahmetbozkan.fartmap.core.presentation.share.SharePreviewRoute
import com.ahmetbozkan.fartmap.core.presentation.starter.StarterOffer
import com.ahmetbozkan.fartmap.core.presentation.starter.StarterOfferAction
import com.ahmetbozkan.fartmap.core.presentation.starter.StarterOfferViewModel
import com.ahmetbozkan.fartmap.feature.feed.presentation.FeedRoute
import com.ahmetbozkan.fartmap.feature.logfart.presentation.LogSheetHost
import com.ahmetbozkan.fartmap.feature.map.presentation.MapRoute
import com.ahmetbozkan.fartmap.feature.profile.presentation.FollowListsHost
import com.ahmetbozkan.fartmap.feature.profile.presentation.FollowTab
import com.ahmetbozkan.fartmap.feature.profile.presentation.ProfileRoute
import com.ahmetbozkan.fartmap.feature.profile.presentation.UserProfileHost
import com.ahmetbozkan.fartmap.feature.settings.presentation.BlockedPeopleHost
import com.ahmetbozkan.fartmap.feature.settings.presentation.DeleteAccountHost
import com.ahmetbozkan.fartmap.feature.settings.presentation.SettingsHost
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.avatar_rejected
import com.ahmetbozkan.fartmap.resources.link_card_conflict
import com.ahmetbozkan.fartmap.resources.link_card_success
import com.ahmetbozkan.fartmap.resources.link_nudge_body
import com.ahmetbozkan.fartmap.resources.link_nudge_confirm
import com.ahmetbozkan.fartmap.resources.link_nudge_dismiss
import com.ahmetbozkan.fartmap.resources.link_nudge_title
import com.ahmetbozkan.fartmap.resources.log_flavor_1
import com.ahmetbozkan.fartmap.resources.log_flavor_2
import com.ahmetbozkan.fartmap.resources.log_flavor_3
import com.ahmetbozkan.fartmap.resources.log_flavor_4
import com.ahmetbozkan.fartmap.resources.log_flavor_5
import com.ahmetbozkan.fartmap.resources.log_rejected
import com.ahmetbozkan.fartmap.resources.log_rejected_open
import com.ahmetbozkan.fartmap.resources.log_rejected_restored
import com.ahmetbozkan.fartmap.resources.log_visibility_followers
import com.ahmetbozkan.fartmap.resources.log_visibility_private
import com.ahmetbozkan.fartmap.resources.log_visibility_public
import com.ahmetbozkan.fartmap.resources.logged_detail
import com.ahmetbozkan.fartmap.resources.logged_line_1
import com.ahmetbozkan.fartmap.resources.logged_line_2
import com.ahmetbozkan.fartmap.resources.logged_line_3
import com.ahmetbozkan.fartmap.resources.logged_line_4
import com.ahmetbozkan.fartmap.resources.logged_line_5
import com.ahmetbozkan.fartmap.resources.logged_line_6
import com.ahmetbozkan.fartmap.resources.logged_line_7
import com.ahmetbozkan.fartmap.resources.logged_line_8
import com.ahmetbozkan.fartmap.resources.logged_line_first
import com.ahmetbozkan.fartmap.resources.logged_line_first_sub
import com.ahmetbozkan.fartmap.resources.logged_offline
import com.ahmetbozkan.fartmap.resources.logged_view
import com.ahmetbozkan.fartmap.resources.notification_prompt_body
import com.ahmetbozkan.fartmap.resources.notification_prompt_confirm
import com.ahmetbozkan.fartmap.resources.notification_prompt_dismiss
import com.ahmetbozkan.fartmap.resources.notification_prompt_title
import com.ahmetbozkan.fartmap.resources.settings_switch_failed
import com.ahmetbozkan.fartmap.resources.share_action
import com.ahmetbozkan.fartmap.resources.share_shared
import com.ahmetbozkan.fartmap.resources.tab_feed
import com.ahmetbozkan.fartmap.resources.tab_map
import com.ahmetbozkan.fartmap.resources.tab_profile
import com.ahmetbozkan.fartmap.resources.tab_store
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** A tab of the bar; [glyph] stands in for the art bible's icon. */
private data class TabItem(val route: TabRoute, val label: StringResource, val glyph: String)

/** Full screens pushed over a tab; they hide the bottom bar. */
private val pushedRoutes = listOf(
    UserProfileRoute::class,
    FollowListsRoute::class,
    SettingsRoute::class,
    BlockedPeopleRoute::class,
    DeleteAccountRoute::class,
    ComponentGalleryRoute::class,
)

private val tabItems = listOf(
    TabItem(TabRoute.Map, Res.string.tab_map, "🗺️"),
    TabItem(TabRoute.Feed, Res.string.tab_feed, "📰"),
    TabItem(TabRoute.Store, Res.string.tab_store, "🛍️"),
    TabItem(TabRoute.Profile, Res.string.tab_profile, "😎"),
)

/**
 * The root: Map · Feed · (💨) · Store · Profile (ADR-0031; `docs/breakdown/epics/07-explore-map/screens/app-shell.md`),
 * Map first and default. Each tab keeps its own back stack; reselecting the current tab pops it to its root, and Back
 * from a non-Map tab returns to Map before leaving the app; reselecting Feed also scrolls it to the top.
 *
 * 💨 opens the log sheet over the Map tab from any tab (`10-log-fart/screens/log-sheet.md`). The idle nudge sits above
 * it ([MainShellViewModel] decides when); map touches and camera rests reset its clock.
 *
 * The log sheet lives on the Map tab, the bar hidden while it is open; [LogEntry] says where it was opened from (💨,
 * the map's or the Feed's empty state). Its result comes back here: the shell closes it, shows the snackbar and hands
 * the [LoggedFart] to the map once, so features never import each other. While it adjusts the pin, the shell passes
 * the leash to the map and the map's camera rests back to the sheet. Server rejections of fart writes
 * ([MainShellViewModel]) show up in the same snackbar host.
 *
 * The Feed tab (`15-feed`) hands the map a fart the same way ("View on Map", [FartLink] with origin Feed) and remembers
 * it came from there: Back on the Map returns to the Feed until the user leaves the Map tab or opens the log sheet.
 * Its empty states open the log sheet, the Map, or the Map on the Everyone filter ("Find people").
 *
 * A deep link (STORY-01-08-04, a tapped push or a `fartmap://` URL) waits in [DeepLinkInbox] until this shell is
 * composed, which needs an Active session past the age gate. The shell then switches to the Map tab, hands the link
 * over once and consumes it; the map re-checks whether this user may see the fart. While the log sheet is open the
 * link stays in the inbox, so the draft is never interrupted.
 *
 * "View" on the logged card and a row of Profile's "My farts" hand the map a fart the same way ([FartLink], once).
 *
 * The one-time starter pack sheet ([StarterOffer]) slides up only while the Map tab is in front with nothing open on it.
 * When there is none to offer, the calm map belongs to a new person's hint at 💨 and stats question
 * ([FirstMapViewModel]).
 *
 * Someone's profile (`18-other-profiles`) is pushed over the current tab: from a fart sheet's author row or a tapped
 * follow push (Android; the link waits in [DeepLinkInbox.social] like a fart link). A row of "Their farts" pops the
 * profile, opens the fart on the Map tab and remembers where it came from ([ProfileReturn]): closing that sheet, or
 * Back on the Map, pushes the profile again (journey decision 4). So the stack never grows past one profile.
 */
@Composable
fun MainShell(
    modifier: Modifier = Modifier,
    viewModel: MainShellViewModel = koinViewModel(),
    deepLinks: DeepLinkInbox = koinInject(),
) {
    val navController = rememberNavController()
    val destination = navController.currentBackStackEntryAsState().value?.destination
    val snackbar = remember { SnackbarHostState() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val onMapTab = destination?.hasRoute(TabRoute.Map::class) == true
    LaunchedEffect(onMapTab) { viewModel.onAction(MainShellAction.MapTabVisible(onMapTab)) }
    var loggedOpen by remember { mutableStateOf<FartLink?>(null) }
    val openOnMap: (FartLink) -> Unit = { link -> loggedOpen = link.also { navController.switchTab(TabRoute.Map) } }
    val profiles = rememberProfileHandOff(navController, onMapTab, openOnMap)
    val feed = rememberFeedHandOff(navController, onMapTab, profiles, openOnMap)
    val log = rememberLogSheetOpen {
        profiles.clear()
        feed.clearReturn()
        viewModel.onAction(MainShellAction.DismissIdleNudge)
        viewModel.onAction(MainShellAction.DismissConfirmation)
        navController.switchTab(TabRoute.Map)
    }
    // Pushed full screens and the log sheet hide the bar (a pushed screen would un-highlight its tab).
    val showTabBar = pushedRoutes.none { destination?.hasRoute(it) == true } && log.entry == null
    val nav = ShellNav(navController, openRestoredLog = { log.open(LogEntry.REJECTED) }, openOnMap = openOnMap)
    ShellEffects(state, viewModel::onAction, viewModel.events, snackbar, nav)
    SocialPushHandOff(deepLinks, navController, logOpen = log.entry != null) {
        viewModel.onAction(MainShellAction.SocialPushOpened(it))
    }
    val prompts = rememberMapPrompts(
        isShellCalm = onMapTab && showTabBar && state.isCalm && loggedOpen == null,
        isLogOpen = log.entry != null,
        snackbar = snackbar,
        onShellAction = viewModel::onAction,
    )
    Scaffold(
        modifier = modifier.onAnyTouch(enabled = prompts.showsHint, onTouch = prompts::onTouch),
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (showTabBar) TabBar(destination, navController, { log.open(LogEntry.FAB) }, feed::reselect)
        },
    ) { padding ->
        // The bar's top strip, where 💨 rises, is transparent: the map runs under it. Lists on other tabs keep the full
        // padding, so their last row never hides behind 💨.
        Box(modifier = Modifier.fillMaxSize().padding(padding.underDockStrip(showTabBar && onMapTab))) {
            ShellNavHost(
                navController = navController,
                onAction = viewModel::onAction,
                prompts = prompts,
                deepLinks = deepLinks,
                log = log,
                confirmation = loggedCardSlot(state, viewModel::onAction),
                loggedOpen = loggedOpen,
                onLoggedOpenConsume = { loggedOpen = null },
                onOpenOwnFart = { openOnMap(FartLink(it, DeepLinkOrigin.Profile)) },
                profiles = profiles,
                feed = feed,
            )
            // Above 💨, inside the content so its ✕ stays tappable (the bar's bounds would cut off its touches).
            LogBubble(
                showsHint = showTabBar && onMapTab && prompts.showsHint,
                showsIdleNudge = showTabBar && onMapTab && state.showIdleNudge,
                onDismissNudge = { viewModel.onAction(MainShellAction.DismissIdleNudge) },
            )
        }
    }
}

/** The one bubble above 💨: the first-time hint, or else the idle nudge. */
@Composable
private fun BoxScope.LogBubble(showsHint: Boolean, showsIdleNudge: Boolean, onDismissNudge: () -> Unit) {
    Box(Modifier.align(Alignment.BottomCenter).padding(bottom = ComponentSize.fabDockOffset + NudgeGap)) {
        if (showsHint) {
            LogHintBubble()
        } else if (showsIdleNudge) {
            IdleNudgeBubble(onDismiss = onDismissNudge)
        }
    }
}

/**
 * What may come over the calm map: the starter pack first, else the first-time hint or the stats question. The map
 * reports to it whether nothing is open on it, each move, and a fart's sheet opening and closing.
 */
@Stable
private class MapPrompts(
    private val onStarter: (StarterOfferAction) -> Unit,
    private val onFirstMap: (FirstMapAction) -> Unit,
    private val onShell: (MainShellAction) -> Unit,
) {
    private var isMapCalm by mutableStateOf(false)
    private var isMapTouched by mutableStateOf(false)

    /** From the native map, because on iOS its gestures never reach Compose. */
    private var isMapMoving by mutableStateOf(false)
    var showsHint by mutableStateOf(false)

    /** Nothing is open on the map, and nobody is touching or moving it. */
    val isMapResting get() = isMapCalm && !isMapTouched && !isMapMoving

    val onMapCalmChange: (Boolean) -> Unit = {
        isMapCalm = it
        if (!it) isMapMoving = false
    }
    val onMapTouch: (Boolean) -> Unit = { isMapTouched = it }
    val onFartOpenChange: (Boolean) -> Unit = { onFirstMap(FirstMapAction.FartOpenChanged(it)) }

    fun onMapMove() = onStarter(StarterOfferAction.MapMoved)

    fun onCameraChange(isMoving: Boolean) {
        isMapMoving = isMoving
        if (!isMoving) {
            onMapMove()
            onFirstMap(FirstMapAction.CameraRested)
            onShell(MainShellAction.MapCameraIdle)
        }
    }

    /** Also from the map's own taps: on iOS those never reach Compose. */
    fun onTouch() = onFirstMap(FirstMapAction.Touched)

    fun onLogged() = onFirstMap(FirstMapAction.Logged)
}

/**
 * Hosts the starter pack sheet and the stats question. [isShellCalm] is the shell's half of the calm map, the map adds
 * its own; [onShellAction] keeps the idle nudge away from a new person's first session and a due stats question.
 */
@Composable
private fun rememberMapPrompts(
    isShellCalm: Boolean,
    isLogOpen: Boolean,
    snackbar: SnackbarHostState,
    onShellAction: (MainShellAction) -> Unit,
    starter: StarterOfferViewModel = koinViewModel(),
    firstMap: FirstMapViewModel = koinViewModel(),
): MapPrompts {
    val currentOnShellAction by rememberUpdatedState(onShellAction)
    val prompts = remember(starter, firstMap) {
        MapPrompts(starter::onAction, firstMap::onAction) { currentOnShellAction(it) }
    }
    val state by firstMap.state.collectAsStateWithLifecycle()
    StarterOffer(
        isCalm = isShellCalm && prompts.isMapResting && !state.asksForStats,
        onPassedChange = { firstMap.onAction(FirstMapAction.SettledChanged(it)) },
        onOffer = { firstMap.onAction(FirstMapAction.StarterOffered) },
    )
    LaunchedEffect(isLogOpen) { if (isLogOpen) firstMap.onAction(FirstMapAction.LogOpened) }
    LifecycleResumeEffect(firstMap) {
        firstMap.onAction(FirstMapAction.ForegroundChanged(isInFront = true))
        onPauseOrDispose { firstMap.onAction(FirstMapAction.ForegroundChanged(isInFront = false)) }
    }
    LaunchedEffect(state.holdsIdleNudge) {
        currentOnShellAction(MainShellAction.HoldIdleNudge(state.holdsIdleNudge))
    }
    LaunchedEffect(state.showsHint) { prompts.showsHint = state.showsHint }
    if (state.asksForStats) StatsQuestionSheet { firstMap.onAction(FirstMapAction.AnswerStats(it)) }
    LaunchedEffect(firstMap) {
        firstMap.events.collect { event ->
            when (event) {
                is FirstMapEvent.SaveFailed -> {
                    val message = getString(event.error.messageResource())
                    launch { snackbar.showSnackbar(message) }
                }
            }
        }
    }
    return prompts
}

/** The log sheet's open state, owned by [MainShell] (💨 lives in the bar), opened and closed from the tabs. */
private class LogSheetOpen(
    val entry: LogEntry?,
    val pick: CosmeticPick?,
    private val onOpen: (LogEntry, CosmeticPick?) -> Unit,
    val close: () -> Unit,
) {
    fun open(entry: LogEntry) = onOpen(entry, null)

    /** The Store's "Log with it". */
    fun openWith(pick: CosmeticPick) = onOpen(LogEntry.STORE, pick)
}

/**
 * [LogSheetOpen.entry] says where the open sheet came from (null while closed), saved as its wire name: a String
 * restores everywhere. The pick isn't saved: the log draft holds it by the time the process can die. [beforeOpen]
 * clears the way to the Map tab.
 */
@Composable
private fun rememberLogSheetOpen(beforeOpen: () -> Unit): LogSheetOpen {
    var entryWire by rememberSaveable { mutableStateOf<String?>(null) }
    var pick by remember { mutableStateOf<CosmeticPick?>(null) }
    return LogSheetOpen(
        entry = LogEntry.entries.firstOrNull { it.wireName == entryWire },
        pick = pick,
        onOpen = { entry, item ->
            beforeOpen()
            pick = item
            entryWire = entry.wireName
        },
        close = { entryWire = null },
    )
}

/**
 * The shell's side of the Feed (`15-feed`): [returnPending] while a fart opened from it shows on the Map ([goBack]
 * returns, journey decision 5), [reselects] counts taps on the already shown Feed tab (each scrolls it to the top), and
 * [showEveryone] asks the Map once for the Everyone filter ("Find people on the map").
 */
@Stable
private class FeedHandOff(
    private val navController: NavHostController,
    private val profiles: UserProfileHandOff,
    private val openOnMap: (FartLink) -> Unit,
) {
    var returnPending by mutableStateOf(false)
        private set
    var reselects by mutableIntStateOf(0)
        private set
    var showEveryone by mutableStateOf(false)
        private set

    fun openFart(link: FartLink) {
        profiles.clear()
        returnPending = true
        openOnMap(link)
    }

    fun goBack() {
        returnPending = false
        navController.switchTab(TabRoute.Feed)
    }

    fun clearReturn() {
        returnPending = false
    }

    fun reselect() {
        reselects++
    }

    fun findPeople() {
        showEveryone = true
        navController.switchTab(TabRoute.Map)
    }

    fun everyoneShown() {
        showEveryone = false
    }
}

/** Anywhere but the Map tab, the way back to the Feed is gone. */
@Composable
private fun rememberFeedHandOff(
    navController: NavHostController,
    onMapTab: Boolean,
    profiles: UserProfileHandOff,
    openOnMap: (FartLink) -> Unit,
): FeedHandOff {
    val currentOpenOnMap by rememberUpdatedState(openOnMap)
    val handOff = remember(navController) { FeedHandOff(navController, profiles) { currentOpenOnMap(it) } }
    LaunchedEffect(onMapTab) { if (!onMapTab) handOff.clearReturn() }
    return handOff
}

/** A fart opened from someone's profile: the profile to push again once [fartId]'s sheet closes (or on Back). */
private data class ProfileReturn(val route: UserProfileRoute, val fartId: String)

/**
 * The shell's side of someone's profile: the [pending] way back, a row's fart opening on the Map ([openFart]) and
 * going back to the profile ([goBack]).
 */
@Stable
private class UserProfileHandOff(
    private val navController: NavHostController,
    private val openOnMap: (FartLink) -> Unit,
) {
    var pending by mutableStateOf<ProfileReturn?>(null)
        private set

    fun clear() {
        pending = null
    }

    /** The profile goes without saving its state (its listeners stop); it is pushed fresh on the way back. */
    fun openFart(route: UserProfileRoute, fartId: String) {
        navController.popBackStack()
        pending = ProfileReturn(route, fartId)
        openOnMap(FartLink(fartId, DeepLinkOrigin.UserProfile))
    }

    fun goBack() {
        val back = pending ?: return
        pending = null
        navController.pushProfile(back.route.copy(returning = true))
    }
}

/** Anywhere but the Map tab, the way back to a profile is gone (a tab switch, or the profile itself again). */
@Composable
private fun rememberProfileHandOff(
    navController: NavHostController,
    onMapTab: Boolean,
    openOnMap: (FartLink) -> Unit,
): UserProfileHandOff {
    val currentOpenOnMap by rememberUpdatedState(openOnMap)
    val handOff = remember(navController) { UserProfileHandOff(navController) { currentOpenOnMap(it) } }
    LaunchedEffect(onMapTab) { if (!onMapTab) handOff.clear() }
    return handOff
}

/** Where the shell's events lead: a restored log, the logged card's fart, someone's profile or the Profile tab. */
private class ShellNav(
    private val navController: NavHostController,
    val openRestoredLog: () -> Unit,
    private val openOnMap: (FartLink) -> Unit,
) {
    fun viewFart(fartId: String) = openOnMap(FartLink(fartId, DeepLinkOrigin.LoggedCard))

    fun openUser(uid: String, source: AnalyticsEvent.ProfileSource) =
        navController.pushProfile(UserProfileRoute(uid, source.wireName))

    fun openOwnProfile() = navController.switchTab(TabRoute.Profile)

    fun openLists(route: FollowListsRoute) = navController.pushLists(route)
}

/** The tabs and pushed screens, with the hand-offs between them (logged fart, "View on Map", deep links). */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ShellNavHost(
    navController: NavHostController,
    onAction: (MainShellAction) -> Unit,
    prompts: MapPrompts,
    deepLinks: DeepLinkInbox,
    log: LogSheetOpen,
    confirmation: (@Composable (Modifier) -> Unit)?,
    loggedOpen: FartLink?,
    onLoggedOpenConsume: () -> Unit,
    onOpenOwnFart: (String) -> Unit,
    profiles: UserProfileHandOff,
    feed: FeedHandOff,
) {
    var lastLogged by remember { mutableStateOf<LoggedFart?>(null) }
    var mapOpen by rememberDeepLinkHandOff(deepLinks, navController, log.entry != null, feed::clearReturn)
    val store = remember(navController) { StoreHandOff { navController.switchTab(TabRoute.Store) } }
    val onLogged: (LoggedFart) -> Unit = { logged ->
        lastLogged = logged
        log.close()
        prompts.onLogged()
        onAction(MainShellAction.LogHandedOff(logged))
    }
    NavHost(
        navController = navController,
        startDestination = TabRoute.default,
        modifier = Modifier.fillMaxSize(),
    ) {
        composable<TabRoute.Map> {
            // Composed before the map, so an open sheet's own Back handling goes first.
            BackHandler(enabled = profiles.pending != null, onBack = profiles::goBack)
            BackHandler(enabled = feed.returnPending && profiles.pending == null, onBack = feed::goBack)
            LogSheetHost(log.entry, pick = log.pick, onClose = log.close, onFinish = onLogged) { adjust, onAdjustMove ->
                MapRoute(
                    modifier = Modifier.reportsActivity(prompts, onAction),
                    onCameraChange = prompts::onCameraChange,
                    onOpenLogFart = { log.open(LogEntry.MAP_EMPTY) },
                    onOpenProfile = { navController.switchTab(TabRoute.Profile) },
                    onOpenSettings = { navController.navigate(SettingsRoute) },
                    onOpenStore = store::openAt,
                    logged = lastLogged,
                    onLoggedConsume = { lastLogged = null },
                    showEveryone = feed.showEveryone,
                    onShowEveryoneConsume = feed::everyoneShown,
                    openFart = mapOpen ?: loggedOpen,
                    onOpenFartConsume = { onLoggedOpenConsume().also { mapOpen = null } },
                    bottomCard = confirmation,
                    onMapTap = { prompts.onTouch().also { onAction(MainShellAction.DismissConfirmation) } },
                    leash = adjust?.leash,
                    leashStart = adjust?.start,
                    onLeashCamera = onAdjustMove,
                    onOpenUser = { onAction(MainShellAction.OpenUser(it, AnalyticsEvent.ProfileSource.MAP_SHEET)) },
                    returnOnClose = profiles.pending?.fartId,
                    onReturn = profiles::goBack,
                    onCalmChange = prompts.onMapCalmChange,
                    onFartOpenChange = prompts.onFartOpenChange,
                )
            }
        }
        feedTab(
            navController = navController,
            feed = feed,
            onOpenUser = { onAction(MainShellAction.OpenUser(it, AnalyticsEvent.ProfileSource.FEED)) },
            onOpenLog = { log.open(LogEntry.FEED_EMPTY) },
            onOpenStore = store::openAt,
        )
        storeTab(store, onLogWith = log::openWith)
        profileTab(navController, onOpenFart = onOpenOwnFart, onOpenLog = { log.open(LogEntry.PROFILE_EMPTY) })
        profileScreens(navController)
        userProfile(navController, onOpenFart = profiles::openFart, onOpenStore = store::openAt)
        followLists(navController)
    }
}

/**
 * Pushes [route], unless the same list is already on top (a double tap). My lists open on another tab (a Followers
 * push while Following shows) are replaced, so the push lands on its tab.
 */
private fun NavHostController.pushLists(route: FollowListsRoute) {
    val top = currentBackStackEntry
    val current = top?.takeIf { it.destination.hasRoute(FollowListsRoute::class) }?.toRoute<FollowListsRoute>()
    when {
        current == route -> Unit
        current?.theirUid == route.theirUid -> {
            popBackStack()
            navigate(route)
        }
        else -> navigate(route)
    }
}

/** Pushes [route], unless that person's profile is already on top (a double tap, or their push while it's open). */
private fun NavHostController.pushProfile(route: UserProfileRoute) {
    val top = currentBackStackEntry
    val open = top?.destination?.hasRoute(UserProfileRoute::class) == true && top.toRoute<UserProfileRoute>().uid == route.uid
    if (!open) navigate(route)
}

/** Someone's profile, pushed over the current tab: Back pops it; "See in Store" swaps it for the Store tab. */
private fun NavGraphBuilder.userProfile(
    navController: NavHostController,
    onOpenFart: (UserProfileRoute, String) -> Unit,
    onOpenStore: (String) -> Unit,
) {
    composable<UserProfileRoute> { entry ->
        val route = entry.toRoute<UserProfileRoute>()
        UserProfileHost(
            uid = route.uid,
            source = AnalyticsEvent.ProfileSource.fromWire(route.source),
            returning = route.returning,
            onClose = { navController.popBackStack() },
            onOpenFart = { fartId -> onOpenFart(route, fartId) },
            onOpenStore = { avatarId ->
                navController.popBackStack()
                onOpenStore(avatarId)
            },
            onOpenFollowing = {
                navController.pushLists(FollowListsRoute(theirUid = route.uid, tab = FollowTab.FOLLOWING.wireName))
            },
        )
    }
}

/** The Profile tab: My profile, with its ways to the Store, Settings, a fart on the Map, the log and my lists. */
private fun NavGraphBuilder.profileTab(
    navController: NavHostController,
    onOpenFart: (String) -> Unit,
    onOpenLog: () -> Unit,
) {
    composable<TabRoute.Profile> {
        ProfileRoute(
            onOpenStore = { navController.switchTab(TabRoute.Store) },
            onOpenSettings = { navController.navigate(SettingsRoute) },
            onOpenFart = onOpenFart,
            onOpenLog = onOpenLog,
            onOpenLists = { tab -> navController.pushLists(FollowListsRoute(tab = tab.wireName)) },
        )
    }
}

/** The lists page: Back pops it; a row pushes that person's profile over it (source list). */
private fun NavGraphBuilder.followLists(navController: NavHostController) {
    composable<FollowListsRoute> { entry ->
        val route = entry.toRoute<FollowListsRoute>()
        FollowListsHost(
            theirUid = route.theirUid,
            tab = FollowTab.fromWire(route.tab),
            onClose = { navController.popBackStack() },
            onOpenProfile = { uid ->
                navController.pushProfile(
                    UserProfileRoute(uid, AnalyticsEvent.ProfileSource.LIST.wireName)
                )
            },
        )
    }
}

/**
 * Takes each tapped follow push (follow-graph decision 5), someone's profile or my Followers list, once the shell is
 * shown and the log sheet is closed, and consumes it.
 */
@Composable
private fun SocialPushHandOff(
    deepLinks: DeepLinkInbox,
    navController: NavHostController,
    logOpen: Boolean,
    onOpen: (SocialLink) -> Unit,
) {
    val isLogOpen by rememberUpdatedState(logOpen)
    val currentOnOpen by rememberUpdatedState(onOpen)
    LaunchedEffect(deepLinks, navController) {
        deepLinks.social.filterNotNull().collect { link ->
            navController.currentBackStackEntryFlow.first()
            snapshotFlow { isLogOpen }.first { !it }
            currentOnOpen(link)
            deepLinks.consume(link)
        }
    }
}

/**
 * Takes each pending deep link while the shell is shown: switches to the Map tab, holds the link in the returned state
 * until the map takes it (it sets the state back to null) and consumes it from the inbox (STORY-01-08-04). [onOpen]
 * runs as a link opens: a link isn't something the Feed opened, so Back on the Map no longer returns there.
 */
@Composable
private fun rememberDeepLinkHandOff(
    deepLinks: DeepLinkInbox,
    navController: NavHostController,
    logOpen: Boolean,
    onOpen: () -> Unit,
): MutableState<FartLink?> {
    val open = remember { mutableStateOf<FartLink?>(null) }
    val isLogOpen by rememberUpdatedState(logOpen)
    val currentOnOpen by rememberUpdatedState(onOpen)
    LaunchedEffect(deepLinks, navController) {
        deepLinks.pending.filterNotNull().collect { link ->
            // Waits for the NavHost to set its graph (a cold start has the link before the first layout) and for the
            // log sheet to close: the link never interrupts a draft.
            navController.currentBackStackEntryFlow.first()
            snapshotFlow { isLogOpen }.first { !it }
            currentOnOpen()
            open.value = link
            navController.switchTab(TabRoute.Map)
            deepLinks.consume(link)
        }
    }
    return open
}

/**
 * The Feed tab (`15-feed`): "View on Map" goes through [feed] (Back returns here), an author opens their profile
 * ([onOpenUser]), and the empty states open the log sheet ([onOpenLog]), the Map, or the Map on Everyone.
 */
private fun NavGraphBuilder.feedTab(
    navController: NavHostController,
    feed: FeedHandOff,
    onOpenUser: (String) -> Unit,
    onOpenLog: () -> Unit,
    onOpenStore: (String) -> Unit,
) {
    composable<TabRoute.Feed> {
        FeedRoute(
            onOpenOnMap = feed::openFart,
            onOpenUser = onOpenUser,
            onOpenLog = onOpenLog,
            onOpenMap = { navController.switchTab(TabRoute.Map) },
            onFindPeople = feed::findPeople,
            scrollToTopSignal = feed.reselects,
            onOpenStore = onOpenStore,
        )
    }
}

/** The full screens pushed from the Profile tab: Settings, what it opens and the component gallery. */
private fun NavGraphBuilder.profileScreens(navController: NavHostController) {
    composable<SettingsRoute> {
        SettingsHost(
            onClose = { navController.popBackStack() },
            onOpenFollowing = { navController.pushLists(FollowListsRoute(tab = FollowTab.FOLLOWING.wireName)) },
            onOpenBlockedPeople = { navController.navigate(BlockedPeopleRoute) },
            onOpenDeleteAccount = { navController.navigate(DeleteAccountRoute) },
            onOpenComponentGallery = { navController.navigate(ComponentGalleryRoute) },
        )
    }
    composable<BlockedPeopleRoute> {
        BlockedPeopleHost(
            onClose = { navController.popBackStack() },
            onOpenProfile = { uid ->
                navController.pushProfile(UserProfileRoute(uid, AnalyticsEvent.ProfileSource.LIST.wireName))
            },
        )
    }
    composable<DeleteAccountRoute> { DeleteAccountHost(onClose = { navController.popBackStack() }) }
    composable<ComponentGalleryRoute> { ComponentGalleryScreen(onBack = { navController.popBackStack() }) }
}

/**
 * The shell events: snackbars, and where the others lead ([ShellNav]): "View" on the logged card, "Open" on a restored
 * log's snackbar, and someone's (or the viewer's own) profile.
 */
@Composable
private fun ShellEffects(
    state: MainShellState,
    onAction: (MainShellAction) -> Unit,
    events: Flow<MainShellEvent>,
    snackbar: SnackbarHostState,
    nav: ShellNav,
) {
    LoggedSharePreview(state, onAction, snackbar)
    val currentNav by rememberUpdatedState(nav)
    LaunchedEffect(events) {
        events.collect { event ->
            // Launched, so a showing snackbar never holds back the collector (the host queues the messages).
            when (event) {
                is MainShellEvent.OpenLogged -> currentNav.viewFart(event.fartId)
                is MainShellEvent.OpenUserProfile -> currentNav.openUser(event.uid, event.source)
                MainShellEvent.OpenOwnProfile -> currentNav.openOwnProfile()
                MainShellEvent.OpenMyFollowers -> currentNav.openLists(
                    FollowListsRoute(tab = FollowTab.FOLLOWERS.wireName)
                )
                MainShellEvent.FartRejectedRestored -> launch {
                    val result = snackbar.showSnackbar(
                        message = getString(Res.string.log_rejected_restored),
                        actionLabel = getString(Res.string.log_rejected_open),
                    )
                    if (result == SnackbarResult.ActionPerformed) currentNav.openRestoredLog()
                }
                else -> event.messageResource()?.let { message -> launch { snackbar.showSnackbar(getString(message)) } }
            }
        }
    }
}

/** The share preview opened from the logged card (share-fart screen decision 2). */
@Composable
private fun LoggedSharePreview(
    state: MainShellState,
    onAction: (MainShellAction) -> Unit,
    snackbar: SnackbarHostState,
) {
    // Before the early returns: the "shared" line is launched as the preview closes, which ends the preview's part.
    val scope = rememberCoroutineScope()
    val sharedLine = stringResource(Res.string.share_shared)
    val logged = state.confirmation?.logged ?: return
    if (!state.sharingLogged) return
    SharePreviewRoute(
        subject = ShareSubject(
            avatarId = logged.avatarId,
            flavorStep = logged.flavorStep,
            intensity = logged.intensity,
            description = logged.description,
            loggedAtEpochMs = logged.loggedAtEpochMs,
        ),
        surface = ShareSurface.POST_LOG,
        onDismiss = { onAction(MainShellAction.ShareLogged(open = false)) },
        onShareComplete = { scope.launch { snackbar.showSnackbar(sharedLine) } },
    )
}

/** The logged card as the map's bottom-slot content, or null while there is none. */
private fun loggedCardSlot(
    state: MainShellState,
    onAction: (MainShellAction) -> Unit,
): (@Composable (Modifier) -> Unit)? = if (state.confirmation == null) {
    null
} else {
    { cardModifier -> LoggedConfirmationCard(state, onAction, cardModifier) }
}

/**
 * The logged card over the map's bottom slot (`10-log-fart/screens/logged-confirmation.md`): the voice line, and the
 * one question that may grow out of it. Drawn only while [MainShellState.confirmation] is set.
 */
@Composable
private fun LoggedConfirmationCard(
    state: MainShellState,
    onAction: (MainShellAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val confirmation = state.confirmation ?: return
    val logged = confirmation.logged
    val first = confirmation.line == LoggedConfirmation.FIRST_LINE
    val line = when {
        logged.queuedOffline -> stringResource(Res.string.logged_offline)
        first -> stringResource(Res.string.logged_line_first)
        else -> stringResource(loggedLines[(confirmation.line - 1).mod(loggedLines.size)])
    }
    val detail = if (first && !logged.queuedOffline) {
        stringResource(Res.string.logged_line_first_sub)
    } else {
        stringResource(
            Res.string.logged_detail,
            stringResource(flavorNames[(logged.flavorStep - 1).coerceIn(flavorNames.indices)]),
            stringResource(visibilityNames.getValue(logged.visibility)),
        )
    }
    val question = loggedQuestion(state)
    LoggedCard(
        avatar = avatarGlyph(logged.avatarId),
        line = line,
        detail = detail,
        viewLabel = stringResource(Res.string.logged_view),
        onView = { onAction(MainShellAction.ViewLogged) },
        onDismiss = { onAction(MainShellAction.DismissConfirmation) },
        modifier = modifier,
        offline = logged.queuedOffline,
        autoHideMs = if (state.sharingLogged) null else LoggedConfirmation.AUTO_HIDE_MS,
        shareLabel = stringResource(Res.string.share_action),
        onShare = { onAction(MainShellAction.ShareLogged(open = true)) },
        question = question,
        onConfirm = {
            onAction(
                if (state.showNotificationPrompt) {
                    MainShellAction.AcceptNotificationPrompt
                } else {
                    MainShellAction.AcceptLinkNudge
                },
            )
        },
    )
}

/** The one question that may grow out of the logged card: the notification soft-ask or the link question. */
@Composable
private fun loggedQuestion(state: MainShellState): LoggedCardQuestion? {
    return when {
        state.showNotificationPrompt -> LoggedCardQuestion(
            emoji = "🔔", // strings-ok: decorative emoji
            title = stringResource(Res.string.notification_prompt_title),
            body = stringResource(Res.string.notification_prompt_body),
            confirm = stringResource(Res.string.notification_prompt_confirm),
            dismiss = stringResource(Res.string.notification_prompt_dismiss),
            busy = state.notificationPrompt == NotificationPrompt.ASKING,
        )
        state.showLinkNudge -> LoggedCardQuestion(
            emoji = "🔗", // strings-ok: decorative emoji
            title = stringResource(Res.string.link_nudge_title),
            body = stringResource(Res.string.link_nudge_body),
            confirm = stringResource(Res.string.link_nudge_confirm),
            dismiss = stringResource(Res.string.link_nudge_dismiss),
            busy = state.linkNudge == LinkNudge.LINKING,
        )
        else -> null
    }
}

private val loggedLines = listOf(
    Res.string.logged_line_1,
    Res.string.logged_line_2,
    Res.string.logged_line_3,
    Res.string.logged_line_4,
    Res.string.logged_line_5,
    Res.string.logged_line_6,
    Res.string.logged_line_7,
    Res.string.logged_line_8,
)

private val flavorNames = listOf(
    Res.string.log_flavor_1,
    Res.string.log_flavor_2,
    Res.string.log_flavor_3,
    Res.string.log_flavor_4,
    Res.string.log_flavor_5,
)

private val visibilityNames = mapOf(
    VisibilityMode.PUBLIC to Res.string.log_visibility_public,
    VisibilityMode.FOLLOWERS to Res.string.log_visibility_followers,
    VisibilityMode.PRIVATE to Res.string.log_visibility_private,
)

/** The plain snackbar for an event; null for the ones handled above (they open something or carry an action). */
private fun MainShellEvent.messageResource(): StringResource? = when (this) {
    MainShellEvent.FartRejected -> Res.string.log_rejected
    MainShellEvent.FartRejectedRestored, is MainShellEvent.OpenLogged, is MainShellEvent.OpenUserProfile,
    MainShellEvent.OpenOwnProfile, MainShellEvent.OpenMyFollowers -> null
    MainShellEvent.AvatarRejected -> Res.string.avatar_rejected
    MainShellEvent.NotificationChoiceRejected -> Res.string.settings_switch_failed
    MainShellEvent.LinkNudgeLinked -> Res.string.link_card_success
    MainShellEvent.LinkNudgeConflict -> Res.string.link_card_conflict
    is MainShellEvent.LinkNudgeFailed -> error.messageResource()
}

/**
 * The design-system bar (`FartNavBar`, ADR-0031) with 💨 docked in the middle. Tabs are
 * flat destinations, so the selected one is the current destination's tab.
 */
@Composable
private fun TabBar(
    destination: NavDestination?,
    navController: NavHostController,
    onLogFart: () -> Unit,
    onReselectFeed: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val items = tabItems.map { NavItem(label = stringResource(it.label), icon = it.glyph) }
    val selected = tabItems.indexOfFirst { destination?.hasRoute(it.route::class) == true }
    FartNavBar(
        items = items,
        selectedIndex = selected,
        onSelect = { index ->
            if (index == selected && tabItems[index].route == TabRoute.Feed) onReselectFeed()
            navController.switchTab(tabItems[index].route)
        },
        centerAction = {
            LogFartAction(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLogFart()
                },
            )
        },
    )
}

/**
 * Switches to [route]'s tab the way the tab bar does: each tab keeps its own back stack. Reselecting the shown tab
 * pops it to its root instead.
 */
private fun NavHostController.switchTab(route: TabRoute) {
    if (currentDestination?.hasRoute(route::class) == true) {
        popBackStack(route, inclusive = false)
        return
    }
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private val NudgeGap = 8.dp

/**
 * The content padding minus the bar's transparent top strip, so the map runs under 💨's dock. Other tabs and pushed
 * screens keep the full padding.
 */
private fun PaddingValues.underDockStrip(barShown: Boolean): PaddingValues {
    if (!barShown) return this
    val bottom = (calculateBottomPadding() - ComponentSize.fabDockOffset).coerceAtLeast(0.dp)
    return PaddingValues(top = calculateTopPadding(), bottom = bottom)
}

/**
 * Each touch-down inside, observed before children see it and never consumed: the idle nudge's clock. [prompts] also
 * hear whether a finger is down, so nothing slides up under one.
 */
private fun Modifier.reportsActivity(prompts: MapPrompts, onAction: (MainShellAction) -> Unit): Modifier =
    pointerInput(prompts, onAction) {
        try {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    prompts.onMapTouch(event.changes.any { it.pressed })
                    if (event.type == PointerEventType.Press) {
                        prompts.onMapMove()
                        onAction(MainShellAction.MapActivity)
                    }
                }
            }
        } finally {
            prompts.onMapTouch(false)
        }
    }

/** Reports each touch-down anywhere inside before children see it, without taking it from them. */
private fun Modifier.onAnyTouch(enabled: Boolean, onTouch: () -> Unit): Modifier =
    if (!enabled) {
        this
    } else {
        pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) onTouch()
                }
            }
        }
    }
