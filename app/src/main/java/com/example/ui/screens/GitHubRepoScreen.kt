package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.CaptainProfile
import com.example.data.model.PollResponse
import com.example.data.model.VoterRecord
import com.example.ui.theme.DsaBlack
import com.example.ui.theme.DsaRed
import com.example.ui.theme.DsaWhite
import com.example.ui.theme.LocalSondazColors
import com.example.ui.theme.SondazThemeMode
import com.example.ui.viewmodel.GitHubSyncUiState

@Composable
fun GitHubRepoScreen(
    profile: CaptainProfile,
    voters: List<VoterRecord>,
    responses: List<PollResponse>,
    gitHubState: GitHubSyncUiState,
    hasGitHubToken: Boolean,
    themeMode: SondazThemeMode,
    onThemeModeChange: (SondazThemeMode) -> Unit,
    onSaveGitHubConfig: (owner: String, repo: String, branch: String, voterPath: String, resultsPath: String) -> Unit,
    onImportLocalFileContent: (String) -> Unit,
    onPullVotersFromGitHub: () -> Unit,
    onUploadVoterCsvToGitHub: () -> Unit,
    onPushResultsToGitHub: () -> Unit,
    onResetSampleRoster: () -> Unit,
    onBuildExportJson: () -> String,
    onBuildExportCsv: () -> String,
    onChangePrecinct: (Int) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val sondazColors = LocalSondazColors.current

    var owner by remember(profile.githubOwner) { mutableStateOf(profile.githubOwner) }
    var repo by remember(profile.githubRepo) { mutableStateOf(profile.githubRepo) }
    var branch by remember(profile.githubBranch) { mutableStateOf(profile.githubBranch) }
    var voterFilePath by remember(profile.voterFilePath) { mutableStateOf(profile.voterFilePath) }
    var resultsFilePath by remember(profile.resultsFilePath) { mutableStateOf(profile.resultsFilePath) }
    var showPrecinctDialog by remember { mutableStateOf(false) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { text ->
                onImportLocalFileContent(text)
            }
        }
    }

    val unsyncedCount = responses.count { !it.syncedToGithub }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Status Banner from GitHub operations
        if (gitHubState.statusMessage != null) {
            item(key = "gh_status_banner") {
                Surface(
                    color = if (gitHubState.isError) colors.errorContainer else sondazColors.secondaryActionBg,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.5.dp, sondazColors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (gitHubState.isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = DsaRed,
                                strokeWidth = 2.dp
                            )
                        }
                        Text(
                            text = gitHubState.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (gitHubState.isError) colors.onErrorContainer else sondazColors.secondaryActionContent
                        )
                    }
                }
            }
        }

        // GitHub Repository Configuration Card
        item(key = "gh_repo_config") {
            Card(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(2.dp, sondazColors.cardBorder),
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Storage,
                                contentDescription = null,
                                tint = DsaRed,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "GITHUB REPO BACKEND",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onSurface
                            )
                        }
                        Surface(
                            color = if (hasGitHubToken) DsaRed else sondazColors.accentChipBg,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = if (hasGitHubToken) "TOKEN READY" else "READ-ONLY MODE",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hasGitHubToken) DsaWhite else sondazColors.accentChipContent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = "Host your 47th Ward registered voter CSV files and live precinct poll JSON results directly in GitHub.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )

                    if (!hasGitHubToken) {
                        Surface(
                            color = sondazColors.polledCardSurface,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, colors.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Public repo pulls work right away. To commit voter files & poll results directly to GitHub, add GITHUB_TOKEN (contents:write) in the AI Studio Secrets panel.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurface,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = owner,
                            onValueChange = { owner = it },
                            label = { Text("GitHub Owner") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("github_owner_input")
                        )
                        OutlinedTextField(
                            value = branch,
                            onValueChange = { branch = it },
                            label = { Text("Branch") },
                            singleLine = true,
                            modifier = Modifier.width(104.dp)
                        )
                    }

                    OutlinedTextField(
                        value = repo,
                        onValueChange = { repo = it },
                        label = { Text("Repository Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("github_repo_input")
                    )

                    OutlinedTextField(
                        value = voterFilePath,
                        onValueChange = { voterFilePath = it },
                        label = { Text("Registered Voter File Path (CSV/JSON)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("github_voter_path_input")
                    )

                    OutlinedTextField(
                        value = resultsFilePath,
                        onValueChange = { resultsFilePath = it },
                        label = { Text("Poll Results File Path (JSON)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("github_results_path_input")
                    )

                    Button(
                        onClick = {
                            onSaveGitHubConfig(owner, repo, branch, voterFilePath, resultsFilePath)
                        },
                        enabled = !gitHubState.isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = sondazColors.secondaryActionBg,
                            contentColor = sondazColors.secondaryActionContent
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .testTag("save_github_config_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Save,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Save Repository Settings", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Registered Voter Files Sync Card
        item(key = "voter_file_sync") {
            Card(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.5.dp, sondazColors.cardBorder),
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "REGISTERED VOTER FILES (${voters.size} DOORS)",
                        style = MaterialTheme.typography.labelMedium,
                        color = DsaRed
                    )
                    Text(
                        text = "Sample Precinct 14 roster anchored at Adam Edward Cornelius, 4601 N Paulina St. Ste 402, Chicago, IL 60640. Import a voter file or sync with GitHub below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )

                    Button(
                        onClick = onUploadVoterCsvToGitHub,
                        enabled = !gitHubState.isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = DsaRed, contentColor = DsaWhite),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .testTag("upload_voters_github_button")
                    ) {
                        Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Upload Voter CSV to GitHub", style = MaterialTheme.typography.labelLarge)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPullVotersFromGitHub,
                            enabled = !gitHubState.isBusy,
                            border = BorderStroke(1.5.dp, sondazColors.cardBorder),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 54.dp)
                                .testTag("pull_voters_github_button")
                        ) {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null, tint = colors.onSurface, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pull GitHub", color = colors.onSurface, style = MaterialTheme.typography.labelLarge)
                        }

                        OutlinedButton(
                            onClick = {
                                filePickerLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "application/json", "text/plain", "*/*"))
                            },
                            enabled = !gitHubState.isBusy,
                            border = BorderStroke(1.5.dp, sondazColors.cardBorder),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 54.dp)
                                .testTag("import_local_voter_file_button")
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = colors.onSurface, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Import File", color = colors.onSurface, style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val csv = onBuildExportCsv()
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Sondaz Ward ${profile.wardNumber} Precinct ${profile.precinctNumber} Voters CSV")
                                    putExtra(Intent.EXTRA_TEXT, csv)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Export Voter CSV"))
                            },
                            border = BorderStroke(1.dp, colors.outline),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp)
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, tint = colors.onSurface, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export CSV", color = colors.onSurface, style = MaterialTheme.typography.labelMedium)
                        }

                        OutlinedButton(
                            onClick = onResetSampleRoster,
                            enabled = !gitHubState.isBusy,
                            border = BorderStroke(1.dp, colors.outline),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp)
                                .testTag("reset_sample_roster_button")
                        ) {
                            Icon(Icons.Filled.RestartAlt, contentDescription = null, tint = colors.onSurface, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Load Sample", color = colors.onSurface, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // Live Poll Results Commit Card
        item(key = "results_github_push") {
            Card(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(2.dp, DsaRed),
                colors = CardDefaults.cardColors(containerColor = sondazColors.polledCardSurface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "LIVE POLL RESULTS IN GITHUB",
                        style = MaterialTheme.typography.labelMedium,
                        color = DsaRed
                    )
                    Text(
                        text = "${responses.size} total responses recorded • $unsyncedCount pending GitHub commit",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.onSurface
                    )
                    if (!profile.lastCommitSha.isNullOrBlank()) {
                        Text(
                            text = "Last commit: ${profile.lastCommitSha} (${profile.lastGithubSyncAt.orEmpty()})",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                    }

                    Button(
                        onClick = onPushResultsToGitHub,
                        enabled = !gitHubState.isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = DsaRed, contentColor = DsaWhite),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 58.dp)
                            .testTag("push_results_github_button")
                    ) {
                        Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Commit Poll Results JSON to GitHub", style = MaterialTheme.typography.labelLarge)
                    }

                    OutlinedButton(
                        onClick = {
                            val json = onBuildExportJson()
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/json"
                                putExtra(Intent.EXTRA_SUBJECT, "Sondaz Ward ${profile.wardNumber} P${profile.precinctNumber} Results")
                                putExtra(Intent.EXTRA_TEXT, json)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share Poll Results JSON"))
                        },
                        border = BorderStroke(1.5.dp, sondazColors.cardBorder),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .testTag("share_results_json_button")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, tint = colors.onSurface, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Share / Inspect Results JSON", color = colors.onSurface, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Precinct Captain Account & Appearance Card
        item(key = "captain_account_card") {
            Card(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.5.dp, sondazColors.cardBorder),
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "PRECINCT CAPTAIN ACCOUNT",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant
                    )
                    Text(
                        text = profile.displayName,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.onSurface
                    )
                    Text(
                        text = "${profile.email}  •  Ward ${profile.wardNumber}, Precinct ${profile.precinctNumber}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )

                    HorizontalDivider(color = colors.outlineVariant)

                    Text(
                        text = "APPEARANCE",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SondazThemeMode.entries.forEach { mode ->
                            val selected = themeMode == mode
                            FilterChip(
                                selected = selected,
                                onClick = { onThemeModeChange(mode) },
                                label = {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = DsaRed,
                                    selectedLabelColor = DsaWhite,
                                    containerColor = colors.surfaceVariant,
                                    labelColor = colors.onSurface
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_mode_${mode.name.lowercase()}")
                            )
                        }
                    }

                    HorizontalDivider(color = colors.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showPrecinctDialog = true },
                            border = BorderStroke(1.5.dp, sondazColors.cardBorder),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 54.dp)
                        ) {
                            Text("Switch Precinct", color = colors.onSurface, style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            border = BorderStroke(1.5.dp, DsaRed),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 54.dp)
                                .testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = null,
                                tint = DsaRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sign Out", color = DsaRed, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }

    if (showPrecinctDialog) {
        PrecinctPickerDialog(
            currentPrecinct = profile.precinctNumber.toInt(),
            onDismiss = { showPrecinctDialog = false },
            onConfirm = { newPrecinct ->
                onChangePrecinct(newPrecinct)
                showPrecinctDialog = false
            }
        )
    }
}
