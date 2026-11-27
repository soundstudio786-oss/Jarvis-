package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.firebase.attemptAutoSignIn
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.signOut
import com.example.domain.model.WorkspaceDepartment
import com.example.ui.navigation.JarvisRoute
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CommandScreen
import com.example.ui.screens.CorpScreen
import com.example.ui.screens.ModelsAndReportsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.SystemScreen
import com.example.ui.screens.TaskManagerScreen
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.viewmodel.FirestoreFeedState
import com.example.ui.viewmodel.JarvisViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun JarvisApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    LaunchedEffect(Unit) {
        if (auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedJarvisWorkspace(
                currentUserId = user.uid,
                displayName = user.displayName ?: "Boss",
                onSignOut = {
                    signOut(credentialManager = credentialManager, scope = scope)
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedJarvisWorkspace(
    currentUserId: String,
    displayName: String,
    onSignOut: () -> Unit
) {
    val viewModel: JarvisViewModel = viewModel(
        key = currentUserId,
        factory = JarvisViewModel.provideFactory(
            currentUserId = currentUserId,
            displayName = displayName
        )
    )

    val navState by viewModel.navState.collectAsStateWithLifecycle()
    val feedState by viewModel.feedState.collectAsStateWithLifecycle()
    val transient by viewModel.transient.collectAsStateWithLifecycle()
    val localPrefs by viewModel.localVoicePrefs.collectAsStateWithLifecycle()
    val listeningState by viewModel.listeningState.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val availableFemaleVoices by viewModel.availableFemaleVoices.collectAsStateWithLifecycle()
    val voiceError by viewModel.voiceError.collectAsStateWithLifecycle()
    val liveState by viewModel.liveState.collectAsStateWithLifecycle()
    val liveTranscripts by viewModel.liveTranscripts.collectAsStateWithLifecycle()
    val liveError by viewModel.liveError.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(transient.snackbarMessage) {
        val msg = transient.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    BackHandler(enabled = navState.canNavigateBack || navState.currentRoute != JarvisRoute.COMMAND) {
        viewModel.navigateBack()
    }

    val isStopped = (feedState as? FirestoreFeedState.Ready)?.data?.settings?.emergencyStopped == true
    val primaryNavRoutes = remember { JarvisRoute.entries.filter { it.showInPrimaryNav } }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
    ) {
        val useNavigationRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavigationRail) {
                NavigationRail(
                    containerColor = ObsidianSurface,
                    modifier = Modifier
                        .fillMaxHeight()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    Spacer(modifier = Modifier.height(12.dp))
                    JarvisRoute.entries.forEach { route ->
                        val selected = navState.currentRoute == route
                        val label = stringResource(route.labelRes)
                        NavigationRailItem(
                            selected = selected,
                            onClick = { viewModel.navigateTo(route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) route.selectedIcon else route.unselectedIcon,
                                    contentDescription = label
                                )
                            },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = HoloCyan,
                                selectedTextColor = HoloCyan,
                                indicatorColor = HoloCyan.copy(alpha = 0.16f)
                            ),
                            modifier = Modifier.testTag("rail_${route.routeId}")
                        )
                    }
                }
            }

            Scaffold(
                containerColor = ObsidianVoid,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = ObsidianSurface,
                            titleContentColor = HoloCyan
                        ),
                        title = {
                            Column {
                                Text(
                                    text = "J.A.R.V.I.S.",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = HoloCyan
                                )
                                Text(
                                    text = "${navState.activeDepartment.title.uppercase()} • ${stringResource(navState.currentRoute.labelRes).uppercase()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("topbar_department_route_label")
                                )
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { viewModel.navigateTo(JarvisRoute.SYSTEM) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("topbar_system_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = "System & Memory Settings",
                                    tint = if (navState.currentRoute == JarvisRoute.SYSTEM) HoloCyan else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = { viewModel.emergencyStopAll() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isStopped) EmeraldOnline else CrimsonAlert
                                ),
                                modifier = Modifier
                                    .padding(end = 10.dp)
                                    .height(38.dp)
                                    .testTag("emergency_stop_button")
                            ) {
                                Icon(
                                    imageVector = if (isStopped) Icons.Default.PlayArrow else Icons.Default.PowerSettingsNew,
                                    contentDescription = "Emergency Stop Toggle",
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isStopped) {
                                        " " + stringResource(R.string.emergency_resume_label)
                                    } else {
                                        " " + stringResource(R.string.emergency_stop_label)
                                    },
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    )
                },
                bottomBar = {
                    if (!useNavigationRail) {
                        NavigationBar(
                            containerColor = ObsidianSurface
                        ) {
                            primaryNavRoutes.forEach { route ->
                                val selected = navState.currentRoute == route
                                val label = stringResource(route.labelRes)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.navigateTo(route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) route.selectedIcon else route.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = { Text(label, maxLines = 1) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = HoloCyan,
                                        selectedTextColor = HoloCyan,
                                        indicatorColor = HoloCyan.copy(alpha = 0.16f)
                                    ),
                                    modifier = Modifier.testTag("nav_${route.routeId}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    // Persistent State-Managed Department Context Switcher
                    DepartmentSwitcherBar(
                        activeDepartment = navState.activeDepartment,
                        onSelectDepartment = { viewModel.selectDepartment(it) }
                    )

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when (val feed = feedState) {
                            is FirestoreFeedState.Loading -> {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    CircularProgressIndicator(color = HoloCyan)
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "Syncing JARVIS neural workspace...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            is FirestoreFeedState.Error -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = "Workspace Sync Error",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = CrimsonAlert
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = feed.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Button(onClick = onSignOut) {
                                        Text("Sign Out & Retry")
                                    }
                                }
                            }

                            is FirestoreFeedState.Ready -> {
                                AnimatedContent(
                                    targetState = navState.currentRoute,
                                    label = "jarvis_route_transition"
                                ) { route ->
                                    when (route) {
                                        JarvisRoute.COMMAND -> CommandScreen(
                                            data = feed.data,
                                            navState = navState,
                                            transient = transient,
                                            listeningState = listeningState,
                                            isSpeaking = isSpeaking,
                                            partialTranscript = partialTranscript,
                                            liveState = liveState,
                                            liveTranscripts = liveTranscripts,
                                            voiceError = voiceError,
                                            liveError = liveError,
                                            viewModel = viewModel,
                                            onNavigateToTasks = { viewModel.navigateTo(JarvisRoute.TASKS) }
                                        )

                                        JarvisRoute.TASKS -> TaskManagerScreen(
                                            data = feed.data,
                                            navState = navState,
                                            viewModel = viewModel
                                        )

                                        JarvisRoute.CORP -> CorpScreen(
                                            data = feed.data,
                                            transient = transient,
                                            viewModel = viewModel
                                        )

                                        JarvisRoute.STUDIO -> StudioScreen(
                                            transient = transient,
                                            viewModel = viewModel
                                        )

                                        JarvisRoute.MODELS -> ModelsAndReportsScreen(
                                            data = feed.data,
                                            transient = transient,
                                            viewModel = viewModel
                                        )

                                        JarvisRoute.SYSTEM -> SystemScreen(
                                            data = feed.data,
                                            localPrefs = localPrefs,
                                            availableFemaleVoices = availableFemaleVoices,
                                            viewModel = viewModel,
                                            onSignOut = onSignOut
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

@Composable
private fun DepartmentSwitcherBar(
    activeDepartment: WorkspaceDepartment,
    onSelectDepartment: (WorkspaceDepartment) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianSurface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WorkspaceDepartment.entries.forEach { dept ->
                val selected = dept == activeDepartment
                FilterChip(
                    selected = selected,
                    onClick = { onSelectDepartment(dept) },
                    label = {
                        Text(
                            text = "${dept.shortCode} • ${dept.title}",
                            style = MaterialTheme.typography.labelMedium
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = HoloCyan.copy(alpha = 0.22f),
                        selectedLabelColor = HoloCyan
                    ),
                    modifier = Modifier.testTag("dept_chip_${dept.name.lowercase()}")
                )
            }
        }
        HorizontalDivider(color = ObsidianOutline.copy(alpha = 0.7f))
    }
}
