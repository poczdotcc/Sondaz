package com.example.data.repository

import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.example.data.model.CaptainProfile
import com.example.data.model.DoorStatus
import com.example.data.model.PollQuestions
import com.example.data.model.PollResponse
import com.example.data.model.VoterRecord
import com.example.data.model.Ward47SampleData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

private const val GITHUB_TAG = "GitHubSyncRepo"
private const val PLACEHOLDER_GITHUB_TOKEN = "MY_GITHUB_TOKEN"

data class GitHubCommitResult(
    val commitSha: String,
    val htmlUrl: String,
    val committedAtIso: String,
    val path: String
)

class GitHubSyncRepository(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()
) {
    fun hasConfiguredToken(): Boolean {
        val token = BuildConfig.GITHUB_TOKEN.trim()
        return token.isNotBlank() && token != PLACEHOLDER_GITHUB_TOKEN
    }

    private fun authHeaderOrNull(): String? =
        if (hasConfiguredToken()) "Bearer ${BuildConfig.GITHUB_TOKEN.trim()}" else null

    fun buildVoterCsv(voters: List<VoterRecord>): String {
        val sb = StringBuilder()
        sb.appendLine("full_name,street_address,unit,city,state,zip_code,ward,precinct,latitude,longitude,door_status,tag")
        voters.forEach { v ->
            val cols = listOf(
                v.fullName,
                v.streetAddress,
                v.unit,
                v.city,
                v.state,
                v.zipCode,
                v.wardNumber.toString(),
                v.precinctNumber.toString(),
                String.format(Locale.US, "%.5f", v.latitude),
                String.format(Locale.US, "%.5f", v.longitude),
                v.doorStatus,
                v.partyTag
            ).map { escapeCsv(it) }
            sb.appendLine(cols.joinToString(","))
        }
        return sb.toString()
    }

    fun buildPollResultsJson(
        profile: CaptainProfile,
        voters: List<VoterRecord>,
        responses: List<PollResponse>
    ): String {
        val q1Counts = PollQuestions.Q1_OPTIONS.associateWith { opt ->
            responses.count { it.q1AldermanSentiment == opt }
        }
        val q2Counts = PollQuestions.Q2_OPTIONS.associateWith { opt ->
            responses.count { it.q2KnowsCivicAssembly == opt }
        }
        val q3Counts = PollQuestions.Q3_OPTIONS.associateWith { opt ->
            responses.count { it.q3SupportsCivicAssembly == opt }
        }

        val root = JSONObject().apply {
            put("app", "Sondaz")
            put("generatedAt", nowIsoUtc())
            put("ward", profile.wardNumber)
            put("precinct", profile.precinctNumber)
            put("precinctCaptain", JSONObject().apply {
                put("name", profile.displayName)
                put("email", profile.email)
            })
            put("summary", JSONObject().apply {
                put("totalDoors", voters.size)
                put("polledCount", responses.size)
                put("notHomeCount", voters.count { it.parsedStatus == DoorStatus.NOT_HOME })
                put("refusedCount", voters.count { it.parsedStatus == DoorStatus.REFUSED })
                put("remainingCount", voters.count { it.parsedStatus == DoorStatus.NOT_VISITED })
            })
            put("tallies", JSONObject().apply {
                put("q1_alderman_matt_martin", JSONObject(q1Counts))
                put("q2_knows_civic_assembly", JSONObject(q2Counts))
                put("q3_supports_civic_assembly", JSONObject(q3Counts))
            })
            put("responses", JSONArray().apply {
                responses.forEach { r ->
                    put(JSONObject().apply {
                        put("voterId", r.voterId)
                        put("voterName", r.voterName)
                        put("voterAddress", r.voterAddress)
                        put("ward", r.wardNumber)
                        put("precinct", r.precinctNumber)
                        put("q1AldermanSentiment", r.q1AldermanSentiment)
                        put("q2KnowsCivicAssembly", r.q2KnowsCivicAssembly)
                        put("q3SupportsCivicAssembly", r.q3SupportsCivicAssembly)
                        put("doorNote", r.doorNote)
                        put("recordedBy", r.captainEmail)
                        put("recordedAtEpochSec", r.updatedAt?.seconds ?: r.createdAt?.seconds ?: 0L)
                    })
                }
            })
        }
        return root.toString(2)
    }

    suspend fun pullVotersFromGitHub(
        owner: String,
        repo: String,
        branch: String,
        filePath: String,
        defaultPrecinct: Int
    ): Result<List<VoterRecord>> = withContext(Dispatchers.IO) {
        try {
            val cleanOwner = owner.trim()
            val cleanRepo = repo.trim()
            val cleanPath = filePath.trim().trimStart('/')
            val cleanBranch = branch.trim().ifBlank { "main" }
            require(cleanOwner.isNotBlank() && cleanRepo.isNotBlank() && cleanPath.isNotBlank()) {
                "Configure GitHub owner, repository name, and voter file path first."
            }

            val url = "https://api.github.com/repos/$cleanOwner/$cleanRepo/contents/$cleanPath?ref=$cleanBranch"
            val reqBuilder = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "Sondaz-Ward47-Android")
            authHeaderOrNull()?.let { reqBuilder.header("Authorization", it) }

            httpClient.newCall(reqBuilder.build()).execute().use { response ->
                val bodyString = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val msg = parseGitHubErrorMessage(bodyString, response.code)
                    return@withContext Result.failure(
                        IllegalStateException("GitHub fetch failed (${response.code}): $msg")
                    )
                }
                val json = JSONObject(bodyString)
                val base64Content = json.optString("content", "").replace("\n", "")
                val decodedBytes = Base64.decode(base64Content, Base64.DEFAULT)
                val rawText = String(decodedBytes, Charsets.UTF_8)
                val voters = parseVoterFileContent(rawText, defaultPrecinct)
                if (voters.isEmpty()) {
                    Result.failure(IllegalStateException("Voter file was fetched from GitHub, but no valid voter rows were parsed."))
                } else {
                    Result.success(voters)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(GITHUB_TAG, "Failed to pull voters from GitHub", e)
            Result.failure(e)
        }
    }

    suspend fun pushFileToGitHub(
        owner: String,
        repo: String,
        branch: String,
        filePath: String,
        contentText: String,
        commitMessage: String
    ): Result<GitHubCommitResult> = withContext(Dispatchers.IO) {
        try {
            val authHeader = authHeaderOrNull()
                ?: return@withContext Result.failure(
                    IllegalStateException(
                        "GITHUB_TOKEN is not configured yet. Add your GitHub Personal Access Token (contents:write) as GITHUB_TOKEN in the AI Studio Secrets panel, or use Share / Export JSON."
                    )
                )

            val cleanOwner = owner.trim()
            val cleanRepo = repo.trim()
            val cleanPath = filePath.trim().trimStart('/')
            val cleanBranch = branch.trim().ifBlank { "main" }
            require(cleanOwner.isNotBlank() && cleanRepo.isNotBlank() && cleanPath.isNotBlank()) {
                "Configure GitHub owner, repository name, and file path first."
            }

            // 1. Check if file already exists to obtain its current blob SHA
            val getUrl = "https://api.github.com/repos/$cleanOwner/$cleanRepo/contents/$cleanPath?ref=$cleanBranch"
            val getReq = Request.Builder()
                .url(getUrl)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "Sondaz-Ward47-Android")
                .header("Authorization", authHeader)
                .build()

            val existingSha: String? = httpClient.newCall(getReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    JSONObject(resp.body?.string().orEmpty()).optString("sha").ifBlank { null }
                } else {
                    null
                }
            }

            // 2. PUT encoded file content to GitHub Contents API
            val encodedContent = Base64.encodeToString(
                contentText.toByteArray(Charsets.UTF_8),
                Base64.NO_WRAP
            )
            val payload = JSONObject().apply {
                put("message", commitMessage)
                put("content", encodedContent)
                put("branch", cleanBranch)
                if (existingSha != null) {
                    put("sha", existingSha)
                }
            }

            val putUrl = "https://api.github.com/repos/$cleanOwner/$cleanRepo/contents/$cleanPath"
            val putReq = Request.Builder()
                .url(putUrl)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "Sondaz-Ward47-Android")
                .header("Authorization", authHeader)
                .put(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            httpClient.newCall(putReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val msg = parseGitHubErrorMessage(body, resp.code)
                    return@withContext Result.failure(
                        IllegalStateException("GitHub commit failed (${resp.code}): $msg")
                    )
                }
                val json = JSONObject(body)
                val commitObj = json.optJSONObject("commit")
                val contentObj = json.optJSONObject("content")
                Result.success(
                    GitHubCommitResult(
                        commitSha = commitObj?.optString("sha")?.take(12).orEmpty(),
                        htmlUrl = contentObj?.optString("html_url").orEmpty(),
                        committedAtIso = nowIsoUtc(),
                        path = cleanPath
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(GITHUB_TAG, "Failed to commit file to GitHub", e)
            Result.failure(e)
        }
    }

    fun parseVoterFileContent(rawText: String, defaultPrecinct: Int): List<VoterRecord> {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return emptyList()
        return if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
            parseVotersJson(trimmed, defaultPrecinct)
        } else {
            parseVotersCsv(trimmed, defaultPrecinct)
        }
    }

    private fun parseVotersJson(rawJson: String, defaultPrecinct: Int): List<VoterRecord> {
        val array = if (rawJson.startsWith("[")) {
            JSONArray(rawJson)
        } else {
            val obj = JSONObject(rawJson)
            obj.optJSONArray("voters") ?: obj.optJSONArray("records") ?: JSONArray()
        }
        val list = mutableListOf<VoterRecord>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val name = item.optString("fullName")
                .ifBlank { item.optString("full_name") }
                .ifBlank { item.optString("name") }
                .trim()
            val street = item.optString("streetAddress")
                .ifBlank { item.optString("street_address") }
                .ifBlank { item.optString("address") }
                .trim()
            if (name.isBlank() || street.isBlank()) continue
            list.add(
                VoterRecord(
                    wardNumber = item.optLong("ward", Ward47SampleData.WARD_NUMBER.toLong()),
                    precinctNumber = item.optLong("precinct", defaultPrecinct.toLong()),
                    fullName = name,
                    streetAddress = street,
                    unit = item.optString("unit").ifBlank { item.optString("apt") }.trim(),
                    city = item.optString("city").ifBlank { "Chicago" }.trim(),
                    state = item.optString("state").ifBlank { "IL" }.trim(),
                    zipCode = item.optString("zipCode").ifBlank { item.optString("zip_code") }.ifBlank { "60640" }.trim(),
                    latitude = item.optDouble("latitude", Ward47SampleData.CENTER_LAT + (i * 0.00025)),
                    longitude = item.optDouble("longitude", Ward47SampleData.CENTER_LNG - (i * 0.0002)),
                    doorStatus = DoorStatus.fromRaw(item.optString("doorStatus").ifBlank { item.optString("door_status") }).name,
                    partyTag = item.optString("tag").ifBlank { "Registered Voter" }.trim()
                )
            )
        }
        return list
    }

    private fun parseVotersCsv(rawCsv: String, defaultPrecinct: Int): List<VoterRecord> {
        val lines = rawCsv.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()

        val firstCols = splitCsvLine(lines.first()).map { it.lowercase().trim() }
        val hasHeader = firstCols.any { it.contains("name") || it.contains("address") }
        val dataLines = if (hasHeader) lines.drop(1) else lines

        fun colIndex(vararg names: String, fallback: Int): Int {
            if (!hasHeader) return fallback
            return firstCols.indexOfFirst { header -> names.any { header == it || header.contains(it) } }
                .takeIf { it >= 0 } ?: fallback
        }

        val nameIdx = colIndex("full_name", "fullname", "name", fallback = 0)
        val streetIdx = colIndex("street_address", "street", "address", fallback = 1)
        val unitIdx = colIndex("unit", "apt", "ste", "suite", fallback = 2)
        val cityIdx = colIndex("city", fallback = 3)
        val stateIdx = colIndex("state", fallback = 4)
        val zipIdx = colIndex("zip_code", "zip", fallback = 5)
        val wardIdx = colIndex("ward", fallback = 6)
        val precinctIdx = colIndex("precinct", fallback = 7)
        val latIdx = colIndex("latitude", "lat", fallback = 8)
        val lngIdx = colIndex("longitude", "lng", "lon", fallback = 9)
        val statusIdx = colIndex("door_status", "status", fallback = 10)
        val tagIdx = colIndex("tag", "party", fallback = 11)

        return dataLines.mapIndexedNotNull { idx, line ->
            val cols = splitCsvLine(line)
            val name = cols.getOrNull(nameIdx)?.trim().orEmpty()
            val street = cols.getOrNull(streetIdx)?.trim().orEmpty()
            if (name.isBlank() || street.isBlank()) return@mapIndexedNotNull null

            val lat = cols.getOrNull(latIdx)?.toDoubleOrNull()
                ?: (Ward47SampleData.CENTER_LAT + ((idx % 6) - 2) * 0.00035)
            val lng = cols.getOrNull(lngIdx)?.toDoubleOrNull()
                ?: (Ward47SampleData.CENTER_LNG + ((idx / 6) - 1) * 0.00045)

            VoterRecord(
                wardNumber = cols.getOrNull(wardIdx)?.toLongOrNull() ?: Ward47SampleData.WARD_NUMBER.toLong(),
                precinctNumber = cols.getOrNull(precinctIdx)?.toLongOrNull() ?: defaultPrecinct.toLong(),
                fullName = name,
                streetAddress = street,
                unit = cols.getOrNull(unitIdx)?.trim().orEmpty(),
                city = cols.getOrNull(cityIdx)?.trim().orEmpty().ifBlank { "Chicago" },
                state = cols.getOrNull(stateIdx)?.trim().orEmpty().ifBlank { "IL" },
                zipCode = cols.getOrNull(zipIdx)?.trim().orEmpty().ifBlank { "60640" },
                latitude = lat,
                longitude = lng,
                doorStatus = DoorStatus.fromRaw(cols.getOrNull(statusIdx)?.trim()).name,
                partyTag = cols.getOrNull(tagIdx)?.trim().orEmpty().ifBlank { "Registered Voter" }
            )
        }
    }

    private fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == ',' && !inQuotes -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(c)
            }
            i++
        }
        result.add(current.toString())
        return result
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n')
        return if (needsQuotes) "\"${value.replace("\"", "\"\"")}\"" else value
    }

    private fun parseGitHubErrorMessage(body: String, statusCode: Int): String {
        return try {
            val msg = JSONObject(body).optString("message")
            if (msg.isNotBlank()) msg else "HTTP $statusCode"
        } catch (_: Exception) {
            "HTTP $statusCode"
        }
    }

    private fun nowIsoUtc(): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        formatter.timeZone = TimeZone.getTimeZone("UTC")
        return formatter.format(Date())
    }
}
