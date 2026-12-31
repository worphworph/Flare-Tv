package dev.dimension.flare.ui.screen.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRailState
import androidx.compose.material3.WideNavigationRailValue
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.ExperimentalMaterial3AdaptiveNavigationSuiteApi
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.material3.rememberWideNavigationRailState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Bars
import compose.icons.fontawesomeicons.solid.Bell
import compose.icons.fontawesomeicons.solid.Bookmark
import compose.icons.fontawesomeicons.solid.Users
import compose.icons.fontawesomeicons.solid.User
import compose.icons.fontawesomeicons.solid.EllipsisVertical
import compose.icons.fontawesomeicons.solid.ClockRotateLeft
import compose.icons.fontawesomeicons.solid.Gear
import compose.icons.fontawesomeicons.solid.House
import compose.icons.fontawesomeicons.solid.List
import compose.icons.fontawesomeicons.solid.MagnifyingGlass
import compose.icons.fontawesomeicons.solid.Pen
import compose.icons.fontawesomeicons.solid.PenToSquare
import compose.icons.fontawesomeicons.solid.Plus
import compose.icons.fontawesomeicons.solid.Robot
import compose.icons.fontawesomeicons.solid.SquareRss
import dev.dimension.flare.R
import dev.dimension.flare.common.Locale
import dev.dimension.flare.di.koinGet
import dev.dimension.flare.feature.plugin.login.PluginOAuthCallbackCoordinatorV1
import dev.dimension.flare.model.AccountType
import dev.dimension.flare.ui.common.OnNewIntent
import dev.dimension.flare.ui.common.isLoginCallbackDeepLink
import dev.dimension.flare.ui.component.AvatarComponent
import dev.dimension.flare.ui.component.AvatarComponentDefaults
import dev.dimension.flare.ui.component.COMPOSE_FAB_SHARED_KEY
import dev.dimension.flare.ui.component.FAIcon
import dev.dimension.flare.ui.component.FullScreenDialogOverlayHost
import dev.dimension.flare.ui.component.InAppNotificationComponent
import dev.dimension.flare.ui.component.LocalDisplayCornerRadii
import dev.dimension.flare.ui.component.LocalTvNavigation
import dev.dimension.flare.ui.component.LocalTvRailFocus
import dev.dimension.flare.ui.component.LocalFullScreenDialogOverlayHost
import dev.dimension.flare.ui.component.NavigationSuiteScaffold2
import dev.dimension.flare.ui.component.NavigationSuiteScope2
import dev.dimension.flare.ui.component.RichText
import dev.dimension.flare.ui.component.TabIcon
import dev.dimension.flare.ui.component.TopLevelBackStack
import dev.dimension.flare.ui.component.platform.isBigScreen
import dev.dimension.flare.ui.component.rememberDisplayCornerRadii
import dev.dimension.flare.ui.model.UiProfile
import dev.dimension.flare.ui.model.UiStrings
import dev.dimension.flare.ui.model.asText
import dev.dimension.flare.ui.model.asType
import dev.dimension.flare.ui.model.map
import dev.dimension.flare.ui.model.onLoading
import dev.dimension.flare.ui.model.onSuccess
import dev.dimension.flare.ui.model.takeSuccess
import dev.dimension.flare.ui.presenter.HomeTabsPresenter
import dev.dimension.flare.ui.presenter.home.AllNotificationBadgePresenter
import dev.dimension.flare.ui.presenter.home.CanComposePresenter
import dev.dimension.flare.ui.presenter.home.DeepLinkPresenter
import dev.dimension.flare.ui.presenter.home.LoggedInPresenter
import dev.dimension.flare.ui.presenter.home.SecondaryTabsPresenter
import dev.dimension.flare.ui.presenter.home.UserPresenter
import dev.dimension.flare.ui.presenter.invoke
import dev.dimension.flare.ui.presenter.settings.AiAgentEnabledPresenter
import dev.dimension.flare.ui.route.Route
import dev.dimension.flare.ui.route.Router
import dev.dimension.flare.ui.screen.manga.computePodcastBottomClearanceForRoute
import dev.dimension.flare.ui.screen.manga.shouldHideGlobalBottomBarForRoute
import dev.dimension.flare.ui.screen.serviceselect.LocalAndroidChallengeReloginHandler
import dev.dimension.flare.ui.screen.splash.SplashScreen
import kotlinx.coroutines.launch
import moe.tlaster.precompose.molecule.producePresenter
import java.text.BreakIterator

@OptIn(
    ExperimentalMaterial3AdaptiveNavigationSuiteApi::class,
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalSharedTransitionApi::class,
)
@Composable
internal fun HomeScreen(afterInit: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val tv = LocalTvNavigation.current
    val tvRailFocus = remember { FocusRequester() }
    var tvChoicesFromRail by remember { mutableStateOf(false) }
    var tvChoices by remember { mutableStateOf<List<TvAccountAction>?>(null) }
    val state by producePresenter { presenter(uriHandler = uriHandler) }
    // The presenter is retained by a ViewModel, so keep its UI-owned handler current.
    SideEffect {
        state.updateUriHandler(uriHandler)
    }
    val hapticFeedback = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val pluginOAuthCallbacks = remember { koinGet<PluginOAuthCallbackCoordinatorV1>() }
    val challengeReloginHandler = LocalAndroidChallengeReloginHandler.current
    DisposableEffect(challengeReloginHandler, state) {
        challengeReloginHandler?.value = { target ->
            state.navigate(Route.ServiceSelect.Relogin(target))
        }
        onDispose {
            challengeReloginHandler?.value = null
        }
    }
    state.tabs
        .onSuccess { tabs ->
            val currentRoute =
                remember(
                    tabs,
                    state.topLevelBackStack.takeSuccess()?.topLevelKey,
                ) {
                    state.topLevelBackStack.takeSuccess()?.topLevelKey ?: tabs.first().route
                }
            OnNewIntent(
                withOnCreateIntent = true,
            ) {
                it.dataString?.let { url ->
                    when {
                        pluginOAuthCallbacks.canHandle(url) -> {
                            coroutineScope.launch {
                                runCatching { pluginOAuthCallbacks.handle(url, Locale.language) }
                            }
                        }

                        !url.isLoginCallbackDeepLink() -> {
                            state.deeplinkPresenter.handle(url)
                        }
                    }
                }
            }
            LaunchedEffect(Unit) {
                afterInit.invoke()
            }
            val layoutType =
                NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(
                    currentWindowAdaptiveInfoV2(),
                )
            val topLevelBackStack = state.topLevelBackStack.takeSuccess()
            val currentBackStackKey = topLevelBackStack?.currentKey
            val accountItems = state.secondaryTabsState.takeSuccess().orEmpty()
            val profileChoices = accountItems.mapNotNull { account ->
                account.user.takeSuccess()?.takeIf { account.tabs.any { it.title == UiStrings.Me } }?.let { user ->
                    TvAccountAction(user.handle.display, Route.Profile.User(AccountType.Specific(account.accountKey), user.key))
                }
            }
            val followingChoices = accountItems.mapNotNull { account ->
                account.user.takeSuccess()?.takeIf { account.tabs.any { it.title == UiStrings.Me } }?.let { user ->
                    TvAccountAction(user.handle.display, Route.Profile.Following(AccountType.Specific(account.accountKey), user.key))
                }
            }
            // Expose the existing list-manager route directly in the TV rail.
            // The account's real List shortcut is authoritative; no new remote
            // capability or mutation is introduced by this entry.
            val listChoices = accountItems.mapNotNull { account ->
                val route = account.tabs.firstOrNull { it.title == UiStrings.List }?.let(::getDirection) as? Route.Lists.List
                val user = account.user.takeSuccess()
                if (route != null && user != null) TvAccountAction(user.handle.display, route) else null
            }
            val listSelected = listChoices.any { it.route == currentBackStackKey || it.route == currentRoute }
            val bookmarkChoices = accountItems.mapNotNull { account ->
                val route = account.tabs.firstOrNull { it.title == UiStrings.Bookmark }?.let(::getDirection)
                val user = account.user.takeSuccess()
                if (route != null && user != null) TvAccountAction(user.handle.display, route) else null
            }
            val chooseTvAccount: (List<TvAccountAction>, Boolean) -> Unit = { choices, fromRail ->
                tvChoicesFromRail = fromRail
                when (choices.size) {
                    0 -> state.openDrawer()
                    1 -> if (fromRail) state.navigateTvRail(choices.single().route) else state.navigate(choices.single().route)
                    else -> tvChoices = choices
                }
            }
            val underlyingBackStackKey =
                topLevelBackStack?.backStack?.let { stack ->
                    stack.getOrNull(stack.lastIndex - 1)
                }
            val fullScreenDialogOverlayHost = remember { FullScreenDialogOverlayHost() }
            val displayCornerRadii = rememberDisplayCornerRadii()
            val isComposeFabTargetVisible =
                fullScreenDialogOverlayHost.isSharedBoundsTargetVisible(COMPOSE_FAB_SHARED_KEY)
            val useSharedFabTransform =
                fullScreenDialogOverlayHost.isSharedBoundsActive(COMPOSE_FAB_SHARED_KEY)
            val isOpeningComposeFromHome =
                currentBackStackKey == Route.Compose.New && underlyingBackStackKey is Route.Home
            val hideGlobalBottomBar = shouldHideGlobalBottomBarForRoute(currentBackStackKey)
            val podcastBottomClearance =
                computePodcastBottomClearanceForRoute(
                    route = currentBackStackKey,
                    isBigScreen = isBigScreen(),
                )
            val showPhoneFab =
                !tv && state.canComposeState.takeSuccess() == true &&
                    (currentBackStackKey is Route.Home || isOpeningComposeFromHome) &&
                    !isComposeFabTargetVisible
            val homeUriHandler =
                remember {
                    object : UriHandler {
                        override fun openUri(uri: String) {
                            state.deeplinkPresenter.handle(uri)
                        }
                    }
                }
            CompositionLocalProvider(
                LocalFullScreenDialogOverlayHost provides fullScreenDialogOverlayHost,
                LocalDisplayCornerRadii provides displayCornerRadii,
                LocalUriHandler provides homeUriHandler,
                LocalScrollToTopRegistry provides state.scrollToTopRegistry,
                LocalTvRailFocus provides tvRailFocus.takeIf { tv },
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    NavigationSuiteScaffold2(
                        wideNavigationRailState = state.wideNavigationRailState,
                        modifier = Modifier.fillMaxSize(),
                        layoutType = layoutType,
                        hideBottomBar = hideGlobalBottomBar,
                        podcastBottomClearance = podcastBottomClearance,
                        showFab = showPhoneFab,
                        useSharedFabTransform = useSharedFabTransform,
                        onFabClicked = {
                            state.navigate(Route.Compose.New)
                        },
                        navigationSuiteColors =
                            NavigationSuiteDefaults.colors(
                                navigationBarContainerColor = MaterialTheme.colorScheme.surface,
                            ),
                        railHeader = {
                            if (layoutType == NavigationSuiteType.NavigationRail) {
                                IconButton(
                                    onClick = {
                                        if (tv && profileChoices.isNotEmpty()) chooseTvAccount(profileChoices, false)
                                        else state.openDrawer()
                                    },
                                    modifier =
                                        Modifier
                                            .padding(
                                                horizontal = 24.dp,
                                            ).padding(top = 12.dp, bottom = 4.dp),
                                ) {
                                    if (tv) {
                                        val account = accountItems.singleOrNull()?.user?.takeSuccess()
                                        if (account != null) DrawerAccountAvatar(account)
                                        else FAIcon(FontAwesomeIcons.Solid.User, contentDescription = stringResource(R.string.tv_profile))
                                    } else {
                                        FAIcon(
                                            imageVector = FontAwesomeIcons.Solid.Bars,
                                            contentDescription = stringResource(R.string.open_navigation_menu),
                                        )
                                    }
                                }

                                if (!tv && layoutType == NavigationSuiteType.NavigationRail &&
                                    state.canComposeState.takeSuccess() == true
                                ) {
                                    SharedTransitionLayout {
                                        AnimatedContent(
                                            state.wideNavigationRailState.currentValue,
                                            modifier = Modifier.padding(horizontal = 20.dp),
                                        ) { railState ->
                                            when (railState) {
                                                WideNavigationRailValue.Collapsed -> {
                                                    FloatingActionButton(
                                                        onClick = {
                                                            state.navigate(Route.Compose.New)
                                                        },
                                                        elevation =
                                                            FloatingActionButtonDefaults.elevation(
                                                                defaultElevation = 0.dp,
                                                            ),
                                                        modifier =
                                                            Modifier
                                                                .sharedElement(
                                                                    rememberSharedContentState(key = "compose"),
                                                                    animatedVisibilityScope = this@AnimatedContent,
                                                                ),
                                                    ) {
                                                        FAIcon(
                                                            imageVector = FontAwesomeIcons.Solid.Pen,
                                                            contentDescription = stringResource(id = R.string.compose_title),
                                                        )
                                                    }
                                                }

                                                WideNavigationRailValue.Expanded -> {
                                                    ExtendedFloatingActionButton(
                                                        onClick = {
                                                            state.navigate(Route.Compose.New)
                                                        },
                                                        icon = {
                                                            FAIcon(
                                                                imageVector = FontAwesomeIcons.Solid.Pen,
                                                                contentDescription =
                                                                    stringResource(
                                                                        id = R.string.compose_title,
                                                                    ),
                                                            )
                                                        },
                                                        text = {
                                                            Text(text = stringResource(id = R.string.compose_title))
                                                        },
                                                        elevation =
                                                            FloatingActionButtonDefaults.elevation(
                                                                defaultElevation = 0.dp,
                                                            ),
                                                        modifier =
                                                            Modifier
                                                                .fillMaxWidth()
                                                                .sharedElement(
                                                                    rememberSharedContentState(key = "compose"),
                                                                    animatedVisibilityScope = this@AnimatedContent,
                                                                ),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        navigationSuiteItems = {
                            if (tv && state.wideNavigationRailState.currentValue == WideNavigationRailValue.Collapsed) {
                                tvRailItem(currentBackStackKey is Route.Home, R.string.home_tab_home_title, FontAwesomeIcons.Solid.House, focus = tvRailFocus.takeIf { currentBackStackKey is Route.Home }) {
                                    if (currentBackStackKey is Route.Home) state.scrollToTopRegistry.scrollToTop()
                                    else state.navigateTvRail(Route.Home)
                                }
                                tvRailItem(followingChoices.any { it.route == currentBackStackKey }, R.string.following_title, FontAwesomeIcons.Solid.Users, followingChoices.isNotEmpty(), focus = tvRailFocus.takeIf { followingChoices.any { choice -> choice.route == currentBackStackKey } }) {
                                    chooseTvAccount(followingChoices, true)
                                }
                                tvRailItem(listSelected, R.string.home_tab_list_title, FontAwesomeIcons.Solid.List, listChoices.isNotEmpty(), focus = tvRailFocus.takeIf { listSelected }) {
                                    chooseTvAccount(listChoices, true)
                                }
                                if (tabs.contains(HomeTabsPresenter.State.HomeTabs.Discover)) {
                                    tvRailItem(currentBackStackKey is Route.Discover, R.string.home_tab_discover_title, FontAwesomeIcons.Solid.MagnifyingGlass, focus = tvRailFocus.takeIf { currentBackStackKey is Route.Discover }) {
                                        state.navigateTvRail(Route.Discover)
                                    }
                                }
                                if (tabs.contains(HomeTabsPresenter.State.HomeTabs.Notifications)) {
                                    tvRailItem(currentBackStackKey is Route.Notification, R.string.tv_alerts, FontAwesomeIcons.Solid.Bell, focus = tvRailFocus.takeIf { currentBackStackKey is Route.Notification }) {
                                        state.navigateTvRail(Route.Notification)
                                    }
                                }
                                tvRailItem(bookmarkChoices.any { it.route == currentBackStackKey }, R.string.home_tab_bookmarks_title, FontAwesomeIcons.Solid.Bookmark, bookmarkChoices.isNotEmpty(), focus = tvRailFocus.takeIf { bookmarkChoices.any { choice -> choice.route == currentBackStackKey } }) {
                                    chooseTvAccount(bookmarkChoices, true)
                                }
                                tvRailItem(false, R.string.tv_more, FontAwesomeIcons.Solid.EllipsisVertical) { state.openDrawer() }
                            } else if (!tv) {
                            tabs.forEach { tab ->
                                item(
                                    selected = currentRoute == tab.route,
                                    onClick = {
                                        if (currentRoute == tab.route) {
                                            state.scrollToTopRegistry.scrollToTop()
                                        } else {
                                            state.navigate(tab.route)
                                        }
                                    },
                                    icon = {
                                        FAIcon(
                                            imageVector = tab.icon,
                                            contentDescription = stringResource(id = tab.title),
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(id = tab.title),
                                        )
                                    },
                                    badge =
                                        if (tab == HomeTabsPresenter.State.HomeTabs.Notifications) {
                                            {
                                                if (state.notificationState.count > 0) {
                                                    Badge {
                                                        Text(text = state.notificationState.count.toString())
                                                    }
                                                }
                                            }
                                        } else {
                                            null
                                        },
                                    onLongClick =
                                        if (tab == HomeTabsPresenter.State.HomeTabs.Home) {
                                            {
                                                hapticFeedback.performHapticFeedback(
                                                    HapticFeedbackType.LongPress,
                                                )
                                                state.navigate(Route.AccountSelection)
                                            }
                                        } else {
                                            null
                                        },
                                )
                            }
                            }
                        },
                        secondaryItems = {
                            if (tv && state.canComposeState.takeSuccess() == true) {
                                tvRailItem(currentRoute is Route.Compose.New, R.string.compose_title, FontAwesomeIcons.Solid.Pen) {
                                    state.navigate(Route.Compose.New)
                                }
                            }
                            if (layoutType != NavigationSuiteType.NavigationBar) {
                                item(
                                    selected = currentRoute is Route.DraftBox,
                                    onClick = {
                                        state.navigate(Route.DraftBox)
                                    },
                                    icon = {
                                        FAIcon(
                                            imageVector = FontAwesomeIcons.Solid.PenToSquare,
                                            contentDescription = stringResource(id = R.string.draft_box_title),
                                        )
                                    },
                                    label = {
                                        Text(text = stringResource(id = R.string.draft_box_title))
                                    },
                                )
                                item(
                                    selected = currentRoute is Route.Rss.Sources,
                                    onClick = {
                                        state.navigate(Route.Rss.Sources)
                                    },
                                    icon = {
                                        FAIcon(
                                            imageVector = FontAwesomeIcons.Solid.SquareRss,
                                            contentDescription = stringResource(id = R.string.settings_rss_management_title),
                                        )
                                    },
                                    label = {
                                        Text(text = stringResource(id = R.string.settings_rss_management_title))
                                    },
                                )
                                item(
                                    selected = currentRoute is Route.Settings.LocalHistory,
                                    onClick = {
                                        state.navigate(Route.Settings.LocalHistory)
                                    },
                                    icon = {
                                        FAIcon(
                                            imageVector = FontAwesomeIcons.Solid.ClockRotateLeft,
                                            contentDescription = stringResource(id = R.string.settings_local_history_title),
                                        )
                                    },
                                    label = {
                                        Text(text = stringResource(id = R.string.settings_local_history_title))
                                    },
                                )
                                if (state.aiAgentEnabled) {
                                    item(
                                        selected = currentRoute is Route.Settings.AgentHistory,
                                        onClick = {
                                            state.navigate(Route.Settings.AgentHistory)
                                        },
                                        icon = {
                                            FAIcon(
                                                imageVector = FontAwesomeIcons.Solid.Robot,
                                                contentDescription = stringResource(id = R.string.agent_history_title),
                                            )
                                        },
                                        label = {
                                            Text(text = stringResource(id = R.string.agent_history_title))
                                        },
                                    )
                                }
                            }
                            state.secondaryTabsState.onSuccess { secondaryTabs ->
                                secondaryTabs.forEach { item ->
                                    expandableItem(
                                        icon = {
                                            item.user.onSuccess {
                                                DrawerAccountAvatar(it)
                                            }
                                        },
                                        label = {
                                            Column {
                                                item.user.onSuccess {
                                                    RichText(it.name)
                                                    Text(
                                                        it.handle.display,
                                                        style = MaterialTheme.typography.bodySmall,
                                                    )
                                                }
                                            }
                                        },
                                        children = {
                                            item.tabs.forEach {
                                                val direction = getDirection(it)
                                                if (direction != null) {
                                                    item(
                                                        selected = currentRoute == direction,
                                                        onClick = {
                                                            if (currentRoute == direction) {
                                                                state.scrollToTopRegistry.scrollToTop()
                                                            } else {
                                                                state.navigate(direction)
                                                            }
                                                        },
                                                        icon = {
                                                            TabIcon(
                                                                icon = it.icon.asType(),
                                                                title = it.title.asText(),
                                                                iconOnly = true,
                                                            )
                                                        },
                                                        label = {
                                                            dev.dimension.flare.ui.component.Text(
                                                                text = it.title.asText(),
                                                            )
                                                        },
//                                                badge =
//                                                    if (it is AllNotificationTabItem) {
//                                                        {
//                                                            if (state.notificationState.count > 0) {
//                                                                Badge {
//                                                                    Text(text = state.notificationState.count.toString())
//                                                                }
//                                                            }
//                                                        }
//                                                    } else {
//                                                        null
//                                                    },
                                                    )
                                                }
                                            }
                                        },
                                    )
                                }
                            }
                            addAccountItem { state.navigate(Route.ServiceSelect.Selection) }
                        },
                        footerItems = {
                            if (layoutType == NavigationSuiteType.NavigationBar) {
                                item(
                                    selected = currentRoute is Route.DraftBox,
                                    onClick = {
                                        state.navigate(Route.DraftBox)
                                    },
                                    icon = {
                                        FAIcon(
                                            imageVector = FontAwesomeIcons.Solid.PenToSquare,
                                            contentDescription = stringResource(id = R.string.draft_box_title),
                                        )
                                    },
                                    label = {
                                        Text(text = stringResource(id = R.string.draft_box_title))
                                    },
                                )
                                item(
                                    selected = currentRoute is Route.Rss.Sources,
                                    onClick = {
                                        state.navigate(Route.Rss.Sources)
                                    },
                                    icon = {
                                        FAIcon(
                                            imageVector = FontAwesomeIcons.Solid.SquareRss,
                                            contentDescription = stringResource(id = R.string.settings_rss_management_title),
                                        )
                                    },
                                    label = {
                                        Text(text = stringResource(id = R.string.settings_rss_management_title))
                                    },
                                )
                                item(
                                    selected = currentRoute is Route.Settings.LocalHistory,
                                    onClick = {
                                        state.navigate(Route.Settings.LocalHistory)
                                    },
                                    icon = {
                                        FAIcon(
                                            imageVector = FontAwesomeIcons.Solid.ClockRotateLeft,
                                            contentDescription = stringResource(id = R.string.settings_local_history_title),
                                        )
                                    },
                                    label = {
                                        Text(text = stringResource(id = R.string.settings_local_history_title))
                                    },
                                )
                                if (state.aiAgentEnabled) {
                                    item(
                                        selected = currentRoute is Route.Settings.AgentHistory,
                                        onClick = {
                                            state.navigate(Route.Settings.AgentHistory)
                                        },
                                        icon = {
                                            FAIcon(
                                                imageVector = FontAwesomeIcons.Solid.Robot,
                                                contentDescription = stringResource(id = R.string.agent_history_title),
                                            )
                                        },
                                        label = {
                                            Text(text = stringResource(id = R.string.agent_history_title))
                                        },
                                    )
                                }
                            }
                            item(
                                selected = currentRoute is Route.Settings.Main,
                                onClick = {
                                    state.navigate(Route.Settings.Main)
                                },
                                icon = {
                                    FAIcon(
                                        imageVector = FontAwesomeIcons.Solid.Gear,
                                        contentDescription = stringResource(id = R.string.settings_title),
                                    )
                                },
                                label = {
                                    Text(text = stringResource(id = R.string.settings_title))
                                },
                            )
                        },
                    ) {
                        Router(
                            backStack =
                                state.topLevelBackStack.takeSuccess()?.backStack
                                    ?: remember {
                                        androidx.compose.runtime.mutableStateListOf(
                                            currentRoute,
                                        )
                                    },
                            openDrawer = {
                                state.openDrawer()
                            },
                            navigate = state::navigate,
                            onBack = state::goBack,
                        )
                    }
                    if (tv) tvChoices?.let { choices ->
                        val first = remember { FocusRequester() }
                        AlertDialog(
                            onDismissRequest = { tvChoices = null },
                            title = { Text(text = stringResource(R.string.tv_choose_account)) },
                            text = {
                                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    choices.forEachIndexed { index, choice ->
                                        TextButton(
                                            modifier = Modifier.fillMaxWidth().then(if (index == 0) Modifier.focusRequester(first) else Modifier),
                                            onClick = { tvChoices = null; if (tvChoicesFromRail) state.navigateTvRail(choice.route) else state.navigate(choice.route) },
                                        ) { Text(choice.label) }
                                    }
                                }
                            },
                            confirmButton = {},
                        )
                        LaunchedEffect(choices) { runCatching { first.requestFocus() } }
                    }
                    fullScreenDialogOverlayHost.overlayContent?.invoke()
                    InAppNotificationComponent(
                        modifier = Modifier.align(Alignment.TopCenter),
                        onRelogin = {
                            state.navigate(Route.ServiceSelect.Relogin(it))
                        },
                    )
                }
            }
        }.onLoading {
            SplashScreen()
        }
}

@OptIn(ExperimentalMaterial3AdaptiveNavigationSuiteApi::class)
internal fun NavigationSuiteScope2.addAccountItem(onClick: () -> Unit) {
    item(
        selected = false,
        onClick = onClick,
        inExpandableGroup = true,
        modifier = Modifier.fillMaxWidth(),
        icon = {
            val color = MaterialTheme.colorScheme.primary
            Box(
                modifier =
                    Modifier
                        .size(AvatarComponentDefaults.size)
                        .padding(5.dp)
                        .background(color.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                FAIcon(
                    imageVector = FontAwesomeIcons.Solid.Plus,
                    contentDescription = null,
                    height = 16.dp,
                    tint = color,
                )
            }
        },
        label = {
            Text(
                text = stringResource(R.string.quick_menu_add_account),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleMedium,
            )
        },
    )
}

@Composable
private fun DrawerAccountAvatar(user: UiProfile) {
    if (user.avatar != null) {
        AvatarComponent(user.avatar)
        return
    }
    val initial =
        remember(user.name.innerText, user.handle) {
            val name =
                user.name.innerText
                    .trim()
                    .ifEmpty { user.handle.normalizedRaw }
                    .ifEmpty { "?" }
            val characters = BreakIterator.getCharacterInstance()
            characters.setText(name)
            name.substring(0, characters.next()).uppercase()
        }
    Box(
        modifier =
            Modifier
                .size(AvatarComponentDefaults.size)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f), AvatarComponentDefaults.shape)
                .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
        )
    }
}

private data class TvAccountAction(val label: String, val route: Route)

@OptIn(ExperimentalMaterial3AdaptiveNavigationSuiteApi::class)
private fun NavigationSuiteScope2.tvRailItem(
    selected: Boolean,
    title: Int,
    icon: ImageVector,
    enabled: Boolean = true,
    focus: FocusRequester? = null,
    onClick: () -> Unit,
) {
    item(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        modifier = if (focus != null) Modifier.focusRequester(focus) else Modifier,
        icon = { FAIcon(icon, contentDescription = stringResource(title)) },
        label = { Text(stringResource(title)) },
    )
}

private fun getDirection(data: SecondaryTabsPresenter.Tab): Route? =
    when (val target = data.destination) {
        is SecondaryTabsPresenter.Destination.Route -> {
            Route.from(target.route)
        }

        is SecondaryTabsPresenter.Destination.Timeline -> {
            Route.Timeline(target.tabItem)
        }
    }

private val HomeTabsPresenter.State.HomeTabs.route: Route
    get() =
        when (this) {
            HomeTabsPresenter.State.HomeTabs.Home -> Route.Home
            HomeTabsPresenter.State.HomeTabs.Notifications -> Route.Notification
            HomeTabsPresenter.State.HomeTabs.Discover -> Route.Discover
        }
private val HomeTabsPresenter.State.HomeTabs.title: Int
    get() =
        when (this) {
            HomeTabsPresenter.State.HomeTabs.Home -> R.string.home_tab_home_title
            HomeTabsPresenter.State.HomeTabs.Notifications -> R.string.home_tab_notifications_title
            HomeTabsPresenter.State.HomeTabs.Discover -> R.string.home_tab_discover_title
        }

private val HomeTabsPresenter.State.HomeTabs.icon: ImageVector
    get() =
        when (this) {
            HomeTabsPresenter.State.HomeTabs.Home -> FontAwesomeIcons.Solid.House
            HomeTabsPresenter.State.HomeTabs.Notifications -> FontAwesomeIcons.Solid.Bell
            HomeTabsPresenter.State.HomeTabs.Discover -> FontAwesomeIcons.Solid.MagnifyingGlass
        }

@Composable
private fun presenter(uriHandler: UriHandler) =
    run {
        val currentUriHandler = remember { mutableStateOf(uriHandler) }
        val secondaryTabsPresenter = remember { SecondaryTabsPresenter() }.invoke()
        val loggedInState = remember { LoggedInPresenter() }.invoke()
        val canComposeState = remember { CanComposePresenter() }.invoke()
        val wideNavigationRailState = rememberWideNavigationRailState()
        val tabs =
            remember {
                HomeTabsPresenter()
            }.invoke()
        val scrollToTopRegistry =
            remember {
                ScrollToTopRegistry()
            }
        val notificationState =
            remember {
                AllNotificationBadgePresenter()
            }.invoke()
        val aiAgentEnabledState =
            remember {
                AiAgentEnabledPresenter()
            }.invoke()
        val firstDirection =
            remember(tabs.tabs) {
                tabs.tabs.map {
                    it.first().route
                }
            }
        val topLevelBackStack =
            remember(firstDirection) {
                firstDirection.map {
                    TopLevelBackStack(it)
                }
            }
        val topLevelRoutes =
            remember(tabs.tabs, aiAgentEnabledState.enabled) {
                tabs.tabs.map { state ->
                    state.map { it.route }.toSet() +
                        buildSet {
                            addAll(
                                setOf(
                                    Route.Settings.Main,
                                    Route.DraftBox,
                                    Route.Rss.Sources,
                                    Route.Settings.LocalHistory,
                                ),
                            )
                            if (aiAgentEnabledState.enabled) {
                                add(Route.Settings.AgentHistory)
                            }
                        }
                }
            }
        val scope = rememberCoroutineScope()
        val deeplinkPresenter =
            remember(topLevelBackStack, topLevelRoutes) {
                DeepLinkPresenter(
                    onRoute = {
                        val route = Route.from(it)
                        if (route != null) {
                            navigate(
                                route = route,
                                topLevelBackStack = topLevelBackStack.takeSuccess(),
                                topLevelRoutes = topLevelRoutes.takeSuccess(),
                                wideNavigationRailState = wideNavigationRailState,
                                scope = scope,
                            )
                        }
                    },
                    onLink = {
                        currentUriHandler.value.openUri(it)
                    },
                )
            }.invoke()
        object {
            val secondaryTabsState = secondaryTabsPresenter.items
            val notificationState = notificationState
            val tabs = tabs.tabs
            val scrollToTopRegistry = scrollToTopRegistry
            val deeplinkPresenter = deeplinkPresenter
            val topLevelBackStack = topLevelBackStack
            val wideNavigationRailState = wideNavigationRailState
            val loggedInState = loggedInState.isLoggedIn
            val canComposeState = canComposeState.canCompose
            val aiAgentEnabled = aiAgentEnabledState.enabled

            fun updateUriHandler(uriHandler: UriHandler) {
                currentUriHandler.value = uriHandler
            }

            fun navigate(route: Route) {
                navigate(
                    route = route,
                    topLevelBackStack = topLevelBackStack.takeSuccess(),
                    topLevelRoutes = topLevelRoutes.takeSuccess(),
                    wideNavigationRailState = wideNavigationRailState,
                    scope = scope,
                )
            }

            fun navigateTvRail(route: Route) {
                topLevelBackStack.takeSuccess()?.selectRail(route)
                scope.launch { wideNavigationRailState.collapse() }
            }

            fun goBack() {
                topLevelBackStack.takeSuccess()?.removeLast()
            }

            fun openDrawer() {
                scope.launch {
                    wideNavigationRailState.toggle()
                }
            }
        }
    }

private fun navigate(
    route: Route,
    topLevelBackStack: TopLevelBackStack<Route>?,
    topLevelRoutes: Set<Route>?,
    wideNavigationRailState: WideNavigationRailState,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    if (topLevelBackStack == null) return
    if (topLevelRoutes?.contains(route) == true) {
        topLevelBackStack.addTopLevel(route)
    } else {
        topLevelBackStack.add(route)
    }
    scope.launch {
        wideNavigationRailState.collapse()
    }
}

@Composable
private fun userPresenter(accountType: AccountType) =
    run {
        remember(accountType) { UserPresenter(accountType, null) }.invoke().user
    }

private class ScrollToTopRegistry {
    private val callbacks = mutableSetOf<() -> Unit>()
    private val refreshCallbacks = mutableSetOf<() -> Unit>()
    fun registerRefresh(callback: () -> Unit) { refreshCallbacks.add(callback) }
    fun unregisterRefresh(callback: () -> Unit) { refreshCallbacks.remove(callback) }
    fun refresh() { refreshCallbacks.toList().forEach { it() } }

    fun registerCallback(callback: () -> Unit) {
        callbacks.add(callback)
    }

    fun unregisterCallback(callback: () -> Unit) {
        callbacks.remove(callback)
    }

    fun scrollToTop() {
        callbacks.forEach { it.invoke() }
    }
}

private val LocalScrollToTopRegistry =
    androidx.compose.runtime.staticCompositionLocalOf<ScrollToTopRegistry?> {
        null
    }

@Composable
internal fun rememberHomeRefresh(): () -> Unit {
    val registry = LocalScrollToTopRegistry.current
    return remember(registry) { { if (registry != null) registry.refresh() } }
}

@Composable
internal fun RegisterTabCallback(
    lazyListState: LazyStaggeredGridState,
    onRefresh: () -> Unit,
    onScrollToTop: (() -> Unit)? = null,
    canRefreshAtTop: Boolean = true,
) {
    val onRefreshState by rememberUpdatedState(onRefresh)
    val onScrollToTopState by rememberUpdatedState(onScrollToTop)
    val canRefreshAtTopState by rememberUpdatedState(canRefreshAtTop)
    val tabState = LocalScrollToTopRegistry.current
    if (tabState != null) {
        val scope = rememberCoroutineScope()
        val callback: () -> Unit =
            remember(lazyListState, scope) {
                {
                    if (canRefreshAtTopState && lazyListState.firstVisibleItemIndex == 0 &&
                        lazyListState.firstVisibleItemScrollOffset == 0
                    ) {
                        onRefreshState.invoke()
                    } else if (onScrollToTopState != null) {
                        onScrollToTopState?.invoke()
                    } else {
                        scope.launch {
                            if (lazyListState.firstVisibleItemIndex > 20) {
                                lazyListState.scrollToItem(0)
                            } else {
                                lazyListState.animateScrollToItem(0)
                            }
                        }
                    }
                }
            }
        DisposableEffect(tabState, callback, lazyListState) {
            val refreshCallback = { onRefreshState.invoke() }
            tabState.registerRefresh(refreshCallback)
            tabState.registerCallback(callback)
            onDispose {
                tabState.unregisterRefresh(refreshCallback)
                tabState.unregisterCallback(callback)
            }
        }
    }
}
