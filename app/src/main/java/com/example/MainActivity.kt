package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.savePasswordToGoogle
import com.example.auth.signOutUser
import com.example.data.AppUpdateChecker
import com.example.data.BountyRules
import com.example.data.LocationHelper
import com.example.data.NearBidRepository
import com.example.data.NotificationHelper
import com.example.data.NotificationType
import com.example.data.PaymentStatus
import com.example.data.UpdateStatus
import com.example.ui.ActiveChatSession
import com.example.ui.ActivityScreen
import com.example.ui.AppUpdateDialog
import com.example.ui.AuthScreen
import com.example.ui.BountyDetailScreen
import com.example.ui.ChatInboxScreen
import com.example.ui.ExploreScreen
import com.example.ui.NotificationsScreen
import com.example.ui.PostBountyScreen
import com.example.ui.ProfileScreen
import com.example.ui.QuickChatScreen
import com.example.ui.SimplePaymentScreen
import com.example.ui.theme.NearBidTheme
import com.example.viewmodel.NearBidViewModel
import com.example.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        NotificationHelper.ensureChannel(this)
        setContent {
            NearBidTheme {
                AppContent()
            }
        }
    }
}

private enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    EXPLORE("Near Me", Icons.Rounded.Explore, Icons.Outlined.Explore),
    CHATS("Chats", Icons.AutoMirrored.Rounded.Chat, Icons.AutoMirrored.Outlined.Chat),
    ACTIVITY("My Work", Icons.Rounded.Work, Icons.Outlined.WorkOutline),
    PROFILE("Me", Icons.Rounded.Person, Icons.Outlined.Person)
}

private enum class ShellLayer {
    MAIN,
    BOUNTY_DETAIL,
    PAYMENT,
    POST_BOUNTY,
    NOTIFICATIONS,
    QUICK_CHAT
}

@Composable
fun AppContent() {
    val context = LocalContext.current
    val appScope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var signupDisplayName by remember { mutableStateOf<String?>(null) }
    var authSessionEpoch by remember { mutableIntStateOf(0) }
    var isSigningOut by remember { mutableStateOf(false) }
    var skipAutoSignIn by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            val nextUser = auth.currentUser
            if (nextUser == null) {
                signupDisplayName = null
            } else if (currentUser?.uid != nextUser.uid) {
                // Bump epoch on every fresh sign-in / account switch so ViewModel is never reused stale
                authSessionEpoch += 1
            }
            if (!isSigningOut) {
                currentUser = nextUser
            }
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    val uid = user?.uid
    when {
        isSigningOut -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        }
        uid == null -> {
            AuthScreen(
                allowAutoSignIn = !skipAutoSignIn,
                onSavePassword = { savedEmail, savedPassword ->
                    appScope.launch {
                        savePasswordToGoogle(
                            context = context,
                            credentialManager = credentialManager,
                            email = savedEmail,
                            password = savedPassword
                        )
                    }
                },
                onAuthSuccess = { chosenName ->
                    if (!chosenName.isNullOrBlank()) {
                        signupDisplayName = chosenName
                    }
                    skipAutoSignIn = false
                    val signedIn = Firebase.auth.currentUser
                    if (signedIn != null && signedIn.uid != currentUser?.uid) {
                        authSessionEpoch += 1
                        currentUser = signedIn
                    }
                }
            )
        }
        else -> {
            val sessionKey = "${uid}_${authSessionEpoch}"
            key(sessionKey) {
                NearBidAuthenticatedShell(
                    sessionKey = sessionKey,
                    currentUserId = uid,
                    currentUserName = user.displayName?.ifBlank { null }
                        ?: signupDisplayName?.ifBlank { null }
                        ?: user.email?.substringBefore("@")
                        ?: "Neighbor",
                    currentUserEmail = user.email,
                    onRequestSignOut = {
                        // Authenticated shell is unmounted immediately BEFORE Firebase.auth.signOut()
                        // so no Firestore snapshot listener stays alive with an invalidated token.
                        isSigningOut = true
                        skipAutoSignIn = true
                        signupDisplayName = null
                        signOutUser(
                            credentialManager = credentialManager,
                            scope = appScope,
                            onSignOutComplete = {
                                authSessionEpoch += 1
                                currentUser = null
                                isSigningOut = false
                            }
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun NearBidAuthenticatedShell(
    sessionKey: String,
    currentUserId: String,
    currentUserName: String,
    currentUserEmail: String?,
    onRequestSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val viewModel: NearBidViewModel = viewModel(
        key = sessionKey,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                NearBidViewModel(
                    repository = NearBidRepository(db),
                    currentUserId = currentUserId,
                    currentUserName = currentUserName,
                    currentUserEmail = currentUserEmail
                )
            }
        }
    )

    val openBountiesState by viewModel.openBountiesState.collectAsStateWithLifecycle()
    val myPostedBountiesState by viewModel.myPostedBountiesState.collectAsStateWithLifecycle()
    val myAssignedBountiesState by viewModel.myAssignedBountiesState.collectAsStateWithLifecycle()
    val myBidsState by viewModel.myBidsState.collectAsStateWithLifecycle()
    val incomingBidsState by viewModel.incomingBidsState.collectAsStateWithLifecycle()
    val myProfileState by viewModel.myProfileState.collectAsStateWithLifecycle()
    val receivedReviewsState by viewModel.receivedReviewsState.collectAsStateWithLifecycle()
    val givenReviewsState by viewModel.givenReviewsState.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()

    val locationState by viewModel.locationState.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    val bidSortMode by viewModel.bidSortMode.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val appUpdateConfig by viewModel.appUpdateConfig.collectAsStateWithLifecycle()
    val dismissedUpdateVersion by viewModel.dismissedUpdateVersion.collectAsStateWithLifecycle()

    val updateStatus = remember(appUpdateConfig) {
        AppUpdateChecker.evaluate(BuildConfig.VERSION_CODE, appUpdateConfig)
    }
    val updateAvailableVersion = remember(appUpdateConfig, updateStatus) {
        if (updateStatus == UpdateStatus.UP_TO_DATE || appUpdateConfig == null) null
        else {
            val raw = appUpdateConfig!!.latestVersionName.trim()
            if (raw.isBlank()) "v${appUpdateConfig!!.latestVersionCode}"
            else if (raw.startsWith("v", ignoreCase = true)) raw else "v$raw"
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    // System Notification Permission (Android 13+) — auto-asked after install, no manual toggle needed
    val lifecycleOwner = LocalLifecycleOwner.current
    val appPrefs = remember(context) {
        context.getSharedPreferences("nearbid_prefs", Context.MODE_PRIVATE)
    }
    var hasNotifPermission by remember {
        mutableStateOf(NotificationHelper.hasNotificationPermission(context))
    }
    var pendingGpsPromptAfterNotif by remember { mutableStateOf(false) }

    // Location permission, Device GPS-off detection, and native "Turn on location" dialog
    lateinit var fetchGps: (Boolean) -> Unit

    val locationSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK || LocationHelper.isLocationServicesEnabled(context)) {
            viewModel.setDeviceLocationOff(isOff = false, permissionGranted = true)
            fetchGps(false)
        } else {
            viewModel.setDeviceLocationOff(isOff = true, permissionGranted = true)
            viewModel.showMessage("Phone location (GPS) is turned off. Turn on Location to see nearby tasks.")
        }
    }

    val enableDeviceLocation: () -> Unit = {
        scope.launch {
            val resolution = LocationHelper.checkLocationSettingsResolution(context)
            if (resolution != null) {
                try {
                    locationSettingsLauncher.launch(resolution)
                } catch (_: Exception) {
                    LocationHelper.openLocationSettings(context)
                }
            } else if (!LocationHelper.isLocationServicesEnabled(context)) {
                LocationHelper.openLocationSettings(context)
            } else {
                fetchGps(false)
            }
        }
    }

    fetchGps = { promptEnableIfOff ->
        if (!LocationHelper.isLocationServicesEnabled(context)) {
            viewModel.setDeviceLocationOff(isOff = true, permissionGranted = true)
            if (promptEnableIfOff) {
                enableDeviceLocation()
            } else {
                viewModel.showMessage("Phone location (GPS) is turned off. Turn on Location to see nearby tasks.")
            }
        } else {
            viewModel.setLocating(locating = true, permissionGranted = true)
            scope.launch {
                val resolved = LocationHelper.fetchCurrentLocation(context)
                viewModel.onLocationResolved(resolved)
                if (resolved == null) {
                    if (!LocationHelper.isLocationServicesEnabled(context)) {
                        viewModel.setDeviceLocationOff(isOff = true, permissionGranted = true)
                        if (promptEnableIfOff) enableDeviceLocation()
                    } else {
                        viewModel.showMessage("GPS fix unavailable right now—you can enter your area name manually.")
                    }
                }
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
        if (granted) {
            viewModel.showMessage("Phone alerts turned on!")
        }
        if (pendingGpsPromptAfterNotif) {
            pendingGpsPromptAfterNotif = false
            if (LocationHelper.hasLocationPermission(context) &&
                !LocationHelper.isLocationServicesEnabled(context)
            ) {
                enableDeviceLocation()
            }
        }
    }
    val requestNotificationPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appPrefs.edit().putBoolean("notif_permission_prompted", true).apply()
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            hasNotifPermission = true
        }
    }

    // Fire real local Android notifications whenever a new unread Firestore alert arrives
    val notifications = (notificationsState as? UiState.Success)?.data.orEmpty()
    val unreadCount = remember(notifications) { notifications.count { !it.read } }
    var seenNotificationIds by remember { mutableStateOf<Set<String>?>(null) }
    LaunchedEffect(notifications, notificationsState) {
        if (notificationsState is UiState.Success) {
            val currentIds = notifications.map { it.id }.toSet()
            val previouslySeen = seenNotificationIds
            if (previouslySeen == null) {
                seenNotificationIds = currentIds
            } else {
                val brandNewUnread = notifications.filter { !it.read && it.id !in previouslySeen }
                brandNewUnread.forEach { notif ->
                    NotificationHelper.showLocalNotification(context, notif)
                }
                seenNotificationIds = previouslySeen + currentIds
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            grants.containsKey(Manifest.permission.POST_NOTIFICATIONS)
        ) {
            hasNotifPermission = grants[Manifest.permission.POST_NOTIFICATIONS] == true
        }
        val granted = grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
        if (granted) {
            fetchGps(true)
        } else {
            viewModel.setLocating(locating = false, permissionGranted = false)
            viewModel.showMessage("Location permission denied. You can still enter your area manually.")
        }
    }

    val requestLocationAction: () -> Unit = {
        if (LocationHelper.hasLocationPermission(context)) {
            fetchGps(true)
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
                )
            )
        }
    }

    // Automatically refresh GPS & notification states whenever returning from Android Settings / Quick Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPermission = NotificationHelper.hasNotificationPermission(context)
                if (LocationHelper.hasLocationPermission(context)) {
                    val gpsEnabled = LocationHelper.isLocationServicesEnabled(context)
                    val cur = viewModel.locationState.value
                    if (!gpsEnabled) {
                        viewModel.setDeviceLocationOff(isOff = true, permissionGranted = true)
                    } else if (cur.isDeviceLocationOff || !cur.hasGpsFix) {
                        fetchGps(false)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // First-launch permission orchestration: asks Location + Notification cleanly without overlapping dialogs
    LaunchedEffect(Unit) {
        val hasLoc = LocationHelper.hasLocationPermission(context)
        val shouldAskNotif = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.hasNotificationPermission(context) &&
            !appPrefs.getBoolean("notif_permission_prompted", false)

        if (!hasLoc) {
            val permissions = mutableListOf(
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
            if (shouldAskNotif) {
                appPrefs.edit().putBoolean("notif_permission_prompted", true).apply()
                permissions.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            locationPermissionLauncher.launch(permissions.toTypedArray())
        } else if (shouldAskNotif) {
            appPrefs.edit().putBoolean("notif_permission_prompted", true).apply()
            if (!LocationHelper.isLocationServicesEnabled(context)) {
                viewModel.setDeviceLocationOff(isOff = true, permissionGranted = true)
                pendingGpsPromptAfterNotif = true
            } else {
                fetchGps(false)
            }
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            fetchGps(true)
        }
    }

    // Navigation state
    var selectedTab by rememberSaveable { mutableStateOf(MainTab.EXPLORE) }
    var showPostBounty by rememberSaveable { mutableStateOf(false) }
    var showNotifications by rememberSaveable { mutableStateOf(false) }
    var selectedBountyId by rememberSaveable { mutableStateOf<String?>(null) }
    var showPaymentPage by rememberSaveable { mutableStateOf(false) }
    var activeChatSession by remember { mutableStateOf<ActiveChatSession?>(null) }

    val openBounties = (openBountiesState as? UiState.Success)?.data.orEmpty()
    val myPostedBounties = (myPostedBountiesState as? UiState.Success)?.data.orEmpty()
    val myAssignedBounties = (myAssignedBountiesState as? UiState.Success)?.data.orEmpty()
    val myBids = (myBidsState as? UiState.Success)?.data.orEmpty()
    val incomingBids = (incomingBidsState as? UiState.Success)?.data.orEmpty()
    val givenReviews = (givenReviewsState as? UiState.Success)?.data.orEmpty()
    val allMessages = (messagesState as? UiState.Success)?.data.orEmpty()

    val chatThreads = remember(allMessages) { viewModel.buildChatThreads(allMessages) }
    val unreadChatNotifications = remember(notifications) {
        notifications.filter { !it.read && it.typeEnum == NotificationType.NEW_MESSAGE }
    }
    val unreadChatCount = unreadChatNotifications.size
    val unreadChatCountByThread = remember(chatThreads, notifications) {
        viewModel.unreadChatCountByThread(chatThreads, notifications)
    }

    // Automatically mark unread chat notifications for the open chat thread as read
    LaunchedEffect(activeChatSession?.threadKey, unreadChatNotifications) {
        val session = activeChatSession ?: return@LaunchedEffect
        val otherUserId = if (currentUserId == session.requesterId) session.bidderId else session.requesterId
        viewModel.markChatNotificationsRead(
            bountyId = session.bountyId,
            otherUserId = otherUserId,
            notifications = unreadChatNotifications
        )
    }

    val sortedOpenBounties = remember(openBounties, filterState, locationState) {
        viewModel.sortBounties(openBounties)
    }

    val activeBounty = remember(selectedBountyId, openBounties, myPostedBounties, myAssignedBounties) {
        val targetId = selectedBountyId ?: return@remember null
        myPostedBounties.firstOrNull { it.id == targetId }
            ?: myAssignedBounties.firstOrNull { it.id == targetId }
            ?: openBounties.firstOrNull { it.id == targetId }
    }

    val currentLayer = when {
        activeChatSession != null -> ShellLayer.QUICK_CHAT
        showNotifications -> ShellLayer.NOTIFICATIONS
        showPostBounty -> ShellLayer.POST_BOUNTY
        activeBounty != null && showPaymentPage -> ShellLayer.PAYMENT
        activeBounty != null -> ShellLayer.BOUNTY_DETAIL
        else -> ShellLayer.MAIN
    }

    AnimatedContent(
        targetState = currentLayer,
        transitionSpec = {
            when {
                targetState == ShellLayer.POST_BOUNTY -> {
                    (slideInVertically(
                        initialOffsetY = { it / 5 },
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                    ) + fadeIn(tween(260))) togetherWith (fadeOut(tween(180)) + scaleOut(targetScale = 0.97f))
                }
                initialState == ShellLayer.POST_BOUNTY && targetState == ShellLayer.MAIN -> {
                    (fadeIn(tween(240)) + scaleIn(initialScale = 0.97f)) togetherWith
                        (slideOutVertically(targetOffsetY = { it / 5 }, animationSpec = tween(220)) + fadeOut(tween(180)))
                }
                targetState != ShellLayer.MAIN && initialState == ShellLayer.MAIN -> {
                    (slideInHorizontally(
                        initialOffsetX = { it / 4 },
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
                    ) + fadeIn(tween(250))) togetherWith
                        (slideOutHorizontally(targetOffsetX = { -it / 10 }, animationSpec = tween(220)) + fadeOut(tween(180)))
                }
                targetState == ShellLayer.MAIN && initialState != ShellLayer.MAIN -> {
                    (slideInHorizontally(
                        initialOffsetX = { -it / 10 },
                        animationSpec = tween(260, easing = FastOutSlowInEasing)
                    ) + fadeIn(tween(240))) togetherWith
                        (slideOutHorizontally(targetOffsetX = { it / 4 }, animationSpec = tween(220)) + fadeOut(tween(180)))
                }
                else -> {
                    fadeIn(tween(240)) togetherWith fadeOut(tween(180))
                }
            }
        },
        label = "shellOverlayTransition"
    ) { layer ->
        when (layer) {
            ShellLayer.QUICK_CHAT -> {
                val chatSession = activeChatSession
                if (chatSession != null) {
                    QuickChatScreen(
                        session = chatSession,
                        currentUserId = currentUserId,
                        allMessages = allMessages,
                        isBusy = isBusy,
                        onSendMessage = { text ->
                            viewModel.sendQuickMessage(
                                bountyId = chatSession.bountyId,
                                bountyTitle = chatSession.bountyTitle,
                                requesterId = chatSession.requesterId,
                                bidderId = chatSession.bidderId,
                                text = text
                            )
                        },
                        snackbarHostState = snackbarHostState,
                        onBack = { activeChatSession = null }
                    )
                }
            }

            ShellLayer.NOTIFICATIONS -> {
                NotificationsScreen(
                    notifications = notifications,
                    hasSystemNotificationPermission = hasNotifPermission,
                    onRequestNotificationPermission = requestNotificationPermission,
                    onMarkRead = viewModel::markNotificationRead,
                    onMarkAllRead = { viewModel.markAllNotificationsRead(notifications) },
                    onOpenNotification = { notif ->
                        showNotifications = false
                        if (notif.typeEnum == NotificationType.NEW_MESSAGE &&
                            notif.bountyId.isNotBlank() &&
                            notif.senderId.isNotBlank()
                        ) {
                            val matchedBounty = myPostedBounties.firstOrNull { it.id == notif.bountyId }
                                ?: myAssignedBounties.firstOrNull { it.id == notif.bountyId }
                                ?: openBounties.firstOrNull { it.id == notif.bountyId }
                            val matchedThread = chatThreads.firstOrNull {
                                it.bountyId == notif.bountyId &&
                                    (it.requesterId == notif.senderId || it.bidderId == notif.senderId)
                            }
                            val requesterId = matchedBounty?.requesterId
                                ?: matchedThread?.requesterId
                                ?: notif.senderId
                            val bidderId = when {
                                matchedThread != null -> matchedThread.bidderId
                                requesterId == currentUserId -> notif.senderId
                                else -> currentUserId
                            }
                            activeChatSession = ActiveChatSession(
                                bountyId = notif.bountyId,
                                bountyTitle = matchedBounty?.title ?: matchedThread?.bountyTitle ?: "Quick Chat",
                                requesterId = requesterId,
                                bidderId = bidderId,
                                otherPersonName = notif.senderName.ifBlank { matchedThread?.otherPersonName ?: "Neighbor" }
                            )
                        } else if (notif.bountyId.isNotBlank()) {
                            val exists = myPostedBounties.any { it.id == notif.bountyId } ||
                                myAssignedBounties.any { it.id == notif.bountyId } ||
                                openBounties.any { it.id == notif.bountyId }
                            if (exists) selectedBountyId = notif.bountyId
                            else viewModel.showMessage("That task is no longer active.")
                        }
                    },
                    snackbarHostState = snackbarHostState,
                    onBack = { showNotifications = false }
                )
            }

            ShellLayer.POST_BOUNTY -> {
                PostBountyScreen(
                    locationState = locationState,
                    isBusy = isBusy,
                    onRequestLocation = requestLocationAction,
                    onSubmit = { title, desc, cat, budget, slots, slotTime, area, lat, lng ->
                        viewModel.createBounty(
                            title = title,
                            description = desc,
                            category = cat,
                            budgetAmount = budget,
                            slotsTotal = slots,
                            scheduledSlot = slotTime,
                            areaName = area,
                            latitude = lat,
                            longitude = lng,
                            onSuccess = { newId ->
                                showPostBounty = false
                                selectedBountyId = newId
                            }
                        )
                    },
                    snackbarHostState = snackbarHostState,
                    onBack = { showPostBounty = false }
                )
            }

            ShellLayer.PAYMENT -> {
                val bounty = activeBounty
                if (bounty != null) {
                    SimplePaymentScreen(
                        bounty = bounty,
                        isRequester = bounty.requesterId == currentUserId,
                        isAcceptedWorker = currentUserId in bounty.acceptedBidderIds,
                        isBusy = isBusy,
                        onMarkPaid = { method, reference ->
                            viewModel.updatePaymentMilestone(
                                bounty = bounty,
                                method = method,
                                nextStatus = PaymentStatus.RELEASED,
                                advanceAmount = 0L,
                                reference = reference
                            )
                        },
                        onConfirmReceipt = {
                            viewModel.confirmPaymentReceived(bounty)
                        },
                        onShowMessage = viewModel::showMessage,
                        snackbarHostState = snackbarHostState,
                        onBack = { showPaymentPage = false }
                    )
                }
            }

            ShellLayer.BOUNTY_DETAIL -> {
                val bounty = activeBounty
                if (bounty != null) {
                    val bountyIncomingBids = remember(incomingBids, bounty.id, bidSortMode, bounty.budgetAmount) {
                        viewModel.sortIncomingBids(
                            bids = incomingBids.filter { it.bountyId == bounty.id },
                            bountyBudget = bounty.budgetAmount
                        )
                    }
                    val myBidForBounty = remember(myBids, bounty.id) {
                        myBids.firstOrNull { it.bountyId == bounty.id }
                    }
                    val hasRequesterStartedChat = remember(allMessages, bounty.id, bounty.requesterId, currentUserId) {
                        BountyRules.hasRequesterStartedChat(
                            messages = allMessages,
                            bountyId = bounty.id,
                            requesterId = bounty.requesterId,
                            bidderId = currentUserId
                        )
                    }

                    BountyDetailScreen(
                        bounty = bounty,
                        currentUserId = currentUserId,
                        locationState = locationState,
                        incomingBids = bountyIncomingBids,
                        myBid = myBidForBounty,
                        givenReviews = givenReviews,
                        hasRequesterStartedChat = hasRequesterStartedChat,
                        bidSortMode = bidSortMode,
                        isBusy = isBusy,
                        onSelectBidSort = viewModel::selectBidSort,
                        onPlaceBid = { amount, pitch, availability ->
                            viewModel.placeBid(bounty, amount, pitch, availability) {}
                        },
                        onReviseBid = { existing, amount, pitch, availability ->
                            viewModel.reviseBid(bounty, existing, amount, pitch, availability) {}
                        },
                        onWithdrawBid = viewModel::withdrawBid,
                        onAcceptBid = { bid -> viewModel.acceptBid(bounty, bid) },
                        onRejectBid = { bid -> viewModel.rejectBid(bounty, bid) },
                        onOpenChatWithUser = { otherUserId, otherUserName ->
                            val bidderId = if (currentUserId == bounty.requesterId) otherUserId else currentUserId
                            activeChatSession = ActiveChatSession(
                                bountyId = bounty.id,
                                bountyTitle = bounty.title,
                                requesterId = bounty.requesterId,
                                bidderId = bidderId,
                                otherPersonName = otherUserName
                            )
                        },
                        onVerifyStartOtp = { code ->
                            viewModel.verifyStartOtp(bounty, code)
                        },
                        onVerifyFinishOtp = { code ->
                            viewModel.verifyFinishOtp(bounty, code)
                        },
                        onOpenPaymentPage = { showPaymentPage = true },
                        onCompleteBounty = { viewModel.completeBounty(bounty) },
                        onCancelBounty = { viewModel.cancelBounty(bounty) },
                        onSubmitReview = { workerId, rating, comment, tags ->
                            viewModel.submitReview(bounty, workerId, rating, comment, tags) {}
                        },
                        onSubmitCreatorReview = { rating, comment, tags ->
                            viewModel.submitCreatorReview(bounty, rating, comment, tags) {}
                        },
                        snackbarHostState = snackbarHostState,
                        onBack = {
                            showPaymentPage = false
                            selectedBountyId = null
                        }
                    )
                }
            }

            ShellLayer.MAIN -> {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useNavRail = maxWidth >= 600.dp

                    Scaffold(
                        containerColor = MaterialTheme.colorScheme.background,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        floatingActionButton = {
                            AnimatedVisibility(
                                visible = selectedTab == MainTab.EXPLORE || selectedTab == MainTab.ACTIVITY,
                                enter = scaleIn(
                                    initialScale = 0.78f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                ) + fadeIn(tween(200)),
                                exit = scaleOut(targetScale = 0.8f, animationSpec = tween(160)) + fadeOut(tween(150))
                            ) {
                                ExtendedFloatingActionButton(
                                    onClick = { showPostBounty = true },
                                    shape = RoundedCornerShape(18.dp),
                                    icon = { Icon(Icons.Rounded.Add, contentDescription = "Post Work") },
                                    text = {
                                        Text(
                                            text = "Post Work",
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary,
                                    elevation = FloatingActionButtonDefaults.elevation(
                                        defaultElevation = 6.dp,
                                        pressedElevation = 10.dp
                                    ),
                                    modifier = Modifier.testTag("fab_post_bounty")
                                )
                            }
                        },
                        bottomBar = {
                            if (!useNavRail) {
                                Column {
                                    HorizontalDivider(
                                        thickness = 1.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)
                                    )
                                    NavigationBar(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        tonalElevation = 0.dp
                                    ) {
                                        MainTab.entries.forEach { tab ->
                                            val selected = selectedTab == tab
                                            val iconScale by animateFloatAsState(
                                                targetValue = if (selected) 1.12f else 1f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                                    stiffness = Spring.StiffnessMedium
                                                ),
                                                label = "navIconScale"
                                            )
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = { selectedTab = tab },
                                                colors = NavigationBarItemDefaults.colors(
                                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                                ),
                                                icon = {
                                                    BadgedBox(
                                                        badge = {
                                                            if (tab == MainTab.CHATS && unreadChatCount > 0) {
                                                                Badge(
                                                                    containerColor = MaterialTheme.colorScheme.secondary,
                                                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                                                ) {
                                                                    Text(if (unreadChatCount > 9) "9+" else unreadChatCount.toString())
                                                                }
                                                            }
                                                        }
                                                    ) {
                                                        Icon(
                                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                            contentDescription = tab.label,
                                                            modifier = Modifier.graphicsLayer {
                                                                scaleX = iconScale
                                                                scaleY = iconScale
                                                            }
                                                        )
                                                    }
                                                },
                                                label = {
                                                    Text(
                                                        text = tab.label,
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                    )
                                                },
                                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                            )
                                        }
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
                            if (useNavRail) {
                                NavigationRail(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ) {
                                    MainTab.entries.forEach { tab ->
                                        val selected = selectedTab == tab
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = { selectedTab = tab },
                                            colors = NavigationRailItemDefaults.colors(
                                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                            ),
                                            icon = {
                                                BadgedBox(
                                                    badge = {
                                                        if (tab == MainTab.CHATS && unreadChatCount > 0) {
                                                            Badge(
                                                                containerColor = MaterialTheme.colorScheme.secondary,
                                                                contentColor = MaterialTheme.colorScheme.onSecondary
                                                            ) {
                                                                Text(if (unreadChatCount > 9) "9+" else unreadChatCount.toString())
                                                            }
                                                        }
                                                    }
                                                ) {
                                                    Icon(
                                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                        contentDescription = tab.label
                                                    )
                                                }
                                            },
                                            label = { Text(tab.label) },
                                            modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                                        )
                                    }
                                }
                            }

                            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                                AnimatedContent(
                                    targetState = selectedTab,
                                    transitionSpec = {
                                        val direction = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                                        (slideInHorizontally(
                                            initialOffsetX = { width -> direction * (width / 8) },
                                            animationSpec = tween(260, easing = FastOutSlowInEasing)
                                        ) + fadeIn(tween(240)))
                                            .togetherWith(
                                                slideOutHorizontally(
                                                    targetOffsetX = { width -> -direction * (width / 10) },
                                                    animationSpec = tween(200, easing = FastOutSlowInEasing)
                                                ) + fadeOut(tween(180))
                                            )
                                    },
                                    label = "mainTabTransition"
                                ) { tab ->
                                    when (tab) {
                                        MainTab.EXPLORE -> ExploreScreen(
                                            bountiesState = openBountiesState,
                                            myBids = myBids,
                                            unreadNotificationCount = unreadCount,
                                            currentUserId = currentUserId,
                                            locationState = locationState,
                                            filterState = filterState,
                                            sortedBounties = sortedOpenBounties,
                                            onRequestLocation = requestLocationAction,
                                            onEnableDeviceLocation = enableDeviceLocation,
                                            onUpdateManualArea = { manualArea ->
                                                viewModel.setLocating(
                                                    locating = true,
                                                    permissionGranted = locationState.permissionGranted
                                                )
                                                scope.launch {
                                                    val geocoded = LocationHelper.geocodeAddress(context, manualArea)
                                                    viewModel.updateManualArea(manualArea, geocoded)
                                                    if (geocoded != null) {
                                                        viewModel.showMessage("Location pinned to ${geocoded.areaName}. Live distances updated!")
                                                    } else {
                                                        viewModel.showMessage("Area set to $manualArea (tap GPS refresh for exact coordinates).")
                                                    }
                                                }
                                            },
                                            onSearchChange = viewModel::updateSearchQuery,
                                            onSelectCategory = viewModel::selectCategory,
                                            onSelectRadius = viewModel::selectRadiusFilter,
                                            onSelectSortMode = viewModel::selectFeedSort,
                                            onOpenNotifications = { showNotifications = true },
                                            onOpenBounty = { selectedBountyId = it.id },
                                            onOpenPostBounty = { showPostBounty = true }
                                        )
                                        MainTab.CHATS -> ChatInboxScreen(
                                            threads = chatThreads,
                                            unreadCountByThread = unreadChatCountByThread,
                                            onOpenThread = { thread ->
                                                activeChatSession = ActiveChatSession(
                                                    bountyId = thread.bountyId,
                                                    bountyTitle = thread.bountyTitle,
                                                    requesterId = thread.requesterId,
                                                    bidderId = thread.bidderId,
                                                    otherPersonName = thread.otherPersonName
                                                )
                                            },
                                            onBack = { selectedTab = MainTab.EXPLORE }
                                        )
                                        MainTab.ACTIVITY -> ActivityScreen(
                                            myPostedBountiesState = myPostedBountiesState,
                                            myAssignedBountiesState = myAssignedBountiesState,
                                            myBidsState = myBidsState,
                                            incomingBids = incomingBids,
                                            locationState = locationState,
                                            onOpenBounty = { selectedBountyId = it.id },
                                            onOpenBountyById = { id ->
                                                val exists = myPostedBounties.any { it.id == id } ||
                                                    myAssignedBounties.any { it.id == id } ||
                                                    openBounties.any { it.id == id }
                                                if (exists) selectedBountyId = id
                                                else viewModel.showMessage("This task is no longer active.")
                                            }
                                        )
                                        MainTab.PROFILE -> ProfileScreen(
                                            profileState = myProfileState,
                                            reviewsState = receivedReviewsState,
                                            fallbackName = currentUserName,
                                            fallbackEmail = currentUserEmail,
                                            isBusy = isBusy,
                                            updateAvailableVersion = updateAvailableVersion,
                                            onCheckForUpdates = {
                                                viewModel.checkForUpdateManually(
                                                    currentVersionCode = BuildConfig.VERSION_CODE,
                                                    currentVersionName = BuildConfig.VERSION_NAME
                                                )
                                            },
                                            onUpdateProfile = { name, bio, skills, area ->
                                                viewModel.updateMyProfile(name, bio, skills, area) {}
                                            },
                                            onSignOut = {
                                                viewModel.shutdownSession()
                                                onRequestSignOut()
                                            }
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

    val activeUpdateConfig = appUpdateConfig
    val shouldShowUpdatePopup = activeUpdateConfig != null && (
        updateStatus == UpdateStatus.FORCE_UPDATE ||
            (updateStatus == UpdateStatus.OPTIONAL_UPDATE &&
                dismissedUpdateVersion != activeUpdateConfig.latestVersionCode)
        )
    if (shouldShowUpdatePopup && activeUpdateConfig != null) {
        AppUpdateDialog(
            config = activeUpdateConfig,
            isForceUpdate = updateStatus == UpdateStatus.FORCE_UPDATE,
            onDismiss = { viewModel.dismissOptionalUpdate(activeUpdateConfig.latestVersionCode) },
            onShowMessage = viewModel::showMessage
        )
    }
}
