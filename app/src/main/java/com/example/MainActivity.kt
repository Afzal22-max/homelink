package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.firebase.HomeLinkRepository
import com.example.data.firebase.signOut
import com.example.data.local.HomeLinkDatabase
import com.example.data.model.*
import com.example.platform.AudioIntercomManager
import com.example.platform.DeviceTelemetry
import com.example.platform.NotificationHelper
import com.example.ui.screens.*
import com.example.ui.theme.HomeLinkTheme
import com.example.ui.viewmodel.HomeLinkViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        NotificationHelper.ensureChannels(this)
        setContent {
            HomeLinkAppRoot()
        }
    }
}

private fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@Composable
private fun HomeLinkAppRoot() {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        HomeLinkTheme(darkTheme = false) {
            AuthScreen(onAuthSuccess = {})
        }
    } else {
        key(user.uid) {
            HomeLinkAuthenticatedRoot(
                currentUserId = user.uid,
                userDisplayName = user.displayName ?: "Family Member",
                userEmail = user.email ?: ""
            )
        }
    }
}

@Composable
private fun HomeLinkAuthenticatedRoot(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val vm: HomeLinkViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dbId = app.getString(R.string.firestore_database_id)
                val firestore = FirebaseFirestore.getInstance(dbId)
                val localDb = HomeLinkDatabase.getInstance(app)
                val repo = HomeLinkRepository(
                    db = firestore,
                    offlineLocationDao = localDb.offlineLocationDao(),
                    cachedMessageDao = localDb.cachedMessageDao()
                )
                HomeLinkViewModel(
                    repository = repo,
                    currentUserId = currentUserId,
                    userDisplayName = userDisplayName,
                    userEmail = userEmail,
                    telemetry = DeviceTelemetry(app),
                    audioManager = AudioIntercomManager(app),
                    appContext = app
                )
            }
        }
    )

    val profileState by vm.userProfile.collectAsStateWithLifecycle()
    val householdsState by vm.households.collectAsStateWithLifecycle()
    val activeHousehold by vm.activeHousehold.collectAsStateWithLifecycle()
    val membersState by vm.members.collectAsStateWithLifecycle()
    val joinState by vm.joinRequests.collectAsStateWithLifecycle()
    val messagesState by vm.messages.collectAsStateWithLifecycle()
    val cachedMessages by vm.cachedMessages.collectAsStateWithLifecycle()
    val alertsState by vm.alerts.collectAsStateWithLifecycle()
    val locationsState by vm.locations.collectAsStateWithLifecycle()
    val offlineLocations by vm.offlineLocations.collectAsStateWithLifecycle()
    val sessionsState by vm.sessions.collectAsStateWithLifecycle()
    val tasksState by vm.tasks.collectAsStateWithLifecycle()
    val auditState by vm.auditLogs.collectAsStateWithLifecycle()
    val telemetry by vm.deviceSnapshot.collectAsStateWithLifecycle()
    val permissions by vm.permissions.collectAsStateWithLifecycle()
    val sharingEnabled by vm.locationSharingEnabled.collectAsStateWithLifecycle()
    val statusMsg by vm.statusMessage.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val darkTheme = profile?.darkTheme ?: false
    val langCode = profile?.languageCode ?: "en"
    val strings = remember(langCode) { stringsFor(langCode) }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        vm.refreshDeviceState()
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !permissions.notifications) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusMsg) {
        val m = statusMsg ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(m)
        vm.clearStatusMessage()
    }

    val performSignOut: () -> Unit = {
        signOut(credentialManager = credentialManager, scope = scope)
    }

    HomeLinkTheme(darkTheme = darkTheme) {
        when (householdsState) {
            is UiState.Loading -> {
                Scaffold { innerPadding ->
                    Box(
                        modifier = Modifier.fillMaxSize().padding(innerPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            CircularProgressIndicator()
                            Text("Connecting to HomeLink…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            is UiState.Error -> {
                val err = (householdsState as UiState.Error).message
                Scaffold { innerPadding ->
                    Box(
                        modifier = Modifier.fillMaxSize().padding(innerPadding).padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Rounded.CloudOff, contentDescription = null, modifier = Modifier.size(48.dp))
                            Text("Connection Notice", style = MaterialTheme.typography.titleLarge)
                            Text(err, style = MaterialTheme.typography.bodySmall)
                            Button(onClick = performSignOut) { Text("Sign Out") }
                        }
                    }
                }
            }
            is UiState.Success -> {
                val household = activeHousehold
                if (household == null) {
                    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { _ ->
                        HouseholdOnboardingScreen(
                            userDisplayName = userDisplayName,
                            deviceModel = telemetry.deviceModel,
                            onCreateHousehold = { name, dev -> vm.createHousehold(name, dev) },
                            onJoinHousehold = { code, pin, dev -> vm.joinHousehold(code, pin, dev) },
                            onSignOut = performSignOut
                        )
                    }
                } else {
                    val members = (membersState as? UiState.Success)?.data.orEmpty()
                    val pendingReqs = (joinState as? UiState.Success)?.data.orEmpty()
                    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
                    val alerts = (alertsState as? UiState.Success)?.data.orEmpty()
                    val locations = (locationsState as? UiState.Success)?.data.orEmpty()
                    val sessions = (sessionsState as? UiState.Success)?.data.orEmpty()
                    val tasks = (tasksState as? UiState.Success)?.data.orEmpty()
                    val auditLogs = (auditState as? UiState.Success)?.data.orEmpty()
                    val offlinePendingCount = offlineLocations.count { !it.synced }
                    val unreadChatCount = messages.count { it.senderId != currentUserId && currentUserId !in it.readBy }
                    val pendingApprovalCount = pendingReqs.size

                    val navController = rememberNavController()
                    val backEntry by navController.currentBackStackEntryAsState()
                    val currentRoute = backEntry?.destination?.route ?: "home"

                    val tabs = remember(strings) {
                        listOf(
                            NavTab("home", strings.home, Icons.Rounded.Home, Icons.Outlined.Home),
                            NavTab("chat", strings.chat, Icons.Rounded.Chat, Icons.Outlined.Chat),
                            NavTab("map", strings.map, Icons.Rounded.LocationOn, Icons.Outlined.LocationOn),
                            NavTab("console", strings.console, Icons.Rounded.AdminPanelSettings, Icons.Outlined.AdminPanelSettings),
                            NavTab("hub", strings.more, Icons.Rounded.Dashboard, Icons.Outlined.Dashboard)
                        )
                    }
                    val topLevelRoutes = remember(tabs) { tabs.map { it.route }.toSet() }
                    val navigateTop: (String) -> Unit = { route ->
                        navController.navigate(route) {
                            launchSingleTop = true
                            if (route in topLevelRoutes) {
                                popUpTo("home") { saveState = true }
                                restoreState = true
                            }
                        }
                    }

                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val useRail = maxWidth >= 600.dp
                        val showChrome = currentRoute in topLevelRoutes

                        Scaffold(
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            bottomBar = {
                                if (!useRail && showChrome) {
                                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                                        tabs.forEach { tab ->
                                            val selected = currentRoute == tab.route
                                            val badgeCount = when (tab.route) {
                                                "chat" -> unreadChatCount
                                                "console" -> pendingApprovalCount
                                                else -> 0
                                            }
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = { navigateTop(tab.route) },
                                                icon = {
                                                    if (badgeCount > 0) {
                                                        BadgedBox(badge = { Badge { Text(badgeCount.coerceAtMost(99).toString()) } }) {
                                                            Icon(
                                                                if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                                contentDescription = tab.label
                                                            )
                                                        }
                                                    } else {
                                                        Icon(
                                                            if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                            contentDescription = tab.label
                                                        )
                                                    }
                                                },
                                                label = { Text(tab.label, maxLines = 1) }
                                            )
                                        }
                                    }
                                }
                            }
                        ) { innerPadding ->
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            ) {
                                if (useRail && showChrome) {
                                    NavigationRail {
                                        tabs.forEach { tab ->
                                            val selected = currentRoute == tab.route
                                            val badgeCount = when (tab.route) {
                                                "chat" -> unreadChatCount
                                                "console" -> pendingApprovalCount
                                                else -> 0
                                            }
                                            NavigationRailItem(
                                                selected = selected,
                                                onClick = { navigateTop(tab.route) },
                                                icon = {
                                                    if (badgeCount > 0) {
                                                        BadgedBox(badge = { Badge { Text(badgeCount.coerceAtMost(99).toString()) } }) {
                                                            Icon(
                                                                if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                                contentDescription = tab.label
                                                            )
                                                        }
                                                    } else {
                                                        Icon(
                                                            if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                            contentDescription = tab.label
                                                        )
                                                    }
                                                },
                                                label = { Text(tab.label) }
                                            )
                                        }
                                    }
                                }

                                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                    NavHost(
                                        navController = navController,
                                        startDestination = "home"
                                    ) {
                                        composable("home") {
                                            DashboardScreen(
                                                household = household,
                                                currentUserId = currentUserId,
                                                members = members,
                                                pendingRequests = pendingReqs,
                                                messages = messages,
                                                alerts = alerts,
                                                locations = locations,
                                                offlinePendingCount = offlinePendingCount,
                                                telemetry = telemetry,
                                                strings = strings,
                                                onNavigate = navigateTop,
                                                onUpdatePresence = { vm.updatePresence(it) },
                                                onQuickHello = { vm.sendTextMessage("HELLO", "GROUP", MessageType.TEXT) }
                                            )
                                        }
                                        composable("chat") {
                                            MessagingScreen(
                                                household = household,
                                                currentUserId = currentUserId,
                                                members = members,
                                                messages = messages,
                                                cachedMessages = cachedMessages,
                                                audioManager = vm.audioManager,
                                                hasMicPermission = permissions.microphone,
                                                online = telemetry.online,
                                                onRefreshPermissions = { vm.refreshDeviceState() },
                                                onSendMessage = { body, ch, type, dur, reply ->
                                                    vm.sendTextMessage(body, ch, type, dur, reply)
                                                },
                                                onTogglePin = { vm.togglePin(it) },
                                                onDeleteMessage = { vm.deleteMessage(it) },
                                                onMarkMessagesRead = { vm.markMessagesRead(it) },
                                                onForwardMessage = { msg, ch, lbl -> vm.forwardMessage(msg, ch, lbl) },
                                                onPostMessage = { vm.postMessage(it) }
                                            )
                                        }
                                        composable("map") {
                                            FamilyMapScreen(
                                                locations = locations,
                                                offlineQueue = offlineLocations,
                                                sharingEnabled = sharingEnabled,
                                                permissions = permissions,
                                                telemetry = telemetry,
                                                strings = strings,
                                                onRefreshPermissions = { vm.refreshDeviceState() },
                                                onToggleSharing = { vm.toggleLocationSharing() },
                                                onShareNow = { vm.captureAndShareLocation() },
                                                onSyncOfflineQueue = { vm.syncOfflineLocations() }
                                            )
                                        }
                                        composable("console") {
                                            ParentConsoleScreen(
                                                household = household,
                                                currentUserId = currentUserId,
                                                members = members,
                                                pendingRequests = pendingReqs,
                                                telemetry = telemetry,
                                                onApprove = { vm.approveRequest(it) },
                                                onReject = { vm.rejectRequest(it) },
                                                onRotatePin = { vm.rotatePin() },
                                                onTogglePermission = { m, k, v -> vm.toggleMemberPermission(m, k, v) },
                                                onRevokeMember = { vm.revokeMember(it) },
                                                onLockDeviceNow = { vm.tryLockDeviceNow() },
                                                onUpdateAutoPlay = { vm.updateHouseholdPolicy(autoPlay = it) },
                                                onPostMessage = { vm.postMessage(it) },
                                                onOpenQrPairing = { navigateTop("qr_pairing") }
                                            )
                                        }
                                        composable("qr_pairing") {
                                            QrPairingScreen(
                                                household = household,
                                                currentUserId = currentUserId,
                                                deviceModel = telemetry.deviceModel,
                                                pendingRequests = pendingReqs,
                                                onRotatePin = { vm.rotatePin() },
                                                onApprove = { vm.approveRequest(it) },
                                                onReject = { vm.rejectRequest(it) },
                                                onJoinHousehold = { code, pin, dev -> vm.joinHousehold(code, pin, dev) },
                                                onPostMessage = { vm.postMessage(it) },
                                                onBack = { navController.popBackStack() }
                                            )
                                        }
                                        composable("hub") {
                                            FamilyHubScreen(
                                                tasks = tasks,
                                                onAddTask = { cat, title, det, due -> vm.addTask(cat, title, det, due) },
                                                onToggleTask = { vm.toggleTask(it) },
                                                onDeleteTask = { vm.deleteTask(it) },
                                                onNavigate = navigateTop
                                            )
                                        }
                                        composable("intercom") {
                                            IntercomAndCallsScreen(
                                                currentUserId = currentUserId,
                                                members = members,
                                                sessions = sessions,
                                                audioManager = vm.audioManager,
                                                hasMicPermission = permissions.microphone,
                                                hasCameraPermission = permissions.camera,
                                                networkLabel = telemetry.networkStatus,
                                                onRefreshPermissions = { vm.refreshDeviceState() },
                                                onStartPtt = { vm.startPttFloor(it) },
                                                onStopPtt = { vm.stopPttFloor() },
                                                onRequestCall = { target, kind, note -> vm.requestSession(target, kind, note) },
                                                onUpdateSession = { s, status -> vm.updateSession(s, status) },
                                                onBack = { navController.popBackStack() }
                                            )
                                        }
                                        composable("alerts") {
                                            EmergencyAlertsScreen(
                                                alerts = alerts,
                                                audioManager = vm.audioManager,
                                                onSendAlert = { sev, title, msg, incLoc ->
                                                    vm.sendEmergencyAlert(sev, title, msg, incLoc)
                                                },
                                                onUpdateAlertStatus = { a, st -> vm.updateAlertStatus(a, st) },
                                                onBack = { navController.popBackStack() }
                                            )
                                        }
                                        composable("assist") {
                                            AssistanceScreen(
                                                currentUserId = currentUserId,
                                                members = members,
                                                sessions = sessions,
                                                hasCameraPermission = permissions.camera,
                                                onRefreshPermissions = { vm.refreshDeviceState() },
                                                onRequestSession = { target, kind, note -> vm.requestSession(target, kind, note) },
                                                onUpdateSession = { s, status, note -> vm.updateSession(s, status, note) },
                                                onPostMessage = { vm.postMessage(it) },
                                                onBack = { navController.popBackStack() }
                                            )
                                        }
                                        composable("settings") {
                                            SettingsAndPrivacyScreen(
                                                profile = profile,
                                                userEmail = userEmail,
                                                darkTheme = darkTheme,
                                                languageCode = langCode,
                                                permissions = permissions,
                                                telemetry = telemetry,
                                                auditLogs = auditLogs,
                                                onToggleTheme = { vm.updatePreferences(darkTheme = it) },
                                                onChangeLanguage = { vm.updatePreferences(languageCode = it) },
                                                onRefreshPermissions = { vm.refreshDeviceState() },
                                                onSignOut = performSignOut,
                                                onBack = { navController.popBackStack() }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
