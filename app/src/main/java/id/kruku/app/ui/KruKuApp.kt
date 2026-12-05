package id.kruku.app.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MeetingRoom
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import id.kruku.app.data.repository.AgentRepository
import id.kruku.app.data.repository.ApprovalRepository
import id.kruku.app.data.repository.ChatRepository
import id.kruku.app.data.repository.ProjectRepository
import id.kruku.app.data.repository.SettingsRepository
import id.kruku.app.data.repository.SkillRepository
import id.kruku.app.data.worker.ConnectionStore
import id.kruku.app.data.worker.KruKuApi
import id.kruku.app.security.AppLockManager
import id.kruku.app.security.BiometricUnlocker
import id.kruku.app.security.LockScreen
import id.kruku.app.ui.screens.AddAgentScreen
import id.kruku.app.ui.screens.AgentDetailScreen
import id.kruku.app.ui.screens.AgentsScreen
import id.kruku.app.ui.screens.ApprovalsScreen
import id.kruku.app.ui.screens.ChatListScreen
import id.kruku.app.ui.screens.ChatScreen
import id.kruku.app.ui.screens.HomeScreen
import id.kruku.app.ui.screens.ProjectDetailScreen
import id.kruku.app.ui.screens.NewProjectScreen
import id.kruku.app.ui.screens.ResultsScreen
import id.kruku.app.ui.screens.ScriptViewerScreen
import id.kruku.app.ui.screens.SegmentDetailScreen
import id.kruku.app.ui.screens.SettingsScreen
import id.kruku.app.ui.screens.SkillsScreen
import id.kruku.app.ui.screens.WatchScreen

object Routes {
    const val HOME = "home"
    const val ROOM = "room"
    const val AGENTS = "agents"
    const val RESULTS = "results"
    const val SETTINGS = "settings"
    const val APPROVALS = "approvals"
    const val SKILLS = "skills"
    const val NEW_PROJECT = "new-project"
    const val ADD_AGENT = "add-agent"
    const val PROJECT = "project/{projectId}"
    fun project(projectId: String) = "project/$projectId"
    const val SEGMENT = "segment/{projectId}/{index}"
    fun segment(projectId: String, index: Int) = "segment/$projectId/$index"
    const val AGENT = "agent/{agentId}"
    fun agent(agentId: String) = "agent/$agentId"
    const val SCRIPT = "script/{projectId}?seg={seg}"
    fun script(projectId: String, seg: Int = -1) = "script/$projectId?seg=$seg"
    const val CHAT = "chat/{agentId}"
    fun chat(agentId: String) = "chat/$agentId"
    const val WATCH = "watch/{projectId}"
    fun watch(projectId: String) = "watch/$projectId"
}

private data class Tab(
    val route: String,
    val label: String,
    val icon: @Composable () -> Unit,
    val selectedIcon: @Composable () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KruKuApp(
    activity: FragmentActivity,
    lockManager: AppLockManager,
    settings: SettingsRepository,
    connection: ConnectionStore,
    api: KruKuApi,
    projectRepository: ProjectRepository,
    agentRepository: AgentRepository,
    approvalRepository: ApprovalRepository,
    skillRepository: SkillRepository,
    chatRepository: ChatRepository
) {
    // --- App lock gate: on open + after auto-lock only (§10) -----------------
    // The lock is an OVERLAY, never an early return (audit fix): returning
    // early destroyed the whole navigation tree on every auto-lock, which
    // reset the app to Home and — worst case — wiped the one-time agent
    // token off the Add Agent wizard's step 2. Monotonic clock: wall-clock
    // changes must not be able to dodge the auto-lock.
    val locked by lockManager.locked.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START ->
                    lockManager.onForegrounded(android.os.SystemClock.elapsedRealtime())
                Lifecycle.Event.ON_STOP ->
                    lockManager.onBackgrounded(android.os.SystemClock.elapsedRealtime())
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // --- Navigation -----------------------------------------------------------
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val approvals by approvalRepository.observeApprovals()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val tabs = listOf(
        Tab(Routes.HOME, "Beranda",
            { Icon(Icons.Outlined.Home, contentDescription = null) },
            { Icon(Icons.Filled.Home, contentDescription = null) }),
        Tab(Routes.ROOM, "Ruang",
            { Icon(Icons.Outlined.MeetingRoom, contentDescription = null) },
            { Icon(Icons.Filled.MeetingRoom, contentDescription = null) }),
        Tab(Routes.AGENTS, "Agen",
            { Icon(Icons.Outlined.Groups, contentDescription = null) },
            { Icon(Icons.Filled.Groups, contentDescription = null) }),
        Tab(Routes.RESULTS, "Hasil",
            { Icon(Icons.Outlined.PlayCircle, contentDescription = null) },
            { Icon(Icons.Filled.PlayCircle, contentDescription = null) })
    )
    val isTabRoute = tabs.any { it.route == currentRoute }
    // The bottom bar belongs to the four tabs only. Settings and
    // Approvals are pushed screens with a back arrow — v0.5.1 kept the
    // bar visible there, but the owner reversed that (v0.6.2): with the
    // bar shown, tapping a tab did not close those screens, which read
    // as broken. Hidden there, they behave like every other pushed
    // screen (Segment, Agent Profile, New Project, Add Agent).
    val showBottomBar = isTabRoute
    // While the keyboard is open the bottom bar hides (v0.4.2): its reserved
    // height otherwise stacks on top of the IME padding and leaves the
    // Main Room command box floating far above the keyboard. The inset is
    // read inside the bottom bar's own composition scope (v0.6.3) — at
    // the root it recomposed the whole Scaffold + NavHost on every IME
    // animation frame, which stuttered tab switches made right after
    // using the Main Room command box.
    // FLAG_SECURE only where secrets are on screen (audit fix, scoped):
    // while locked, and on the Add Agent wizard where one-time tokens are
    // shown. Everywhere else screenshots keep working — the owner reports
    // UI problems with screenshots and screen recordings.
    val secureScreen = locked || currentRoute == Routes.ADD_AGENT
    DisposableEffect(secureScreen) {
        val window = activity.window
        val flag = android.view.WindowManager.LayoutParams.FLAG_SECURE
        if (secureScreen) window.addFlags(flag) else window.clearFlags(flag)
        onDispose { }
    }
    val title = when (currentRoute) {
        Routes.HOME -> "KruKu"
        Routes.ROOM -> "Ruang"
        Routes.CHAT -> backStack?.arguments?.getString("agentId") ?: "Chat"
        Routes.AGENTS -> "Agen"
        Routes.RESULTS -> "Hasil"
        Routes.SETTINGS -> "Pengaturan"
        Routes.APPROVALS -> "Persetujuan"
        Routes.SKILLS -> "Skill"
        Routes.NEW_PROJECT -> "Proyek Baru"
        Routes.ADD_AGENT -> "Tambah Agen"
        Routes.PROJECT -> "Proyek"
        Routes.SEGMENT -> "Detail Segmen"
        Routes.AGENT -> "Profil Agen"
        Routes.SCRIPT -> "Naskah"
        Routes.WATCH -> "Hasil Akhir"
        else -> "KruKu"
    }

    Box(Modifier.fillMaxSize()) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        title,
                        style = androidx.compose.material3.MaterialTheme.typography.titleLarge
                    )
                },
                colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
                    containerColor = androidx.compose.material3.MaterialTheme.colorScheme.background,
                    scrolledContainerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer
                ),
                navigationIcon = {
                    if (!isTabRoute) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Kembali")
                        }
                    }
                },
                actions = {
                    IconButton(onClick = {
                        // launchSingleTop: repeated taps must not stack
                        // copies of the same page (owner bug report: 5 taps
                        // on the bell opened the page 5 times, and Back
                        // then walked through every copy).
                        navController.navigate(Routes.APPROVALS) { launchSingleTop = true }
                    }) {
                        BadgedBox(badge = {
                            if (approvals.isNotEmpty()) Badge { Text("${approvals.size}") }
                        }) {
                            Icon(Icons.Outlined.Notifications, contentDescription = "Persetujuan")
                        }
                    }
                    // Settings lives in the header now (owner request,
                    // v0.4.3): icon only, no label, no bottom-nav tab.
                    IconButton(onClick = {
                        navController.navigate(Routes.SETTINGS) { launchSingleTop = true }
                    }) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Pengaturan")
                    }
                }
            )
        },
        bottomBar = {
            val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
            if (showBottomBar && !imeVisible) {
                NavigationBar(
                    containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer
                ) {
                    tabs.forEach { tab ->
                        val selected = backStack?.destination?.hierarchy
                            ?.any { it.route == tab.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                // Tapping a tab must always land on that
                                // tab's root: when a pushed screen is on
                                // top (Settings, Approvals, a detail
                                // screen), close back to the tab first.
                                // The navigate() pattern alone left those
                                // screens open when the tab was already
                                // in the stack (owner report).
                                val closedToTab = !isTabRoute &&
                                    navController.popBackStack(tab.route, inclusive = false)
                                if (!closedToTab) {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = if (selected) tab.selectedIcon else tab.icon,
                            label = { Text(tab.label, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(padding),
            // Directional slide + short fade (v0.4.2). The default pure
            // crossfade drew both screens on top of each other mid-switch,
            // which read as ghosted/overlapping text in the owner's
            // screen recording.
            enterTransition = {
                fadeIn(tween(200)) + slideInHorizontally(tween(250)) { it / 4 }
            },
            exitTransition = {
                fadeOut(tween(120)) + slideOutHorizontally(tween(200)) { -it / 8 }
            },
            popEnterTransition = {
                fadeIn(tween(200)) + slideInHorizontally(tween(250)) { -it / 4 }
            },
            popExitTransition = {
                fadeOut(tween(120)) + slideOutHorizontally(tween(200)) { it / 4 }
            }
        ) {
            composable(
                Routes.HOME,
                // Tab-to-tab moves are instant — no transition effect
                // at all (v0.6.3, owner's choice). Sliding the heaviest
                // screen in the app (Main Room) while Home composed
                // underneath was part of the intermittent switch
                // stutter. Pushed screens keep the NavHost slide.
                enterTransition = { androidx.compose.animation.EnterTransition.None },
                exitTransition = { androidx.compose.animation.ExitTransition.None },
                popEnterTransition = { androidx.compose.animation.EnterTransition.None },
                popExitTransition = { androidx.compose.animation.ExitTransition.None }
            ) {
                HomeScreen(
                    projectRepository = projectRepository,
                    onOpenProject = { projectId ->
                        navController.navigate(Routes.project(projectId)) {
                            launchSingleTop = true
                        }
                    },
                    onNewProject = {
                        navController.navigate(Routes.NEW_PROJECT) { launchSingleTop = true }
                    }
                )
            }
            composable(
                Routes.ROOM,
                // Tab-to-tab moves are instant — no transition effect
                // at all (v0.6.3, owner's choice). Sliding the heaviest
                // screen in the app (Main Room) while Home composed
                // underneath was part of the intermittent switch
                // stutter. Pushed screens keep the NavHost slide.
                enterTransition = { androidx.compose.animation.EnterTransition.None },
                exitTransition = { androidx.compose.animation.ExitTransition.None },
                popEnterTransition = { androidx.compose.animation.EnterTransition.None },
                popExitTransition = { androidx.compose.animation.ExitTransition.None }
            ) {
                // Ruang stands alone as the chat page (v0.6.12, owner's
                // order): one conversation per agent. The project list
                // that lived here moved to Beranda, whose cards open the
                // same project pages.
                ChatListScreen(
                    chatRepository = chatRepository,
                    agentRepository = agentRepository,
                    onOpenChat = { agentId ->
                        navController.navigate(Routes.chat(agentId)) {
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable(Routes.CHAT) { entry ->
                ChatScreen(
                    chatRepository = chatRepository,
                    agentRepository = agentRepository,
                    agentId = entry.arguments?.getString("agentId") ?: ""
                )
            }
            composable(Routes.PROJECT) { entry ->
                val projectId = entry.arguments?.getString("projectId") ?: ""
                ProjectDetailScreen(
                    projectId = projectId,
                    projectRepository = projectRepository,
                    onOpenSegment = { pid, index ->
                        navController.navigate(Routes.segment(pid, index)) {
                            launchSingleTop = true
                        }
                    },
                    onOpenScript = { pid ->
                        navController.navigate(Routes.script(pid)) {
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable(Routes.SEGMENT) { entry ->
                val projectId = entry.arguments?.getString("projectId") ?: ""
                val index = entry.arguments?.getString("index")?.toIntOrNull() ?: 1
                SegmentDetailScreen(
                    projectRepository = projectRepository,
                    projectId = projectId,
                    segmentIndex = index,
                    onOpenScript = { pid, idx ->
                        navController.navigate(Routes.script(pid, idx)) {
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable(Routes.AGENT) { entry ->
                AgentDetailScreen(
                    agentRepository = agentRepository,
                    skillRepository = skillRepository,
                    agentId = entry.arguments?.getString("agentId") ?: "",
                    onBack = { navController.popBackStack() }
                )
            }
            composable(Routes.SKILLS) {
                SkillsScreen(skillRepository = skillRepository)
            }
            composable(
                Routes.AGENTS,
                // Tab-to-tab moves are instant — no transition effect
                // at all (v0.6.3, owner's choice). Sliding the heaviest
                // screen in the app (Main Room) while Home composed
                // underneath was part of the intermittent switch
                // stutter. Pushed screens keep the NavHost slide.
                enterTransition = { androidx.compose.animation.EnterTransition.None },
                exitTransition = { androidx.compose.animation.ExitTransition.None },
                popEnterTransition = { androidx.compose.animation.EnterTransition.None },
                popExitTransition = { androidx.compose.animation.ExitTransition.None }
            ) {
                AgentsScreen(
                    agentRepository = agentRepository,
                    onAddAgent = {
                        navController.navigate(Routes.ADD_AGENT) { launchSingleTop = true }
                    },
                    onAgentClick = { agentId ->
                        navController.navigate(Routes.agent(agentId)) { launchSingleTop = true }
                    },
                    onOpenSkills = {
                        navController.navigate(Routes.SKILLS) { launchSingleTop = true }
                    }
                )
            }
            composable(Routes.ADD_AGENT) {
                AddAgentScreen(
                    agentRepository = agentRepository,
                    onDone = { navController.popBackStack() }
                )
            }
            composable(
                Routes.RESULTS,
                // Tab-to-tab moves are instant — no transition effect
                // at all (v0.6.3, owner's choice). Sliding the heaviest
                // screen in the app (Main Room) while Home composed
                // underneath was part of the intermittent switch
                // stutter. Pushed screens keep the NavHost slide.
                enterTransition = { androidx.compose.animation.EnterTransition.None },
                exitTransition = { androidx.compose.animation.ExitTransition.None },
                popEnterTransition = { androidx.compose.animation.EnterTransition.None },
                popExitTransition = { androidx.compose.animation.ExitTransition.None }
            ) {
                ResultsScreen(
                    approvalRepository = approvalRepository,
                    onWatch = { projectId ->
                        navController.navigate(Routes.watch(projectId)) {
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable(
                Routes.SCRIPT,
                arguments = listOf(
                    androidx.navigation.navArgument("seg") {
                        type = androidx.navigation.NavType.IntType
                        defaultValue = -1
                    }
                )
            ) { entry ->
                ScriptViewerScreen(
                    projectRepository = projectRepository,
                    projectId = entry.arguments?.getString("projectId") ?: "",
                    initialSegment = entry.arguments?.getInt("seg") ?: -1,
                    onOpenSegment = { projectId, index ->
                        navController.navigate(Routes.segment(projectId, index)) {
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable(Routes.WATCH) { entry ->
                WatchScreen(
                    projectRepository = projectRepository,
                    projectId = entry.arguments?.getString("projectId") ?: ""
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(settings = settings, connection = connection, api = api)
            }
            composable(Routes.APPROVALS) {
                ApprovalsScreen(approvalRepository = approvalRepository)
            }
            composable(Routes.NEW_PROJECT) {
                NewProjectScreen(
                    projectRepository = projectRepository,
                    // Ruang is the chat page now (v0.6.12): a created
                    // project is found on Beranda's project list.
                    onCreated = { navController.popBackStack(Routes.HOME, inclusive = false) }
                )
            }
        }
    }
        // Lock overlay: drawn over the (preserved) navigation tree.
        if (locked) {
            LockScreen(onUnlockClick = {
                BiometricUnlocker.authenticate(
                    activity = activity,
                    onSuccess = { lockManager.unlock() },
                    onError = { /* stay locked; owner can retry */ }
                )
            })
        }
    }
}
