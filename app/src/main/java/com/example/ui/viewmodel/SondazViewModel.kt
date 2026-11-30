package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.CaptainProfile
import com.example.data.model.DoorStatus
import com.example.data.model.PollResponse
import com.example.data.model.VoterRecord
import com.example.data.model.Ward47SampleData
import com.example.data.repository.GitHubSyncRepository
import com.example.data.repository.PrecinctStrategyAiRepository
import com.example.data.repository.SondazFirestoreRepository
import com.example.data.repository.StrategyAiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val VM_TAG = "SondazViewModel"

sealed interface SondazDataState {
    data object Loading : SondazDataState
    data class Ready(
        val profile: CaptainProfile,
        val voters: List<VoterRecord>,
        val responses: List<PollResponse>
    ) : SondazDataState
    data class Error(val message: String) : SondazDataState
}

data class GitHubSyncUiState(
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val isError: Boolean = false,
    val lastCommitUrl: String? = null
)

class SondazViewModel(
    private val firestoreRepository: SondazFirestoreRepository,
    private val gitHubRepository: GitHubSyncRepository,
    private val aiRepository: PrecinctStrategyAiRepository,
    private val currentUserId: String,
    private val currentUserEmail: String,
    private val currentUserName: String
) : ViewModel() {

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _gitHubState = MutableStateFlow(GitHubSyncUiState())
    val gitHubState: StateFlow<GitHubSyncUiState> = _gitHubState.asStateFlow()

    private val _aiState = MutableStateFlow<StrategyAiState>(StrategyAiState.Idle)
    val aiState: StateFlow<StrategyAiState> = _aiState.asStateFlow()

    private var aiJob: Job? = null

    val hasGitHubToken: Boolean
        get() = gitHubRepository.hasConfiguredToken()

    val dataState: StateFlow<SondazDataState> = combine(
        firestoreRepository.observeCaptainProfile(currentUserId),
        firestoreRepository.observeVoters(currentUserId),
        firestoreRepository.observePollResponses(currentUserId)
    ) { profile, voters, responses ->
        val effectiveProfile = profile ?: CaptainProfile(
            id = currentUserId,
            userId = currentUserId,
            displayName = currentUserName.ifBlank { "Ward 47 Captain" },
            email = currentUserEmail.ifBlank { "captain@gmail.com" }
        )
        SondazDataState.Ready(
            profile = effectiveProfile,
            voters = voters,
            responses = responses
        ) as SondazDataState
    }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(VM_TAG, "Error observing Sondaz Firestore data", rootError)
            emit(SondazDataState.Error(rootError.localizedMessage ?: "Unable to sync precinct data."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = SondazDataState.Loading
        )

    init {
        viewModelScope.launch {
            firestoreRepository.ensureCaptainInitialized(
                displayName = currentUserName,
                email = currentUserEmail
            ).onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Could not initialize precinct profile."
            }
        }
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    fun clearGitHubMessage() {
        _gitHubState.value = _gitHubState.value.copy(statusMessage = null, isError = false)
    }

    fun selectPrecinct(precinctNumber: Int) {
        viewModelScope.launch {
            firestoreRepository.updatePrecinctAssignment(precinctNumber)
                .onSuccess {
                    _statusBanner.value = "Assigned to Ward 47, Precinct $precinctNumber."
                }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "Failed to switch precinct."
                }
        }
    }

    fun updateDoorStatus(voterId: String, status: DoorStatus) {
        viewModelScope.launch {
            firestoreRepository.updateDoorStatus(voterId, status)
                .onSuccess {
                    _statusBanner.value = "Door marked as ${status.label}."
                }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "Failed to update door status."
                }
        }
    }

    fun submitThreeQuestionPoll(
        voter: VoterRecord,
        q1AldermanSentiment: String,
        q2KnowsCivicAssembly: String,
        q3SupportsCivicAssembly: String,
        doorNote: String,
        existingResponseId: String? = null,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            firestoreRepository.submitThreeQuestionPoll(
                voter = voter,
                captainEmail = currentUserEmail,
                q1AldermanSentiment = q1AldermanSentiment,
                q2KnowsCivicAssembly = q2KnowsCivicAssembly,
                q3SupportsCivicAssembly = q3SupportsCivicAssembly,
                doorNote = doorNote,
                existingResponseId = existingResponseId
            ).onSuccess {
                _statusBanner.value = "Poll saved for ${voter.fullName}."
                onComplete()
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Could not save poll response."
            }
        }
    }

    fun addWalkUpVoter(
        fullName: String,
        streetAddress: String,
        unit: String,
        zipCode: String,
        precinctNumber: Int,
        onAdded: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val offset = (System.currentTimeMillis() % 7 - 3) * 0.0003
            firestoreRepository.addVoter(
                fullName = fullName,
                streetAddress = streetAddress,
                unit = unit,
                city = "Chicago",
                state = "IL",
                zipCode = zipCode.ifBlank { "60640" },
                precinctNumber = precinctNumber,
                latitude = Ward47SampleData.CENTER_LAT + offset,
                longitude = Ward47SampleData.CENTER_LNG - offset
            ).onSuccess {
                _statusBanner.value = "Added $fullName to Precinct $precinctNumber turf."
                onAdded()
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Could not add voter."
            }
        }
    }

    fun resetSampleWard47Roster(precinctNumber: Int) {
        viewModelScope.launch {
            firestoreRepository.seedSampleWard47Voters(precinctNumber)
                .onSuccess { count ->
                    _statusBanner.value = "Loaded $count sample Ward 47 doors (including 4601 N Paulina St. Ste 402)."
                }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "Failed to load sample voter roster."
                }
        }
    }

    fun saveGitHubConfig(
        owner: String,
        repo: String,
        branch: String,
        voterFilePath: String,
        resultsFilePath: String
    ) {
        viewModelScope.launch {
            firestoreRepository.updateGitHubConfig(
                owner = owner,
                repo = repo,
                branch = branch,
                voterFilePath = voterFilePath,
                resultsFilePath = resultsFilePath
            ).onSuccess {
                _gitHubState.value = GitHubSyncUiState(
                    statusMessage = "Saved GitHub repo settings: $owner/$repo ($branch)"
                )
            }.onFailure { err ->
                _gitHubState.value = GitHubSyncUiState(
                    statusMessage = err.localizedMessage ?: "Failed to save GitHub config.",
                    isError = true
                )
            }
        }
    }

    fun importLocalVoterFileContent(rawText: String, precinctNumber: Int) {
        viewModelScope.launch {
            _gitHubState.value = GitHubSyncUiState(isBusy = true, statusMessage = "Parsing voter file...")
            val parsed = gitHubRepository.parseVoterFileContent(rawText, precinctNumber)
            if (parsed.isEmpty()) {
                _gitHubState.value = GitHubSyncUiState(
                    isBusy = false,
                    statusMessage = "No valid voter rows found. Expected CSV or JSON with full_name and street_address columns.",
                    isError = true
                )
                return@launch
            }
            firestoreRepository.importVotersBatch(parsed, precinctNumber)
                .onSuccess { count ->
                    _gitHubState.value = GitHubSyncUiState(
                        isBusy = false,
                        statusMessage = "Imported $count registered voters into Precinct $precinctNumber."
                    )
                }
                .onFailure { err ->
                    _gitHubState.value = GitHubSyncUiState(
                        isBusy = false,
                        statusMessage = err.localizedMessage ?: "Failed to import voters.",
                        isError = true
                    )
                }
        }
    }

    fun pullVotersFromGitHub(profile: CaptainProfile) {
        viewModelScope.launch {
            _gitHubState.value = GitHubSyncUiState(
                isBusy = true,
                statusMessage = "Pulling ${profile.voterFilePath} from ${profile.githubOwner}/${profile.githubRepo}..."
            )
            gitHubRepository.pullVotersFromGitHub(
                owner = profile.githubOwner,
                repo = profile.githubRepo,
                branch = profile.githubBranch,
                filePath = profile.voterFilePath,
                defaultPrecinct = profile.precinctNumber.toInt()
            ).onSuccess { voters ->
                firestoreRepository.importVotersBatch(voters, profile.precinctNumber.toInt())
                    .onSuccess { count ->
                        _gitHubState.value = GitHubSyncUiState(
                            isBusy = false,
                            statusMessage = "Synced $count voter doors from GitHub (${profile.voterFilePath})."
                        )
                    }
                    .onFailure { err ->
                        _gitHubState.value = GitHubSyncUiState(
                            isBusy = false,
                            statusMessage = err.localizedMessage ?: "Pulled file, but failed saving to Firestore.",
                            isError = true
                        )
                    }
            }.onFailure { err ->
                _gitHubState.value = GitHubSyncUiState(
                    isBusy = false,
                    statusMessage = err.localizedMessage ?: "Failed to pull voters from GitHub.",
                    isError = true
                )
            }
        }
    }

    fun uploadVoterCsvToGitHub(profile: CaptainProfile, voters: List<VoterRecord>) {
        viewModelScope.launch {
            if (voters.isEmpty()) {
                _gitHubState.value = GitHubSyncUiState(
                    statusMessage = "No voter doors in this precinct to upload.",
                    isError = true
                )
                return@launch
            }
            _gitHubState.value = GitHubSyncUiState(
                isBusy = true,
                statusMessage = "Uploading ${voters.size} voters to ${profile.githubOwner}/${profile.githubRepo}..."
            )
            val csv = gitHubRepository.buildVoterCsv(voters)
            val commitMsg = "Sondaz: Update Ward ${profile.wardNumber} Precinct ${profile.precinctNumber} voter roster (${voters.size} doors)"
            gitHubRepository.pushFileToGitHub(
                owner = profile.githubOwner,
                repo = profile.githubRepo,
                branch = profile.githubBranch,
                filePath = profile.voterFilePath,
                contentText = csv,
                commitMessage = commitMsg
            ).onSuccess { commit ->
                firestoreRepository.recordGitHubSyncMetadata(
                    isoTimestamp = commit.committedAtIso,
                    commitSha = commit.commitSha,
                    responseIdsToMarkSynced = emptyList()
                )
                _gitHubState.value = GitHubSyncUiState(
                    isBusy = false,
                    statusMessage = "Uploaded voter CSV (${commit.commitSha}) to ${commit.path}",
                    lastCommitUrl = commit.htmlUrl
                )
            }.onFailure { err ->
                _gitHubState.value = GitHubSyncUiState(
                    isBusy = false,
                    statusMessage = err.localizedMessage ?: "Failed to upload voter file to GitHub.",
                    isError = true
                )
            }
        }
    }

    fun pushPollResultsToGitHub(
        profile: CaptainProfile,
        voters: List<VoterRecord>,
        responses: List<PollResponse>
    ) {
        viewModelScope.launch {
            _gitHubState.value = GitHubSyncUiState(
                isBusy = true,
                statusMessage = "Committing ${responses.size} poll results to GitHub..."
            )
            val jsonPayload = gitHubRepository.buildPollResultsJson(profile, voters, responses)
            val commitMsg = "Sondaz: Ward ${profile.wardNumber} Precinct ${profile.precinctNumber} poll results (${responses.size} responses)"
            gitHubRepository.pushFileToGitHub(
                owner = profile.githubOwner,
                repo = profile.githubRepo,
                branch = profile.githubBranch,
                filePath = profile.resultsFilePath,
                contentText = jsonPayload,
                commitMessage = commitMsg
            ).onSuccess { commit ->
                firestoreRepository.recordGitHubSyncMetadata(
                    isoTimestamp = commit.committedAtIso,
                    commitSha = commit.commitSha,
                    responseIdsToMarkSynced = responses.filter { !it.syncedToGithub }.map { it.id }
                )
                _gitHubState.value = GitHubSyncUiState(
                    isBusy = false,
                    statusMessage = "Committed results (${commit.commitSha}) to ${commit.path}",
                    lastCommitUrl = commit.htmlUrl
                )
            }.onFailure { err ->
                _gitHubState.value = GitHubSyncUiState(
                    isBusy = false,
                    statusMessage = err.localizedMessage ?: "Failed to commit results to GitHub.",
                    isError = true
                )
            }
        }
    }

    fun generateExportJson(
        profile: CaptainProfile,
        voters: List<VoterRecord>,
        responses: List<PollResponse>
    ): String = gitHubRepository.buildPollResultsJson(profile, voters, responses)

    fun generateExportVoterCsv(voters: List<VoterRecord>): String =
        gitHubRepository.buildVoterCsv(voters)

    fun runDeepThinkingAnalysis(
        profile: CaptainProfile,
        voters: List<VoterRecord>,
        responses: List<PollResponse>,
        captainQuestion: String
    ) {
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            aiRepository.streamPrecinctAnalysis(
                profile = profile,
                voters = voters,
                responses = responses,
                captainQuestion = captainQuestion
            ).collect { state ->
                _aiState.value = state
            }
        }
    }
}
