package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoorFront
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CaptainProfile
import com.example.data.model.DoorStatus
import com.example.data.model.PollQuestions
import com.example.data.model.PollResponse
import com.example.data.model.VoterRecord
import com.example.ui.theme.DsaBlack
import com.example.ui.theme.DsaBlackTint2
import com.example.ui.theme.DsaBlackTint3
import com.example.ui.theme.DsaRed
import com.example.ui.theme.DsaRedTint3
import com.example.ui.theme.DsaRedTint4
import com.example.ui.theme.DsaWhite
import com.example.ui.theme.LocalSondazColors

private enum class DoorFilter(val label: String) {
    ALL("All Doors"),
    TO_KNOCK("To Knock"),
    POLLED("Polled"),
    NOT_HOME("Not Home")
}

@Composable
fun CanvassScreen(
    profile: CaptainProfile,
    voters: List<VoterRecord>,
    responses: List<PollResponse>,
    onOpenPollForVoter: (VoterRecord) -> Unit,
    onQuickMarkStatus: (String, DoorStatus) -> Unit,
    onChangePrecinct: (Int) -> Unit,
    onAddWalkUpVoter: (fullName: String, street: String, unit: String, zip: String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val sondazColors = LocalSondazColors.current

    var selectedFilter by remember { mutableStateOf(DoorFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var showAddDoorDialog by remember { mutableStateOf(false) }
    var showPrecinctDialog by remember { mutableStateOf(false) }

    val responseByVoterId = remember(responses) {
        responses.associateBy { it.voterId }
    }

    val nextUnvisitedVoter = remember(voters) {
        voters.firstOrNull { it.parsedStatus == DoorStatus.NOT_VISITED }
    }

    val filteredVoters = remember(voters, selectedFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        voters.filter { voter ->
            val matchesFilter = when (selectedFilter) {
                DoorFilter.ALL -> true
                DoorFilter.TO_KNOCK -> voter.parsedStatus == DoorStatus.NOT_VISITED
                DoorFilter.POLLED -> voter.parsedStatus == DoorStatus.POLLED
                DoorFilter.NOT_HOME -> voter.parsedStatus == DoorStatus.NOT_HOME
            }
            val matchesSearch = q.isEmpty() ||
                voter.fullName.lowercase().contains(q) ||
                voter.streetAddress.lowercase().contains(q) ||
                voter.unit.lowercase().contains(q)
            matchesFilter && matchesSearch
        }
    }

    val polledCount = voters.count { it.parsedStatus == DoorStatus.POLLED }
    val knockedCount = voters.count { it.parsedStatus != DoorStatus.NOT_VISITED }
    val progressFraction = if (voters.isEmpty()) 0f else knockedCount.toFloat() / voters.size.toFloat()

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Bold DSA Red Precinct Captain Banner + 1-Tap Next Door shortcut
            item(key = "precinct_banner") {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = DsaRed),
                    border = BorderStroke(2.dp, sondazColors.cardBorder),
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
                            Column {
                                Text(
                                    text = "WARD ${profile.wardNumber} • PRECINCT ${profile.precinctNumber}",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = DsaWhite
                                )
                                Text(
                                    text = "Captain: ${profile.displayName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DsaRedTint4
                                )
                            }
                            Surface(
                                color = DsaBlack,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { showPrecinctDialog = true }
                                    .testTag("switch_precinct_button")
                            ) {
                                Text(
                                    text = "CHANGE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DsaWhite,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "$polledCount Polled • $knockedCount / ${voters.size} Doors Knocked",
                                style = MaterialTheme.typography.labelMedium,
                                color = DsaWhite
                            )
                            Text(
                                text = "${(progressFraction * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = DsaWhite
                            )
                        }

                        LinearProgressIndicator(
                            progress = { progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = DsaWhite,
                            trackColor = DsaBlack.copy(alpha = 0.35f)
                        )

                        if (nextUnvisitedVoter != null) {
                            Surface(
                                color = DsaWhite,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onOpenPollForVoter(nextUnvisitedVoter) }
                                    .testTag("next_door_quick_button")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "NEXT DOOR TO KNOCK",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = DsaRed
                                        )
                                        Text(
                                            text = "${nextUnvisitedVoter.fullName} • ${nextUnvisitedVoter.streetAddress}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = DsaBlack,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = "Open next door poll",
                                        tint = DsaRed,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Search bar
            item(key = "search_bar") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search neighbor name or street (e.g. Paulina)") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Search doors",
                            tint = colors.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Clear search"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voter_search_input")
                )
            }

            // Filter Chips
            item(key = "filter_chips") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DoorFilter.entries.forEach { filter ->
                        val count = when (filter) {
                            DoorFilter.ALL -> voters.size
                            DoorFilter.TO_KNOCK -> voters.count { it.parsedStatus == DoorStatus.NOT_VISITED }
                            DoorFilter.POLLED -> voters.count { it.parsedStatus == DoorStatus.POLLED }
                            DoorFilter.NOT_HOME -> voters.count { it.parsedStatus == DoorStatus.NOT_HOME }
                        }
                        val selected = selectedFilter == filter
                        FilterChip(
                            selected = selected,
                            onClick = { selectedFilter = filter },
                            label = {
                                Text(
                                    text = "${filter.label} ($count)",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = DsaRed,
                                selectedLabelColor = DsaWhite,
                                containerColor = colors.surface,
                                labelColor = colors.onSurface
                            ),
                            modifier = Modifier.testTag("filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }

            if (filteredVoters.isEmpty()) {
                item(key = "empty_state") {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.5.dp, sondazColors.subtleBorder),
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Home,
                                contentDescription = null,
                                tint = DsaRed,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "No matching doors in this view",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onSurface
                            )
                            Text(
                                text = "Clear your filter, pull a voter CSV from GitHub, or tap + to add a walk-up neighbor.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredVoters, key = { it.id }) { voter ->
                    VoterDoorCard(
                        voter = voter,
                        existingResponse = responseByVoterId[voter.id],
                        onKnockPoll = { onOpenPollForVoter(voter) },
                        onMarkNotHome = { onQuickMarkStatus(voter.id, DoorStatus.NOT_HOME) }
                    )
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddDoorDialog = true },
            containerColor = DsaRed,
            contentColor = DsaWhite,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_walkup_door_fab")
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = "Add walk-up neighbor door"
            )
        }
    }

    if (showAddDoorDialog) {
        AddWalkUpDoorDialog(
            precinctNumber = profile.precinctNumber.toInt(),
            onDismiss = { showAddDoorDialog = false },
            onSave = { name, street, unit, zip ->
                onAddWalkUpVoter(name, street, unit, zip)
                showAddDoorDialog = false
            }
        )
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

@Composable
private fun VoterDoorCard(
    voter: VoterRecord,
    existingResponse: PollResponse?,
    onKnockPoll: () -> Unit,
    onMarkNotHome: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val sondazColors = LocalSondazColors.current
    val status = voter.parsedStatus

    val badgeBg = when (status) {
        DoorStatus.POLLED -> DsaRed
        DoorStatus.NOT_HOME -> DsaBlackTint2
        DoorStatus.REFUSED -> DsaBlack
        DoorStatus.INACCESSIBLE -> DsaBlackTint3
        DoorStatus.NOT_VISITED -> sondazColors.accentChipBg
    }
    val badgeFg = when (status) {
        DoorStatus.NOT_VISITED -> sondazColors.accentChipContent
        else -> DsaWhite
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (status == DoorStatus.POLLED) 2.dp else 1.5.dp,
            color = if (status == DoorStatus.POLLED) DsaRed else sondazColors.cardBorder
        ),
        colors = CardDefaults.cardColors(
            containerColor = if (status == DoorStatus.POLLED) sondazColors.polledCardSurface else colors.surface
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onKnockPoll() }
            .testTag("voter_card_${voter.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = voter.fullName,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.LocationOn,
                            contentDescription = null,
                            tint = DsaRed,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = voter.formattedAddress,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    color = badgeBg,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = status.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (existingResponse != null) {
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, DsaRedTint3),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "Q1 Matt Martin: ${existingResponse.q1AldermanSentiment}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.onSurface
                        )
                        Text(
                            text = "Q2 Know CA: ${existingResponse.q2KnowsCivicAssembly}  •  Q3 Good Way: ${existingResponse.q3SupportsCivicAssembly}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onKnockPoll,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (status == DoorStatus.POLLED) sondazColors.secondaryActionBg else DsaRed,
                        contentColor = if (status == DoorStatus.POLLED) sondazColors.secondaryActionContent else DsaWhite
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .testTag("knock_poll_button_${voter.id}")
                ) {
                    Icon(
                        imageVector = if (status == DoorStatus.POLLED) Icons.Filled.EditNote else Icons.Filled.DoorFront,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (status == DoorStatus.POLLED) "Edit 3-Q Poll" else "Knock & Poll",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                if (status != DoorStatus.POLLED) {
                    OutlinedButton(
                        onClick = onMarkNotHome,
                        border = BorderStroke(1.5.dp, sondazColors.cardBorder),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 56.dp)
                            .testTag("not_home_button_${voter.id}")
                    ) {
                        Text(
                            text = "Not Home",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.onSurface
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreeQuestionPollSheet(
    voter: VoterRecord,
    existingResponse: PollResponse?,
    onDismiss: () -> Unit,
    onMarkOutcome: (DoorStatus) -> Unit,
    onSubmitPoll: (q1: String, q2: String, q3: String, note: String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val sondazColors = LocalSondazColors.current
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var q1 by remember(voter.id, existingResponse?.id) {
        mutableStateOf(existingResponse?.q1AldermanSentiment.orEmpty())
    }
    var q2 by remember(voter.id, existingResponse?.id) {
        mutableStateOf(existingResponse?.q2KnowsCivicAssembly.orEmpty())
    }
    var q3 by remember(voter.id, existingResponse?.id) {
        mutableStateOf(existingResponse?.q3SupportsCivicAssembly.orEmpty())
    }
    var doorNote by remember(voter.id, existingResponse?.id) {
        mutableStateOf(existingResponse?.doorNote.orEmpty())
    }

    val answeredCount = listOf(q1, q2, q3).count { it.isNotBlank() }
    val canSubmit = answeredCount == 3

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = DsaRed,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = "3-QUESTION POLL • W${voter.wardNumber} P${voter.precinctNumber}",
                                style = MaterialTheme.typography.labelSmall,
                                color = DsaWhite,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            color = if (canSubmit) DsaRed else sondazColors.accentChipBg,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = "$answeredCount / 3",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (canSubmit) DsaWhite else sondazColors.accentChipContent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = voter.fullName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.onSurface
                    )
                    Text(
                        text = voter.formattedAddress,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close poll sheet",
                        tint = colors.onSurface
                    )
                }
            }

            // Quick No-Answer Outcomes
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(DoorStatus.NOT_HOME, DoorStatus.REFUSED, DoorStatus.INACCESSIBLE).forEach { status ->
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onMarkOutcome(status)
                        },
                        border = BorderStroke(1.dp, colors.outline),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("sheet_outcome_${status.name.lowercase()}")
                    ) {
                        Text(
                            text = status.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurface
                        )
                    }
                }
            }

            HorizontalDivider(color = colors.outlineVariant)

            // QUESTION 1
            QuestionOptionBlock(
                title = PollQuestions.Q1_TITLE,
                prompt = PollQuestions.Q1_PROMPT,
                options = PollQuestions.Q1_OPTIONS,
                selected = q1,
                onSelect = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    q1 = it
                },
                tagPrefix = "q1"
            )

            // QUESTION 2
            QuestionOptionBlock(
                title = PollQuestions.Q2_TITLE,
                prompt = PollQuestions.Q2_PROMPT,
                options = PollQuestions.Q2_OPTIONS,
                selected = q2,
                onSelect = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    q2 = it
                },
                tagPrefix = "q2"
            )

            // QUESTION 3
            QuestionOptionBlock(
                title = PollQuestions.Q3_TITLE,
                prompt = PollQuestions.Q3_PROMPT,
                options = PollQuestions.Q3_OPTIONS,
                selected = q3,
                onSelect = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    q3 = it
                },
                tagPrefix = "q3"
            )

            // Optional Porch Note
            OutlinedTextField(
                value = doorNote,
                onValueChange = { if (it.length <= 500) doorNote = it },
                label = { Text("Optional Door Note") },
                placeholder = { Text("Key concern, yard sign request, follow-up...") },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("poll_door_note_input")
            )

            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSubmitPoll(q1, q2, q3, doorNote)
                },
                enabled = canSubmit,
                colors = ButtonDefaults.buttonColors(
                    containerColor = DsaRed,
                    contentColor = DsaWhite
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .testTag("submit_three_question_poll_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (canSubmit) "Submit 3-Question Poll" else "Answer All 3 Questions ($answeredCount/3)",
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }
}

@Composable
private fun QuestionOptionBlock(
    title: String,
    prompt: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    tagPrefix: String
) {
    val colors = MaterialTheme.colorScheme
    val sondazColors = LocalSondazColors.current

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = DsaRed
        )
        Text(
            text = prompt,
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEachIndexed { index, option ->
                val isSelected = selected == option
                Surface(
                    color = if (isSelected) DsaRed else sondazColors.optionUnselectedSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 1.5.dp,
                        color = if (isSelected) DsaWhite else sondazColors.subtleBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(option) }
                        .testTag("${tagPrefix}_option_$index")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = option,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                            ),
                            color = if (isSelected) DsaWhite else colors.onSurface
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Selected",
                                tint = DsaWhite,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddWalkUpDoorDialog(
    precinctNumber: Int,
    onDismiss: () -> Unit,
    onSave: (fullName: String, street: String, unit: String, zip: String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var fullName by remember { mutableStateOf("") }
    var street by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("") }
    var zip by remember { mutableStateOf("60640") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Text(
                text = "Add Door — Ward 47, P$precinctNumber",
                style = MaterialTheme.typography.titleLarge,
                color = colors.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("Neighbor Full Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("add_voter_name_input")
                )
                OutlinedTextField(
                    value = street,
                    onValueChange = { street = it },
                    label = { Text("Street Address (e.g. 4601 N Paulina St.)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("add_voter_street_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text("Unit / Ste") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = zip,
                        onValueChange = { zip = it },
                        label = { Text("ZIP") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(fullName, street, unit, zip) },
                enabled = fullName.isNotBlank() && street.isNotBlank() && zip.trim().length >= 5,
                colors = ButtonDefaults.buttonColors(containerColor = DsaRed, contentColor = DsaWhite),
                modifier = Modifier.testTag("confirm_add_voter_button")
            ) {
                Text("Add Door")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.onSurface)
            }
        }
    )
}

@Composable
fun PrecinctPickerDialog(
    currentPrecinct: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var precinctText by remember(currentPrecinct) { mutableStateOf(currentPrecinct.toString()) }
    val parsed = precinctText.toIntOrNull()?.takeIf { it in 1..48 }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Text(
                text = "Assign 47th Ward Precinct",
                style = MaterialTheme.typography.titleLarge,
                color = colors.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Each precinct captain is responsible for polling one precinct in Chicago's 47th Ward (Precincts 1–48).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
                OutlinedTextField(
                    value = precinctText,
                    onValueChange = { input -> precinctText = input.filter { it.isDigit() }.take(2) },
                    label = { Text("Precinct Number (1–48)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("precinct_number_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(14, 18, 22, 31).forEach { preset ->
                        FilterChip(
                            selected = parsed == preset,
                            onClick = { precinctText = preset.toString() },
                            label = { Text("P$preset") }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { parsed?.let(onConfirm) },
                enabled = parsed != null,
                colors = ButtonDefaults.buttonColors(containerColor = DsaRed, contentColor = DsaWhite),
                modifier = Modifier.testTag("confirm_precinct_button")
            ) {
                Text("Save Precinct")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.onSurface)
            }
        }
    )
}
