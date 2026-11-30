package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DoorFront
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DoorFront
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.configureAppCheck
import com.example.data.firebase.signOutFromGoogle
import com.example.data.model.VoterRecord
import com.example.data.repository.GitHubSyncRepository
import com.example.data.repository.PrecinctStrategyAiRepository
import com.example.data.repository.SondazFirestoreRepository
import com.example.ui.screens.CanvassScreen
import com.example.ui.screens.GitHubRepoScreen
import com.example.ui.screens.ResultsAndStrategyScreen
import com.example.ui.screens.SondazAuthScreen
import com.example.ui.screens.ThreeQuestionPollSheet
import com.example.ui.screens.TurfMapScreen
import com.example.ui.theme.DsaRed
import com.example.ui.theme.DsaWhite
import com.example.ui.theme.HelveticaFontFamily
import com.example.ui.theme.SondazTheme
import com.example.ui.theme.SondazThemeMode
import com.example.ui.theme.ThemePreferenceStore
import com.example.ui.viewmodel.SondazDataState
import com.example.ui.viewmodel.SondazViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1 (MANDATORY): Configure Firebase App Check with launch intent before UI/ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            var themeMode by remember { mutableStateOf(ThemePreferenceStore.load(context)) }
            val updateThemeMode: (SondazThemeMode) -> Unit = { mode ->
                themeMode = mode
                ThemePreferenceStore.save(context, mode)
            }

            SondazTheme(themeMode = themeMode) {
                SondazRootApp(
                    themeMode = themeMode,
                    onThemeModeChange = updateThemeMode
                )
            }
        }
    }
}

private enum class SondazTab(
    val routeId: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    CANVASS("canvass", "Canvass", Icons.Filled.DoorFront, Icons.Outlined.DoorFront),
    MAP("turf_map", "Turf Map", Icons.Filled.Map, Icons.Outlined.Map),
    RESULTS("results", "Results", Icons.Filled.BarChart, Icons.Outlined.BarChart),
    GITHUB("github_repo", "GitHub", Icons.Filled.CloudSync, Icons.Outlined.CloudSync)
}

@Composable
private fun SondazRootApp(
    themeMode: SondazThemeMode,
    onThemeModeChange: (SondazThemeMode) -> Unit
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        SondazAuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        key(user.uid) {
            SondazAuthenticatedShell(
                currentUserId = user.uid,
                currentUserEmail = user.email.orEmpty(),
                currentUserName = user.displayName.orEmpty(),
                themeMode = themeMode,
                onThemeModeChange = onThemeModeChange,
                onSignedOut = { currentUser = null }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SondazAuthenticatedShell(
    currentUserId: String,
    currentUserEmail: String,
    currentUserName: String,
    themeMode: SondazThemeMode,
    onThemeModeChange: (SondazThemeMode) -> Unit,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val colors = MaterialTheme.colorScheme

    val viewModel: SondazViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                SondazViewModel(
                    firestoreRepository = SondazFirestoreRepository(db),
                    gitHubRepository = GitHubSyncRepository(),
                    aiRepository = PrecinctStrategyAiRepository(),
                    currentUserId = currentUserId,
                    currentUserEmail = currentUserEmail,
                    currentUserName = currentUserName
                )
            }
        }
    )

    val dataState by viewModel.dataState.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val gitHubState by viewModel.gitHubState.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(SondazTab.CANVASS) }
    var activePollVoter by remember { mutableStateOf<VoterRecord?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner) {
        val message = statusBanner
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.dismissBanner()
        }
    }

    if (currentTab != SondazTab.CANVASS) {
        BackHandler {
            currentTab = SondazTab.CANVASS
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        val mainContent: @Composable (Modifier) -> Unit = { contentModifier ->
            Box(
                modifier = contentModifier
                    .fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxSize()
                ) {
                    when (val state = dataState) {
                        SondazDataState.Loading -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator(color = DsaRed)
                                Text(
                                    text = "Syncing 47th Ward Precinct...",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.onBackground,
                                    modifier = Modifier.padding(top = 12.dp)
                                )
                            }
                        }
                        is SondazDataState.Error -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "Sync Error",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = DsaRed
                                )
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onBackground,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                        }
                        is SondazDataState.Ready -> {
                            when (currentTab) {
                                SondazTab.CANVASS -> CanvassScreen(
                                    profile = state.profile,
                                    voters = state.voters,
                                    responses = state.responses,
                                    onOpenPollForVoter = { voter -> activePollVoter = voter },
                                    onQuickMarkStatus = { voterId, status ->
                                        viewModel.updateDoorStatus(voterId, status)
                                    },
                                    onChangePrecinct = { precinct ->
                                        viewModel.selectPrecinct(precinct)
                                    },
                                    onAddWalkUpVoter = { name, street, unit, zip ->
                                        viewModel.addWalkUpVoter(
                                            fullName = name,
                                            streetAddress = street,
                                            unit = unit,
                                            zipCode = zip,
                                            precinctNumber = state.profile.precinctNumber.toInt()
                                        )
                                    }
                                )
                                SondazTab.MAP -> TurfMapScreen(
                                    profile = state.profile,
                                    voters = state.voters,
                                    onOpenPollForVoter = { voter -> activePollVoter = voter }
                                )
                                SondazTab.RESULTS -> ResultsAndStrategyScreen(
                                    profile = state.profile,
                                    voters = state.voters,
                                    responses = state.responses,
                                    aiState = aiState,
                                    onRunDeepAnalysis = { question ->
                                        viewModel.runDeepThinkingAnalysis(
                                            profile = state.profile,
                                            voters = state.voters,
                                            responses = state.responses,
                                            captainQuestion = question
                                        )
                                    },
                                    onEditVoterPoll = { voter -> activePollVoter = voter }
                                )
                                SondazTab.GITHUB -> GitHubRepoScreen(
                                    profile = state.profile,
                                    voters = state.voters,
                                    responses = state.responses,
                                    gitHubState = gitHubState,
                                    hasGitHubToken = viewModel.hasGitHubToken,
                                    themeMode = themeMode,
                                    onThemeModeChange = onThemeModeChange,
                                    onSaveGitHubConfig = { o, r, b, vp, rp ->
                                        viewModel.saveGitHubConfig(o, r, b, vp, rp)
                                    },
                                    onImportLocalFileContent = { raw ->
                                        viewModel.importLocalVoterFileContent(
                                            rawText = raw,
                                            precinctNumber = state.profile.precinctNumber.toInt()
                                        )
                                    },
                                    onPullVotersFromGitHub = {
                                        viewModel.pullVotersFromGitHub(state.profile)
                                    },
                                    onUploadVoterCsvToGitHub = {
                                        viewModel.uploadVoterCsvToGitHub(state.profile, state.voters)
                                    },
                                    onPushResultsToGitHub = {
                                        viewModel.pushPollResultsToGitHub(
                                            state.profile,
                                            state.voters,
                                            state.responses
                                        )
                                    },
                                    onResetSampleRoster = {
                                        viewModel.resetSampleWard47Roster(state.profile.precinctNumber.toInt())
                                    },
                                    onBuildExportJson = {
                                        viewModel.generateExportJson(
                                            state.profile,
                                            state.voters,
                                            state.responses
                                        )
                                    },
                                    onBuildExportCsv = {
                                        viewModel.generateExportVoterCsv(state.voters)
                                    },
                                    onChangePrecinct = { precinct ->
                                        viewModel.selectPrecinct(precinct)
                                    },
                                    onSignOut = {
                                        signOutFromGoogle(
                                            credentialManager = credentialManager,
                                            scope = scope,
                                            onSignOutComplete = onSignedOut
                                        )
                                    }
                                )
                            }

                            // 3-Question Polling Modal Sheet (shared by Canvass, Turf Map, and Results edit)
                            val pollVoter = activePollVoter
                            if (pollVoter != null) {
                                val existingResp = state.responses.firstOrNull { it.voterId == pollVoter.id }
                                ThreeQuestionPollSheet(
                                    voter = pollVoter,
                                    existingResponse = existingResp,
                                    onDismiss = { activePollVoter = null },
                                    onMarkOutcome = { status ->
                                        viewModel.updateDoorStatus(pollVoter.id, status)
                                        activePollVoter = null
                                    },
                                    onSubmitPoll = { q1, q2, q3, note ->
                                        viewModel.submitThreeQuestionPoll(
                                            voter = pollVoter,
                                            q1AldermanSentiment = q1,
                                            q2KnowsCivicAssembly = q2,
                                            q3SupportsCivicAssembly = q3,
                                            doorNote = note,
                                            existingResponseId = existingResp?.id,
                                            onComplete = { activePollVoter = null }
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        Scaffold(
            containerColor = colors.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "SONDAZ",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = HelveticaFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.onSurface
                            )
                            Surface(
                                color = DsaRed,
                                shape = MaterialTheme.shapes.extraSmall
                            ) {
                                Text(
                                    text = "W47",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DsaWhite,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    },
                    actions = {
                        val nextMode = when (themeMode) {
                            SondazThemeMode.SYSTEM -> SondazThemeMode.DARK
                            SondazThemeMode.DARK -> SondazThemeMode.LIGHT
                            SondazThemeMode.LIGHT -> SondazThemeMode.SYSTEM
                        }
                        val themeIcon = when (themeMode) {
                            SondazThemeMode.SYSTEM -> Icons.Filled.BrightnessAuto
                            SondazThemeMode.DARK -> Icons.Filled.DarkMode
                            SondazThemeMode.LIGHT -> Icons.Filled.LightMode
                        }
                        IconButton(
                            onClick = { onThemeModeChange(nextMode) },
                            modifier = Modifier.testTag("toggle_theme_mode_button")
                        ) {
                            Icon(
                                imageVector = themeIcon,
                                contentDescription = "Theme: ${themeMode.label}. Tap to switch to ${nextMode.label}",
                                tint = colors.onSurface
                            )
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = colors.surface,
                        titleContentColor = colors.onSurface
                    )
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = colors.surface,
                        tonalElevation = 0.dp
                    ) {
                        SondazTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = DsaWhite,
                                    selectedTextColor = DsaRed,
                                    indicatorColor = DsaRed,
                                    unselectedIconColor = colors.onSurfaceVariant,
                                    unselectedTextColor = colors.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.routeId}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            if (useNavRail) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavigationRail(
                        containerColor = colors.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        SondazTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = DsaWhite,
                                    selectedTextColor = DsaRed,
                                    indicatorColor = DsaRed,
                                    unselectedIconColor = colors.onSurfaceVariant,
                                    unselectedTextColor = colors.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("rail_tab_${tab.routeId}")
                            )
                        }
                    }
                    mainContent(Modifier.weight(1f))
                }
            } else {
                mainContent(Modifier.padding(innerPadding))
            }
        }
    }
}
