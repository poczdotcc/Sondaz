package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Psychology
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CaptainProfile
import com.example.data.model.PollQuestions
import com.example.data.model.PollResponse
import com.example.data.model.VoterRecord
import com.example.data.repository.StrategyAiState
import com.example.ui.theme.DsaBlack
import com.example.ui.theme.DsaBlackTint1
import com.example.ui.theme.DsaBlackTint2
import com.example.ui.theme.DsaBlackTint4
import com.example.ui.theme.DsaRed
import com.example.ui.theme.DsaRedTint3
import com.example.ui.theme.DsaRedTint4
import com.example.ui.theme.DsaWhite
import com.example.ui.theme.LocalSondazColors

@Composable
fun ResultsAndStrategyScreen(
    profile: CaptainProfile,
    voters: List<VoterRecord>,
    responses: List<PollResponse>,
    aiState: StrategyAiState,
    onRunDeepAnalysis: (question: String) -> Unit,
    onEditVoterPoll: (VoterRecord) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val sondazColors = LocalSondazColors.current

    var customQuestion by remember { mutableStateOf("") }
    val voterById = remember(voters) { voters.associateBy { it.id } }

    val mattPositiveCount = responses.count { it.q1AldermanSentiment == "Positive" }
    val mattPositivePct = if (responses.isEmpty()) 0 else (mattPositiveCount * 100) / responses.size
    val knowsCivicAssemblyCount = responses.count { it.q2KnowsCivicAssembly == "Yes" }
    val knowsCaPct = if (responses.isEmpty()) 0 else (knowsCivicAssemblyCount * 100) / responses.size
    val supportsCivicAssemblyCount = responses.count { it.q3SupportsCivicAssembly == "Yes" }
    val supportsCaPct = if (responses.isEmpty()) 0 else (supportsCivicAssemblyCount * 100) / responses.size

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // KPI Strip
        item(key = "kpi_row") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatTile(
                    value = "${responses.size}",
                    label = "POLLED",
                    highlight = true,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    value = "$mattPositivePct%",
                    label = "MATT +",
                    highlight = false,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    value = "$knowsCaPct%",
                    label = "KNOW CA",
                    highlight = false,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    value = "$supportsCaPct%",
                    label = "PRO CA",
                    highlight = false,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 3-Question Live Tally Cards
        item(key = "q1_tally") {
            QuestionTallyCard(
                questionTitle = PollQuestions.Q1_TITLE,
                questionPrompt = PollQuestions.Q1_PROMPT,
                options = PollQuestions.Q1_OPTIONS,
                counts = PollQuestions.Q1_OPTIONS.associateWith { opt ->
                    responses.count { it.q1AldermanSentiment == opt }
                },
                totalResponses = responses.size
            )
        }

        item(key = "q2_tally") {
            QuestionTallyCard(
                questionTitle = PollQuestions.Q2_TITLE,
                questionPrompt = PollQuestions.Q2_PROMPT,
                options = PollQuestions.Q2_OPTIONS,
                counts = PollQuestions.Q2_OPTIONS.associateWith { opt ->
                    responses.count { it.q2KnowsCivicAssembly == opt }
                },
                totalResponses = responses.size
            )
        }

        item(key = "q3_tally") {
            QuestionTallyCard(
                questionTitle = PollQuestions.Q3_TITLE,
                questionPrompt = PollQuestions.Q3_PROMPT,
                options = PollQuestions.Q3_OPTIONS,
                counts = PollQuestions.Q3_OPTIONS.associateWith { opt ->
                    responses.count { it.q3SupportsCivicAssembly == opt }
                },
                totalResponses = responses.size
            )
        }

        // Gemini High Thinking Precinct Strategy Brief
        item(key = "deep_thinking_card") {
            Card(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(2.dp, sondazColors.cardBorder),
                colors = CardDefaults.cardColors(containerColor = DsaBlack),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("precinct_strategy_ai_card")
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Psychology,
                                contentDescription = null,
                                tint = DsaRed,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "PRECINCT STRATEGY BRIEF",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = DsaWhite
                                )
                                Text(
                                    text = "Deep Thinking Mode • Ward ${profile.wardNumber} P${profile.precinctNumber}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DsaRedTint3
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "Explain Civic Assemblies simply on the doorstep",
                            "Trends in Matt Martin sentiment across blocks",
                            "Best follow-up plan for Not Home doors"
                        ).forEachIndexed { idx, preset ->
                            FilterChip(
                                selected = customQuestion == preset,
                                onClick = { customQuestion = preset },
                                label = {
                                    Text(
                                        text = preset,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = DsaRed,
                                    selectedLabelColor = DsaWhite,
                                    containerColor = DsaBlackTint1,
                                    labelColor = DsaWhite
                                ),
                                modifier = Modifier.testTag("ai_preset_chip_$idx")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = customQuestion,
                        onValueChange = { customQuestion = it },
                        placeholder = {
                            Text(
                                text = "Ask a complex organizing question about your precinct poll data...",
                                color = DsaBlackTint4
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = DsaWhite,
                            unfocusedTextColor = DsaWhite,
                            cursorColor = DsaRed,
                            focusedBorderColor = DsaRed,
                            unfocusedBorderColor = DsaBlackTint2,
                            focusedContainerColor = DsaBlackTint1,
                            unfocusedContainerColor = DsaBlackTint1
                        ),
                        minLines = 2,
                        maxLines = 3,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_strategy_question_input")
                    )

                    Button(
                        onClick = { onRunDeepAnalysis(customQuestion) },
                        enabled = aiState !is StrategyAiState.Loading && aiState !is StrategyAiState.Streaming,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DsaRed,
                            contentColor = DsaWhite
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 58.dp)
                            .testTag("run_deep_thinking_button")
                    ) {
                        if (aiState is StrategyAiState.Loading || aiState is StrategyAiState.Streaming) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = DsaWhite,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Thinking deeply on precinct data...",
                                style = MaterialTheme.typography.labelLarge
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Analyze Precinct with Deep Thinking",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    when (aiState) {
                        StrategyAiState.Idle -> {
                            Text(
                                text = "Uses high-reasoning AI over your live 3-question survey tallies and porch notes to craft neighborhood organizing strategy.",
                                style = MaterialTheme.typography.bodySmall,
                                color = DsaBlackTint4
                            )
                        }
                        StrategyAiState.Loading -> {
                            Text(
                                text = "Evaluating Ward ${profile.wardNumber} Precinct ${profile.precinctNumber} responses...",
                                style = MaterialTheme.typography.bodySmall,
                                color = DsaRedTint4
                            )
                        }
                        is StrategyAiState.Streaming -> {
                            Surface(
                                color = colors.surface,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = aiState.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurface,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                        is StrategyAiState.Success -> {
                            Surface(
                                color = colors.surface,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = aiState.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurface,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                        is StrategyAiState.Error -> {
                            Surface(
                                color = colors.errorContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = aiState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onErrorContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recent Door Responses Header
        item(key = "recent_header") {
            Text(
                text = "RECORDED RESPONSES (${responses.size})",
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant
            )
        }

        if (responses.isEmpty()) {
            item(key = "empty_responses") {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, sondazColors.subtleBorder),
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No door polls submitted yet. Head to the Canvass tab and tap Knock & Poll on any 47th Ward door to start gathering live answers.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(responses, key = { it.id }) { response ->
                val linkedVoter = voterById[response.voterId]
                Card(
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.5.dp, sondazColors.cardBorder),
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = linkedVoter != null) {
                            linkedVoter?.let(onEditVoterPoll)
                        }
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = response.voterName,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onSurface
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (response.syncedToGithub) Icons.Filled.CloudDone else Icons.Filled.CloudQueue,
                                    contentDescription = if (response.syncedToGithub) "Synced to GitHub" else "Pending GitHub push",
                                    tint = if (response.syncedToGithub) DsaRed else colors.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (response.syncedToGithub) "IN GITHUB" else "PENDING",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (response.syncedToGithub) DsaRed else colors.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = response.voterAddress,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                        HorizontalDivider(color = colors.outlineVariant)
                        Text(
                            text = "1. Matt Martin: ${response.q1AldermanSentiment}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.onSurface
                        )
                        Text(
                            text = "2. Know Civic Assembly: ${response.q2KnowsCivicAssembly}   •   3. Good Way to Govern: ${response.q3SupportsCivicAssembly}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                        if (response.doorNote.isNotBlank()) {
                            Surface(
                                color = sondazColors.polledCardSurface,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "\"${response.doorNote}\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurface,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    value: String,
    label: String,
    highlight: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val sondazColors = LocalSondazColors.current
    Card(
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.5.dp, sondazColors.cardBorder),
        colors = CardDefaults.cardColors(containerColor = if (highlight) DsaRed else colors.surface),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = if (highlight) DsaWhite else colors.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlight) DsaRedTint4 else colors.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun QuestionTallyCard(
    questionTitle: String,
    questionPrompt: String,
    options: List<String>,
    counts: Map<String, Int>,
    totalResponses: Int
) {
    val colors = MaterialTheme.colorScheme
    val sondazColors = LocalSondazColors.current
    Card(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.5.dp, sondazColors.cardBorder),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = questionTitle.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = DsaRed
            )
            Text(
                text = questionPrompt,
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface
            )
            options.forEach { option ->
                val count = counts[option] ?: 0
                val ratio = if (totalResponses == 0) 0f else count.toFloat() / totalResponses.toFloat()
                val pct = (ratio * 100).toInt()
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = option,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurface
                        )
                        Text(
                            text = "$count ($pct%)",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(colors.surfaceVariant)
                    ) {
                        if (ratio > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(ratio.coerceAtLeast(0.04f))
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(DsaRed)
                            )
                        }
                    }
                }
            }
        }
    }
}
