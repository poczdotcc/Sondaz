package com.example.data.repository

import android.util.Log
import com.example.data.model.CaptainProfile
import com.example.data.model.DoorStatus
import com.example.data.model.PollQuestions
import com.example.data.model.PollResponse
import com.example.data.model.VoterRecord
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val AI_TAG = "PrecinctStrategyAi"
private const val AI_MODEL_NAME = "gemini-4-carbon"

sealed interface StrategyAiState {
    data object Idle : StrategyAiState
    data object Loading : StrategyAiState
    data class Streaming(val text: String) : StrategyAiState
    data class Success(val text: String) : StrategyAiState
    data class Error(val message: String) : StrategyAiState
}

class PrecinctStrategyAiRepository {

    // Lazy initialization per Firebase AI Logic contract; gemini-4-carbon with ThinkingLevel.HIGH and no maxOutputTokens
    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = AI_MODEL_NAME,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.HIGH
                }
            },
            systemInstruction = content {
                text(
                    "You are an experienced grassroots community organizing strategist assisting a " +
                        "Precinct Captain running Sondaz door-to-door issue polls in Chicago's 47th Ward. " +
                        "Provide crisp, grounded, actionable analysis based strictly on the precinct's " +
                        "actual 3-question survey data, door outcomes, and neighbor notes. Keep formatting clean " +
                        "with short headers and bullet points suited for mobile reading."
                )
            }
        )
    }

    fun streamPrecinctAnalysis(
        profile: CaptainProfile,
        voters: List<VoterRecord>,
        responses: List<PollResponse>,
        captainQuestion: String
    ): Flow<StrategyAiState> = flow {
        emit(StrategyAiState.Loading)
        val prompt = buildPrecinctPrompt(profile, voters, responses, captainQuestion)
        val accumulated = StringBuilder()
        try {
            withTimeout(60_000L) {
                model.generateContentStream(prompt).collect { chunk ->
                    val chunkText = chunk.text.orEmpty()
                    if (chunkText.isNotEmpty()) {
                        accumulated.append(chunkText)
                        emit(StrategyAiState.Streaming(accumulated.toString()))
                    }
                }
            }
            if (accumulated.isNotBlank()) {
                emit(StrategyAiState.Success(accumulated.toString()))
            } else {
                emit(StrategyAiState.Error("The model returned an empty strategy brief. Please try again."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(AI_TAG, "Precinct analysis timed out", e)
            emit(StrategyAiState.Error("Deep thinking analysis timed out after 60 seconds. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AI_TAG, "Precinct AI analysis failed", e)
            emit(StrategyAiState.Error(e.localizedMessage ?: "Failed to generate precinct strategy brief."))
        }
    }

    private fun buildPrecinctPrompt(
        profile: CaptainProfile,
        voters: List<VoterRecord>,
        responses: List<PollResponse>,
        captainQuestion: String
    ): String {
        val q1Summary = PollQuestions.Q1_OPTIONS.joinToString("\n") { opt ->
            "- $opt: ${responses.count { it.q1AldermanSentiment == opt }}"
        }
        val q2Summary = PollQuestions.Q2_OPTIONS.joinToString("\n") { opt ->
            "- $opt: ${responses.count { it.q2KnowsCivicAssembly == opt }}"
        }
        val q3Summary = PollQuestions.Q3_OPTIONS.joinToString("\n") { opt ->
            "- $opt: ${responses.count { it.q3SupportsCivicAssembly == opt }}"
        }
        val notes = responses.mapNotNull { r ->
            r.doorNote.trim().takeIf { it.isNotBlank() }?.let { "- ${r.voterAddress}: $it" }
        }.take(20).joinToString("\n").ifBlank { "- No written porch notes recorded yet." }

        val questionBlock = captainQuestion.trim().ifBlank {
            "Synthesize our current 3-question polling data for Ward ${profile.wardNumber} Precinct ${profile.precinctNumber}: " +
                "highlight emerging neighborhood consensus, recommend concrete doorstep talking points for undecided residents, " +
                "and suggest a follow-up plan for Not Home doors and volunteers."
        }

        return """
            Chicago Ward ${profile.wardNumber}, Precinct ${profile.precinctNumber} — Live Sondaz Field Data:
            - Total Doors in Turf: ${voters.size}
            - Doors Polled: ${responses.size}
            - Not Home (re-knock candidates): ${voters.count { it.parsedStatus == DoorStatus.NOT_HOME }}
            - Refused: ${voters.count { it.parsedStatus == DoorStatus.REFUSED }}
            - Remaining To Knock: ${voters.count { it.parsedStatus == DoorStatus.NOT_VISITED }}

            Question 1 (${PollQuestions.Q1_PROMPT}):
            $q1Summary

            Question 2 (${PollQuestions.Q2_PROMPT}):
            $q2Summary

            Question 3 (${PollQuestions.Q3_PROMPT}):
            $q3Summary

            Doorstep Notes:
            $notes

            Captain's Strategic Question:
            $questionBlock
        """.trimIndent()
    }
}
