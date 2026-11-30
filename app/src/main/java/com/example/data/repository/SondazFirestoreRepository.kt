package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.CaptainProfile
import com.example.data.model.DoorStatus
import com.example.data.model.PollResponse
import com.example.data.model.VoterRecord
import com.example.data.model.Ward47SampleData
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class SondazFirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Sondaz data.")

    fun observeCaptainProfile(userId: String): Flow<CaptainProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            CaptainProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeVoters(userId: String): Flow<List<VoterRecord>> = flow {
        val path = "users/$userId/voters"
        emitAll(
            db.collection("users").document(userId).collection("voters")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        VoterRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareBy({ it.streetAddress }, { it.unit }, { it.fullName }))
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observePollResponses(userId: String): Flow<List<PollResponse>> = flow {
        val path = "users/$userId/poll_responses"
        emitAll(
            db.collection("users").document(userId).collection("poll_responses")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PollResponse::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureCaptainInitialized(
        displayName: String,
        email: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val profileRef = db.collection("users").document(uid)
            docPath = profileRef.path
            val existingProfile = profileRef.get().await()

            val safeName = displayName.trim().ifBlank { "Ward 47 Captain" }.take(80)
            val safeEmail = email.trim().ifBlank { "captain@gmail.com" }.take(120)

            if (!existingProfile.exists()) {
                val profilePayload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "wardNumber" to Ward47SampleData.WARD_NUMBER,
                    "precinctNumber" to Ward47SampleData.DEFAULT_PRECINCT,
                    "githubOwner" to Ward47SampleData.DEFAULT_GITHUB_OWNER,
                    "githubRepo" to Ward47SampleData.DEFAULT_GITHUB_REPO,
                    "githubBranch" to Ward47SampleData.DEFAULT_GITHUB_BRANCH,
                    "voterFilePath" to Ward47SampleData.defaultVoterFilePath(Ward47SampleData.DEFAULT_PRECINCT),
                    "resultsFilePath" to Ward47SampleData.defaultResultsFilePath(Ward47SampleData.DEFAULT_PRECINCT),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                profileRef.set(profilePayload).await()
            }

            // Seed default 47th Ward Precinct 14 sample roster (anchored at 4601 N Paulina St. Ste 402)
            // only if the captain has zero voters loaded yet
            val votersCol = profileRef.collection("voters")
            docPath = votersCol.path
            val existingVoters = votersCol.limit(1).get().await()
            if (existingVoters.isEmpty) {
                seedSampleWard47Voters(Ward47SampleData.DEFAULT_PRECINCT).getOrThrow()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun seedSampleWard47Voters(precinctNumber: Int): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/voters"
        return try {
            val uid = requireUserId()
            val boundedPrecinct = precinctNumber.coerceIn(1, 99)
            val votersCol = db.collection("users").document(uid).collection("voters")
            docPath = votersCol.path
            val batch = db.batch()
            Ward47SampleData.samplePrecinct14Voters.forEach { seed ->
                val docRef = votersCol.document(seed.docId)
                val payload = mapOf(
                    "userId" to uid,
                    "wardNumber" to Ward47SampleData.WARD_NUMBER,
                    "precinctNumber" to boundedPrecinct,
                    "fullName" to seed.fullName.take(120),
                    "streetAddress" to seed.streetAddress.take(160),
                    "unit" to seed.unit.take(40),
                    "city" to seed.city.take(60),
                    "state" to seed.state.take(20),
                    "zipCode" to seed.zipCode.take(15),
                    "latitude" to seed.latitude,
                    "longitude" to seed.longitude,
                    "doorStatus" to DoorStatus.NOT_VISITED.name,
                    "partyTag" to seed.partyTag.take(40),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(docRef, payload)
            }
            batch.commit().await()
            Result.success(Ward47SampleData.samplePrecinct14Voters.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePrecinctAssignment(precinctNumber: Int): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val boundedPrecinct = precinctNumber.coerceIn(1, 99)
            val profileRef = db.collection("users").document(uid)
            docPath = profileRef.path
            profileRef.update(
                mapOf(
                    "wardNumber" to Ward47SampleData.WARD_NUMBER,
                    "precinctNumber" to boundedPrecinct,
                    "voterFilePath" to Ward47SampleData.defaultVoterFilePath(boundedPrecinct),
                    "resultsFilePath" to Ward47SampleData.defaultResultsFilePath(boundedPrecinct),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateGitHubConfig(
        owner: String,
        repo: String,
        branch: String,
        voterFilePath: String,
        resultsFilePath: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val safeBranch = branch.trim().ifBlank { "main" }.take(60)
            val profileRef = db.collection("users").document(uid)
            docPath = profileRef.path
            profileRef.update(
                mapOf(
                    "githubOwner" to owner.trim().take(100),
                    "githubRepo" to repo.trim().take(100),
                    "githubBranch" to safeBranch,
                    "voterFilePath" to voterFilePath.trim().take(200),
                    "resultsFilePath" to resultsFilePath.trim().take(200),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordGitHubSyncMetadata(
        isoTimestamp: String,
        commitSha: String?,
        responseIdsToMarkSynced: List<String>
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val profileRef = db.collection("users").document(uid)
            docPath = profileRef.path

            val batch = db.batch()
            val profileUpdate = mapOf(
                "lastGithubSyncAt" to isoTimestamp.take(64),
                "lastCommitSha" to commitSha?.take(64),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.update(profileRef, profileUpdate)

            val responsesCol = profileRef.collection("poll_responses")
            responseIdsToMarkSynced.forEach { responseId ->
                if (responseId.isNotBlank()) {
                    batch.update(
                        responsesCol.document(responseId),
                        mapOf(
                            "syncedToGithub" to true,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addVoter(
        fullName: String,
        streetAddress: String,
        unit: String,
        city: String,
        state: String,
        zipCode: String,
        precinctNumber: Int,
        latitude: Double,
        longitude: Double,
        partyTag: String = "Walk-Up Neighbor"
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/voters"
        return try {
            val uid = requireUserId()
            val cleanName = fullName.trim().take(120)
            val cleanStreet = streetAddress.trim().take(160)
            val cleanCity = city.trim().ifBlank { "Chicago" }.take(60)
            val cleanState = state.trim().ifBlank { "IL" }.take(20)
            val cleanZip = zipCode.trim().ifBlank { "60640" }.take(15)
            require(cleanName.isNotBlank()) { "Voter name is required" }
            require(cleanStreet.isNotBlank()) { "Street address is required" }
            require(cleanZip.length >= 5) { "ZIP code must be at least 5 characters" }

            val voterId = "voter_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val docRef = db.collection("users").document(uid).collection("voters").document(voterId)
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "wardNumber" to Ward47SampleData.WARD_NUMBER,
                "precinctNumber" to precinctNumber.coerceIn(1, 99),
                "fullName" to cleanName,
                "streetAddress" to cleanStreet,
                "unit" to unit.trim().take(40),
                "city" to cleanCity,
                "state" to cleanState,
                "zipCode" to cleanZip,
                "latitude" to latitude.coerceIn(-90.0, 90.0),
                "longitude" to longitude.coerceIn(-180.0, 180.0),
                "doorStatus" to DoorStatus.NOT_VISITED.name,
                "partyTag" to partyTag.trim().take(40),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(voterId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun importVotersBatch(voters: List<VoterRecord>, precinctNumber: Int): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/voters"
        return try {
            val uid = requireUserId()
            val votersCol = db.collection("users").document(uid).collection("voters")
            docPath = votersCol.path
            val boundedPrecinct = precinctNumber.coerceIn(1, 99)

            var importedCount = 0
            voters.chunked(200).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { voter ->
                    val cleanName = voter.fullName.trim().take(120)
                    val cleanStreet = voter.streetAddress.trim().take(160)
                    if (cleanName.isNotBlank() && cleanStreet.isNotBlank()) {
                        val docId = sanitizeDocumentId(
                            "imp_${cleanName}_${cleanStreet}_${voter.unit}"
                        )
                        val docRef = votersCol.document(docId)
                        val payload = mapOf(
                            "userId" to uid,
                            "wardNumber" to voter.wardNumber.toInt().coerceIn(1, 50),
                            "precinctNumber" to (if (voter.precinctNumber > 0) voter.precinctNumber.toInt() else boundedPrecinct).coerceIn(1, 99),
                            "fullName" to cleanName,
                            "streetAddress" to cleanStreet,
                            "unit" to voter.unit.trim().take(40),
                            "city" to voter.city.trim().ifBlank { "Chicago" }.take(60),
                            "state" to voter.state.trim().ifBlank { "IL" }.take(20),
                            "zipCode" to voter.zipCode.trim().padEnd(5, '0').take(15),
                            "latitude" to voter.latitude.coerceIn(-90.0, 90.0),
                            "longitude" to voter.longitude.coerceIn(-180.0, 180.0),
                            "doorStatus" to voter.parsedStatus.name,
                            "partyTag" to voter.partyTag.trim().ifBlank { "Registered Voter" }.take(40),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        batch.set(docRef, payload)
                        importedCount++
                    }
                }
                batch.commit().await()
            }
            Result.success(importedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateDoorStatus(voterId: String, status: DoorStatus): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/voters/$voterId"
        return try {
            val uid = requireUserId()
            require(voterId.isNotBlank()) { "Voter ID cannot be blank" }
            val docRef = db.collection("users").document(uid).collection("voters").document(voterId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "doorStatus" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun submitThreeQuestionPoll(
        voter: VoterRecord,
        captainEmail: String,
        q1AldermanSentiment: String,
        q2KnowsCivicAssembly: String,
        q3SupportsCivicAssembly: String,
        doorNote: String,
        existingResponseId: String? = null
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/poll_responses"
        return try {
            val uid = requireUserId()
            require(voter.id.isNotBlank()) { "Voter ID must not be blank" }
            require(
                q1AldermanSentiment.isNotBlank() &&
                    q2KnowsCivicAssembly.isNotBlank() &&
                    q3SupportsCivicAssembly.isNotBlank()
            ) {
                "Please answer all 3 poll questions before submitting."
            }

            val voterRef = db.collection("users").document(uid).collection("voters").document(voter.id)
            val responsesCol = db.collection("users").document(uid).collection("poll_responses")

            val targetResponseId = existingResponseId?.takeIf { it.isNotBlank() }
                ?: "poll_${voter.id}".take(120)
            val respRef = responsesCol.document(targetResponseId)
            docPath = respRef.path
            val alreadyExists = respRef.get().await().exists()

            val batch = db.batch()
            if (alreadyExists) {
                batch.update(
                    respRef,
                    mapOf(
                        "q1AldermanSentiment" to q1AldermanSentiment.trim().take(80),
                        "q2KnowsCivicAssembly" to q2KnowsCivicAssembly.trim().take(80),
                        "q3SupportsCivicAssembly" to q3SupportsCivicAssembly.trim().take(80),
                        "doorNote" to doorNote.trim().take(500),
                        "syncedToGithub" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "voterId" to voter.id,
                    "voterName" to voter.fullName.trim().take(120),
                    "voterAddress" to voter.formattedAddress.take(200),
                    "wardNumber" to voter.wardNumber.toInt().coerceIn(1, 50),
                    "precinctNumber" to voter.precinctNumber.toInt().coerceIn(1, 99),
                    "captainEmail" to captainEmail.trim().ifBlank { "captain@gmail.com" }.take(120),
                    "q1AldermanSentiment" to q1AldermanSentiment.trim().take(80),
                    "q2KnowsCivicAssembly" to q2KnowsCivicAssembly.trim().take(80),
                    "q3SupportsCivicAssembly" to q3SupportsCivicAssembly.trim().take(80),
                    "doorNote" to doorNote.trim().take(500),
                    "syncedToGithub" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(respRef, payload)
            }

            batch.update(
                voterRef,
                mapOf(
                    "doorStatus" to DoorStatus.POLLED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private fun sanitizeDocumentId(raw: String): String {
        val cleaned = raw.lowercase()
            .replace(Regex("[^a-z0-9_\\-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .take(96)
        return cleaned.ifBlank { "voter_${UUID.randomUUID().toString().replace("-", "").take(12)}" }
    }
}
