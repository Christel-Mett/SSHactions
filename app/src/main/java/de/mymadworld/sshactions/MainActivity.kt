package de.mymadworld.sshactions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import de.mymadworld.sshactions.R
import de.mymadworld.sshactions.data.backup.BackupImporter
import de.mymadworld.sshactions.data.model.ActionSummary
import de.mymadworld.sshactions.security.isDeviceSecure
import de.mymadworld.sshactions.security.requestUnlock
import de.mymadworld.sshactions.ssh.ActionExecutor
import de.mymadworld.sshactions.ui.HostKeyDialog
import de.mymadworld.sshactions.ui.MainPagerScreen
import de.mymadworld.sshactions.ui.NotificationHint
import de.mymadworld.sshactions.ui.SecureScreen
import de.mymadworld.sshactions.ui.SwipeBackPage
import de.mymadworld.sshactions.ui.StartState
import de.mymadworld.sshactions.ui.about.AboutScreen
import de.mymadworld.sshactions.ui.about.LicensesScreen
import de.mymadworld.sshactions.ui.backup.BackupScreen
import de.mymadworld.sshactions.ui.help.HelpScreen
import de.mymadworld.sshactions.ui.actions.ActionFormScreen
import de.mymadworld.sshactions.ui.actions.ActionListScreen
import de.mymadworld.sshactions.ui.actions.ActionViewModel
import de.mymadworld.sshactions.ui.actions.GroupFormScreen
import de.mymadworld.sshactions.ui.hosts.HostFormScreen
import de.mymadworld.sshactions.ui.hosts.HostListScreen
import de.mymadworld.sshactions.ui.hosts.HostViewModel
import de.mymadworld.sshactions.ui.settings.AppSettings
import de.mymadworld.sshactions.ui.settings.SettingsScreen
import de.mymadworld.sshactions.ui.theme.SshActionsTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    // Abfrage der Erlaubnis für Benachrichtigungen (nötig für Toasts, wenn die App im Hintergrund ist).
    // Das Ergebnis brauchen wir nicht, Android merkt sich die Entscheidung selbst.
    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    // requestScrollToPage/-Item sind je nach Compose-Version noch als "experimentell" markiert
    @OptIn(ExperimentalFoundationApi::class)
    // Sprachauswahl bis Android 12 (ab Android 13 macht das Android selbst)
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppSettings.wrapLanguage(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Beim allerersten Start erklären, wozu die Erlaubnis für Benachrichtigungen dient.
        val prefs = getSharedPreferences("app", MODE_PRIVATE)
        val askForNotifications =
            !prefs.getBoolean("notification_hint_done", false) &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED

        // Gespeicherte Einstellungen (z. B. Farbprofil) vor dem ersten Bild lesen
        AppSettings.load(this)

        setContent {
            val colorProfile by AppSettings.colorProfile.collectAsState()
            val language by AppSettings.language.collectAsState()
            SshActionsTheme(profile = colorProfile) {
                val hostViewModel: HostViewModel = viewModel()
                val actionViewModel: ActionViewModel = viewModel()
                val navController = rememberNavController()

                // Zustand der Hauptseite. Wurde die App vor höchstens einer Minute verlassen,
                // geht es dort weiter, wo man war; sonst Startseite oben.
                // (Gruppe aufgeklappt: siehe ActionViewModel. Nach dem Drehen des Handys
                // stellt Compose die Werte ohnehin selbst wieder her.)
                val saved = remember { StartState.loadIfFresh(this@MainActivity) }
                val pagerState = rememberPagerState(initialPage = saved?.page ?: 0) { 2 }
                val listState = rememberLazyListState(
                    initialFirstVisibleItemIndex = saved?.scrollIndex ?: 0,
                    initialFirstVisibleItemScrollOffset = saved?.scrollOffset ?: 0
                )

                // Zurücksetzen nach mehr als einer Minute: ohne Animationen, damit Formulare
                // und aufgeklappte Gruppen nicht noch einmal kurz zu sehen sind.
                var resetCount by remember { mutableIntStateOf(0) }   // erzwingt eine frische Liste
                var skipTransitions by remember { mutableStateOf(false) }
                LaunchedEffect(resetCount) {
                    if (skipTransitions) {
                        delay(1_000)   // länger als jede Überblendung
                        skipTransitions = false
                    }
                }

                // Zurück zur Hauptseite. Mehrfaches Antippen schadet hier nicht.
                val backToList: () -> Unit = {
                    navController.popBackStack("main", inclusive = false)
                }

                val showToast: (String) -> Unit = { text ->
                    Toast.makeText(this@MainActivity, text, Toast.LENGTH_SHORT).show()
                }

                // Verlangt Fingerabdruck oder PIN und führt danach onSuccess aus.
                // reason erscheint als Untertitel in der Abfrage.
                val withUnlock: (reason: String, onSuccess: () -> Unit) -> Unit = { reason, onSuccess ->
                    requestUnlock(
                        activity = this@MainActivity,
                        reason = reason,
                        onSuccess = onSuccess,
                        onFailure = { message -> showToast(message) }
                    )
                }

                val runAction: (ActionSummary) -> Unit = { action ->
                    when {
                        action.hostId == null ->
                            ActionExecutor.reportFailure(action.id, getString(R.string.status_no_host))
                        action.locked ->
                            requestUnlock(
                                activity = this@MainActivity,
                                reason = getString(R.string.unlock_reason_run, action.label),
                                onSuccess = { ActionExecutor.run(this@MainActivity, action) },
                                onFailure = { message -> showToast(message) },
                                noScreenLockMessage = R.string.unlock_no_screen_lock_run
                            )
                        else ->
                            ActionExecutor.run(this@MainActivity, action)
                    }
                }

                val newAction: () -> Unit = {
                    withUnlock(getString(R.string.unlock_reason_new_action)) {
                        navController.navigate("action/new") {
                            launchSingleTop = true
                        }
                    }
                }

                val editAction: (Long) -> Unit = { id ->
                    withUnlock(getString(R.string.unlock_reason_edit_action)) {
                        navController.navigate("action/edit/$id") {
                            launchSingleTop = true
                        }
                    }
                }

                // Inhalt der actions-Seite (Startseite). Wird in der Wischseite gezeigt
                // und zusätzlich unter der Einstellungsseite (fürs Zurückwischen),
                // dort mit eigener Kopie der Scrollposition.
                val actionsPage: @Composable (showHosts: () -> Unit, state: LazyListState) -> Unit = { showHosts, state ->
                    ActionListScreen(
                        viewModel = actionViewModel,
                        listState = state,
                        resetKey = resetCount,
                        onShowHosts = showHosts,
                        onNewAction = newAction,
                        onNewGroup = {
                            navController.navigate("group/new") {
                                launchSingleTop = true
                            }
                        },
                        onEditGroup = { id ->
                            navController.navigate("group/edit/$id") {
                                launchSingleTop = true
                            }
                        },
                        onRunAction = runAction,
                        onEditAction = editAction,
                        onOpenSettings = {
                            navController.navigate("settings") {
                                launchSingleTop = true
                            }
                        },
                        onOpenBackup = {
                            lifecycleScope.launch {
                                // Einzige Ausnahme: keine Displaysperre und keine Hosts/actions →
                                // erster Import ohne Entsperren (nur Import, kein Export)
                                if (!isDeviceSecure(this@MainActivity) &&
                                    BackupImporter(applicationContext).appIsEmpty()
                                ) {
                                    navController.navigate("backup_import") {
                                        launchSingleTop = true
                                    }
                                } else {
                                    // Gesperrt wie das Bearbeiten von Hosts
                                    withUnlock(getString(R.string.backup_unlock_reason)) {
                                        navController.navigate("backup") {
                                            launchSingleTop = true
                                        }
                                    }
                                }
                            }
                        },
                        onOpenHelp = {
                            navController.navigate("help") {
                                launchSingleTop = true
                            }
                        },
                        onOpenAbout = {
                            navController.navigate("about") {
                                launchSingleTop = true
                            }
                        }
                    )
                }

                // Seiten, die von rechts hereingleiten (SwipeBackPage) statt überzublenden
                val slideRoutes = setOf("settings", "backup", "backup_import", "help", "about", "licenses")

                // Scrollposition der Über-Seite beim Öffnen der Lizenzen,
                // damit die Kopie darunter an derselben Stelle steht
                var aboutScrollPosition by remember { mutableIntStateOf(0) }

                // Überblendung wie bisher (Standard 700 ms), beim Zurücksetzen keine
                NavHost(
                    navController = navController,
                    startDestination = "main",
                    enterTransition = {
                        // Kommt man von einer hereingeglittenen Seite zurück, ist die Seite darunter schon zu sehen
                        if (skipTransitions || initialState.destination.route in slideRoutes) {
                            EnterTransition.None
                        } else {
                            fadeIn(animationSpec = tween(700))
                        }
                    },
                    exitTransition = {
                        if (skipTransitions) ExitTransition.None else fadeOut(animationSpec = tween(700))
                    }
                ) {
                    composable("main") {
                        MainPagerScreen(
                            pagerState = pagerState,
                            actionsPage = { showHosts -> actionsPage(showHosts, listState) },
                            hostsPage = {
                                HostListScreen(
                                    viewModel = hostViewModel,
                                    onShowActions = it,
                                    onAddHost = {
                                        navController.navigate("host/new") {
                                            launchSingleTop = true
                                        }
                                    },
                                    onEditHost = { id ->
                                        withUnlock(getString(R.string.unlock_reason_edit_host)) {
                                            navController.navigate("host/edit/$id") {
                                                launchSingleTop = true
                                            }
                                        }
                                    }
                                )
                            }
                        )
                    }

                    composable("action/new") { entry ->
                        ActionFormScreen(
                            viewModel = actionViewModel,
                            hostViewModel = hostViewModel,
                            actionId = null,
                            onDone = { navController.popBackStack(entry.destination.id, inclusive = true) }
                        )
                    }

                    composable(
                        route = "action/edit/{actionId}",
                        arguments = listOf(
                            navArgument("actionId") { type = NavType.LongType }
                        )
                    ) { entry ->
                        val actionId = entry.arguments?.getLong("actionId") ?: return@composable
                        val closeForm: () -> Unit = {
                            navController.popBackStack(entry.destination.id, inclusive = true)
                        }

                        // Beim Verlassen der App das Formular schließen, nicht aber beim Drehen des Handys.
                        DisposableEffect(Unit) {
                            val activityLifecycle = this@MainActivity.lifecycle
                            val observer = LifecycleEventObserver { _, event ->
                                // nicht, solange der Launcher wegen eines Widgets nachfragt
                                if (event == Lifecycle.Event.ON_STOP && !isChangingConfigurations &&
                                    !actionViewModel.keepFormOpenOnStop
                                ) {
                                    closeForm()
                                }
                                // Zurück aus der Abfrage (auch wenn sie die App nur verdeckt hat): wieder normal schließen
                                if (event == Lifecycle.Event.ON_RESUME) {
                                    actionViewModel.keepFormOpenOnStop = false
                                }
                            }
                            activityLifecycle.addObserver(observer)
                            onDispose { activityLifecycle.removeObserver(observer) }
                        }
                        ActionFormScreen(
                            viewModel = actionViewModel,
                            hostViewModel = hostViewModel,
                            actionId = actionId,
                            onDone = closeForm
                        )
                    }

                    composable("group/new") {
                        GroupFormScreen(
                            viewModel = actionViewModel,
                            groupId = null,
                            onRequestUnlock = { onSuccess ->
                                withUnlock(getString(R.string.unlock_reason_delete_group), onSuccess)
                            },
                            onDone = backToList
                        )
                    }

                    composable(
                        route = "group/edit/{groupId}",
                        arguments = listOf(
                            navArgument("groupId") { type = NavType.LongType }
                        )
                    ) { entry ->
                        val groupId = entry.arguments?.getLong("groupId") ?: return@composable
                        GroupFormScreen(
                            viewModel = actionViewModel,
                            groupId = groupId,
                            onRequestUnlock = { onSuccess ->
                                withUnlock(getString(R.string.unlock_reason_delete_group), onSuccess)
                            },
                            onDone = backToList
                        )
                    }

                    composable(
                        route = "settings",
                        // Hinein- und Hinausgleiten übernimmt SwipeBackPage selbst
                        enterTransition = { EnterTransition.None },
                        popExitTransition = { ExitTransition.None }
                    ) { entry ->
                        // Darunter liegende actions-Seite: gleiche Position, aber eigener Zustand
                        val backgroundListState = rememberLazyListState(
                            listState.firstVisibleItemIndex,
                            listState.firstVisibleItemScrollOffset
                        )
                        SwipeBackPage(
                            onBack = { navController.popBackStack(entry.destination.id, inclusive = true) },
                            background = { actionsPage({ }, backgroundListState) }
                        ) { animateBack ->
                            SettingsScreen(
                                language = language,
                                onSelectLanguage = { AppSettings.setLanguage(this@MainActivity, it) },
                                colorProfile = colorProfile,
                                onSelectColorProfile = { AppSettings.setColorProfile(this@MainActivity, it) },
                                onBack = animateBack
                            )
                        }
                    }

                    // "backup_import": erster Import ohne Displaysperre (nur Import, ohne Entsperren geöffnet)
                    for (route in listOf("backup", "backup_import")) {
                        composable(
                            route = route,
                            // Hinein- und Hinausgleiten übernimmt SwipeBackPage selbst
                            enterTransition = { EnterTransition.None },
                            popExitTransition = { ExitTransition.None }
                        ) { entry ->
                            // Darunter liegende actions-Seite: gleiche Position, aber eigener Zustand
                            val backgroundListState = rememberLazyListState(
                                listState.firstVisibleItemIndex,
                                listState.firstVisibleItemScrollOffset
                            )
                            SwipeBackPage(
                                onBack = { navController.popBackStack(entry.destination.id, inclusive = true) },
                                background = { actionsPage({ }, backgroundListState) }
                            ) { animateBack ->
                                BackupScreen(onBack = animateBack, importOnly = route == "backup_import")
                            }
                        }
                    }

                    composable(
                        route = "help",
                        // Hinein- und Hinausgleiten übernimmt SwipeBackPage selbst
                        enterTransition = { EnterTransition.None },
                        popExitTransition = { ExitTransition.None }
                    ) { entry ->
                        // Darunter liegende actions-Seite: gleiche Position, aber eigener Zustand
                        val backgroundListState = rememberLazyListState(
                            listState.firstVisibleItemIndex,
                            listState.firstVisibleItemScrollOffset
                        )
                        SwipeBackPage(
                            onBack = { navController.popBackStack(entry.destination.id, inclusive = true) },
                            background = { actionsPage({ }, backgroundListState) }
                        ) { animateBack ->
                            HelpScreen(onBack = animateBack)
                        }
                    }

                    composable(
                        route = "about",
                        // Hinein- und Hinausgleiten übernimmt SwipeBackPage selbst
                        enterTransition = { EnterTransition.None },
                        popExitTransition = { ExitTransition.None }
                    ) { entry ->
                        // Darunter liegende actions-Seite: gleiche Position, aber eigener Zustand
                        val backgroundListState = rememberLazyListState(
                            listState.firstVisibleItemIndex,
                            listState.firstVisibleItemScrollOffset
                        )
                        SwipeBackPage(
                            onBack = { navController.popBackStack(entry.destination.id, inclusive = true) },
                            background = { actionsPage({ }, backgroundListState) }
                        ) { animateBack ->
                            val aboutScrollState = rememberScrollState()
                            AboutScreen(
                                onOpenLicenses = {
                                    aboutScrollPosition = aboutScrollState.value
                                    navController.navigate("licenses") {
                                        launchSingleTop = true
                                    }
                                },
                                onBack = animateBack,
                                scrollState = aboutScrollState
                            )
                        }
                    }

                    composable(
                        route = "licenses",
                        // Hinein- und Hinausgleiten übernimmt SwipeBackPage selbst
                        enterTransition = { EnterTransition.None },
                        popExitTransition = { ExitTransition.None }
                    ) { entry ->
                        SwipeBackPage(
                            onBack = { navController.popBackStack(entry.destination.id, inclusive = true) },
                            // Darunter liegende Über-Seite: gleiche Position, aber eigener Zustand
                            background = {
                                AboutScreen(
                                    onOpenLicenses = { },
                                    onBack = { },
                                    scrollState = rememberScrollState(aboutScrollPosition)
                                )
                            }
                        ) { animateBack ->
                            LicensesScreen(onBack = animateBack)
                        }
                    }

                    composable("host/new") {
                        // Keine Vorschau in der App-Übersicht, keine Screenshots.
                        SecureScreen()
                        HostFormScreen(
                            viewModel = hostViewModel,
                            hostId = null,
                            onDone = backToList
                        )
                    }

                    composable(
                        route = "host/edit/{hostId}",
                        arguments = listOf(
                            navArgument("hostId") { type = NavType.LongType }
                        )
                    ) { entry ->
                        val hostId = entry.arguments?.getLong("hostId") ?: return@composable

                        // Keine Vorschau in der App-Übersicht, keine Screenshots.
                        SecureScreen()

                        // Beim Verlassen der App zurück zur Liste, nicht aber beim Drehen des Handys.
                        DisposableEffect(Unit) {
                            val activityLifecycle = this@MainActivity.lifecycle
                            val observer = LifecycleEventObserver { _, event ->
                                // nicht, solange das Formular selbst Teilen oder den Dateidialog geöffnet hat
                                if (event == Lifecycle.Event.ON_STOP && !isChangingConfigurations &&
                                    !hostViewModel.keepFormOpenOnStop
                                ) {
                                    backToList()
                                }
                                // Zurück aus der geteilten App bzw. dem Dateidialog: wieder normal schließen
                                if (event == Lifecycle.Event.ON_START) {
                                    hostViewModel.keepFormOpenOnStop = false
                                }
                            }
                            activityLifecycle.addObserver(observer)
                            onDispose {
                                activityLifecycle.removeObserver(observer)
                            }
                        }
                        HostFormScreen(
                            viewModel = hostViewModel,
                            hostId = hostId,
                            onDone = backToList
                        )
                    }
                }

                // Beim Verlassen der App den Zustand merken. Beim Zurückkommen nach mehr als
                // einer Minute: alle Formulare schließen, actions-Seite, ganz oben, alle Gruppen zu.
                // Gilt auch, wenn Android die App zwischendurch beendet hat: Ein neu angemeldeter
                // Beobachter bekommt ON_START sofort nachgereicht.
                DisposableEffect(Unit) {
                    val activityLifecycle = this@MainActivity.lifecycle
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_STOP -> StartState.save(
                                this@MainActivity,
                                StartState.Saved(
                                    page = pagerState.currentPage,
                                    expandedGroupId = actionViewModel.expandedGroupId.value,
                                    scrollIndex = listState.firstVisibleItemIndex,
                                    scrollOffset = listState.firstVisibleItemScrollOffset
                                )
                            )
                            Lifecycle.Event.ON_START -> if (!StartState.isFresh(this@MainActivity)) {
                                skipTransitions = true
                                resetCount++
                                backToList()
                                actionViewModel.collapseAll()
                                pagerState.requestScrollToPage(0)
                                listState.requestScrollToItem(0)
                            }
                            else -> Unit
                        }
                    }
                    activityLifecycle.addObserver(observer)
                    onDispose { activityLifecycle.removeObserver(observer) }
                }

                // Erstes Verbinden mit einem Host: Fingerabdruck bestätigen lassen
                val hostKeyQuestion by ActionExecutor.hostKeyQuestion.collectAsState()
                hostKeyQuestion?.let { question ->
                    HostKeyDialog(
                        question = question,
                        onTrust = { ActionExecutor.answerHostKeyQuestion(true) },
                        onCancel = { ActionExecutor.answerHostKeyQuestion(false) }
                    )
                }

                // Hinweis und danach Android-Abfrage, nur beim allerersten Start
                NotificationHint(
                    show = askForNotifications,
                    onContinue = {
                        prefs.edit().putBoolean("notification_hint_done", true).apply()
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                )
            }
        }
    }

    // Sichtbarkeit der App an den ActionExecutor melden (für Toasts).
    override fun onStart() {
        super.onStart()
        ActionExecutor.appVisible = true
    }

    override fun onStop() {
        super.onStop()
        ActionExecutor.appVisible = false
    }
}