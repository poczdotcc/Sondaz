package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class DoorStatus(val label: String) {
    NOT_VISITED("To Knock"),
    POLLED("Polled"),
    NOT_HOME("Not Home"),
    REFUSED("Refused"),
    INACCESSIBLE("Inaccessible");

    companion object {
        fun fromRaw(raw: String?): DoorStatus =
            entries.firstOrNull { it.name == raw } ?: NOT_VISITED
    }
}

object PollQuestions {
    const val Q1_TITLE = "1. Alderman Matt Martin"
    const val Q1_PROMPT = "How do you feel about Matt Martin, your current alderman — positive or negative?"
    val Q1_OPTIONS = listOf(
        "Positive",
        "Negative",
        "Neutral / Unsure"
    )

    const val Q2_TITLE = "2. Civic Assembly Awareness"
    const val Q2_PROMPT = "Do you know what a Civic Assembly is?"
    val Q2_OPTIONS = listOf(
        "Yes",
        "Somewhat",
        "No"
    )

    const val Q3_TITLE = "3. Civic Assembly Governance"
    const val Q3_PROMPT = "Do you think a Civic Assembly is a good way to govern?"
    val Q3_OPTIONS = listOf(
        "Yes",
        "Unsure",
        "No"
    )
}

@Keep
@IgnoreExtraProperties
data class CaptainProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val wardNumber: Long = 47L,
    val precinctNumber: Long = 14L,
    val githubOwner: String = Ward47SampleData.DEFAULT_GITHUB_OWNER,
    val githubRepo: String = Ward47SampleData.DEFAULT_GITHUB_REPO,
    val githubBranch: String = Ward47SampleData.DEFAULT_GITHUB_BRANCH,
    val voterFilePath: String = Ward47SampleData.defaultVoterFilePath(14),
    val resultsFilePath: String = Ward47SampleData.defaultResultsFilePath(14),
    val lastGithubSyncAt: String? = null,
    val lastCommitSha: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VoterRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val wardNumber: Long = 47L,
    val precinctNumber: Long = 14L,
    val fullName: String = "",
    val streetAddress: String = "",
    val unit: String = "",
    val city: String = "Chicago",
    val state: String = "IL",
    val zipCode: String = "60640",
    val latitude: Double = 41.9655,
    val longitude: Double = -87.6716,
    val doorStatus: String = DoorStatus.NOT_VISITED.name,
    val partyTag: String = "Registered Voter",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: DoorStatus
        get() = DoorStatus.fromRaw(doorStatus)

    val formattedAddress: String
        get() = buildString {
            append(streetAddress.trim())
            if (unit.isNotBlank()) {
                append(" ")
                append(unit.trim())
            }
            append(", ")
            append(city.trim())
            append(", ")
            append(state.trim())
            append(" ")
            append(zipCode.trim())
        }
}

@Keep
@IgnoreExtraProperties
data class PollResponse(
    @DocumentId val id: String = "",
    val userId: String = "",
    val voterId: String = "",
    val voterName: String = "",
    val voterAddress: String = "",
    val wardNumber: Long = 47L,
    val precinctNumber: Long = 14L,
    val captainEmail: String = "",
    val q1AldermanSentiment: String = "",
    val q2KnowsCivicAssembly: String = "",
    val q3SupportsCivicAssembly: String = "",
    val doorNote: String = "",
    val syncedToGithub: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class SampleVoterSeed(
    val docId: String,
    val fullName: String,
    val streetAddress: String,
    val unit: String,
    val city: String,
    val state: String,
    val zipCode: String,
    val latitude: Double,
    val longitude: Double,
    val partyTag: String
)

object Ward47SampleData {
    const val WARD_NUMBER = 47
    const val DEFAULT_PRECINCT = 14
    const val DEFAULT_GITHUB_OWNER = "sondaz-ward47"
    const val DEFAULT_GITHUB_REPO = "ward47-precinct-polls"
    const val DEFAULT_GITHUB_BRANCH = "main"

    // Center of 47th Ward Precinct 14 (4601 N Paulina St, Chicago, IL 60640)
    const val CENTER_LAT = 41.9655
    const val CENTER_LNG = -87.6716

    fun defaultVoterFilePath(precinct: Int): String =
        "voters/ward47_precinct${precinct}_voters.csv"

    fun defaultResultsFilePath(precinct: Int): String =
        "results/ward47_precinct${precinct}_results.json"

    val samplePrecinct14Voters: List<SampleVoterSeed> = listOf(
        SampleVoterSeed(
            docId = "w47_p14_paulina_4601_402",
            fullName = "Adam Edward Cornelius",
            streetAddress = "4601 N Paulina St.",
            unit = "Ste 402",
            city = "Chicago",
            state = "IL",
            zipCode = "60640",
            latitude = 41.9655,
            longitude = -87.6716,
            partyTag = "Sample Repo Anchor"
        ),
        SampleVoterSeed(
            docId = "w47_p14_paulina_4601_201",
            fullName = "Elena Kowalski",
            streetAddress = "4601 N Paulina St.",
            unit = "Apt 201",
            city = "Chicago",
            state = "IL",
            zipCode = "60640",
            latitude = 41.9656,
            longitude = -87.6715,
            partyTag = "Registered Voter"
        ),
        SampleVoterSeed(
            docId = "w47_p14_paulina_4615_1n",
            fullName = "Marcus Delgado",
            streetAddress = "4615 N Paulina St.",
            unit = "Unit 1N",
            city = "Chicago",
            state = "IL",
            zipCode = "60640",
            latitude = 41.9660,
            longitude = -87.6716,
            partyTag = "Registered Voter"
        ),
        SampleVoterSeed(
            docId = "w47_p14_paulina_4628_2",
            fullName = "Priya Subramanian",
            streetAddress = "4628 N Paulina St.",
            unit = "Floor 2",
            city = "Chicago",
            state = "IL",
            zipCode = "60640",
            latitude = 41.9664,
            longitude = -87.6719,
            partyTag = "Registered Voter"
        ),
        SampleVoterSeed(
            docId = "w47_p14_wilson_1712_3w",
            fullName = "David Lindholm",
            streetAddress = "1712 W Wilson Ave.",
            unit = "Apt 3W",
            city = "Chicago",
            state = "IL",
            zipCode = "60640",
            latitude = 41.9652,
            longitude = -87.6725,
            partyTag = "Registered Voter"
        ),
        SampleVoterSeed(
            docId = "w47_p14_leland_1724_1",
            fullName = "Rosa Castellanos",
            streetAddress = "1724 W Leland Ave.",
            unit = "Unit 1",
            city = "Chicago",
            state = "IL",
            zipCode = "60640",
            latitude = 41.9670,
            longitude = -87.6728,
            partyTag = "Registered Voter"
        ),
        SampleVoterSeed(
            docId = "w47_p14_ravenswood_4634_2b",
            fullName = "Jordan Okafor",
            streetAddress = "4634 N Ravenswood Ave.",
            unit = "Apt 2B",
            city = "Chicago",
            state = "IL",
            zipCode = "60640",
            latitude = 41.9666,
            longitude = -87.6740,
            partyTag = "Registered Voter"
        ),
        SampleVoterSeed(
            docId = "w47_p14_ashland_4610_304",
            fullName = "Hannah Weissman",
            streetAddress = "4610 N Ashland Ave.",
            unit = "Ste 304",
            city = "Chicago",
            state = "IL",
            zipCode = "60640",
            latitude = 41.9658,
            longitude = -87.6694,
            partyTag = "Registered Voter"
        )
    )
}
