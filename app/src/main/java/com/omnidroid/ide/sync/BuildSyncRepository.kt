package com.omnidroid.ide.sync

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class BuildSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        Firebase.auth
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun requireUserEmail(): String {
        return auth.currentUser?.email?.take(200) ?: ""
    }

    fun sanitizeId(raw: String, prefix: String = "id"): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").trim('_')
        return if (cleaned.isNotEmpty()) cleaned.take(120) else "${prefix}_${UUID.randomUUID().toString().take(8)}"
    }

    fun newBuildId(): String {
        val randomSuffix = UUID.randomUUID().toString().replace("-", "").take(8)
        return "build_${System.currentTimeMillis()}_$randomSuffix"
    }

    fun observeUserBuilds(limitCount: Long = 30L): Flow<List<BuildSyncRecord>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/builds"
        emitAll(
            db.collection("users").document(uid).collection("builds")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limitCount)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BuildSyncRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = error.unwrapFirestoreException()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeUserProjects(): Flow<List<SyncedProject>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/projects"
        emitAll(
            db.collection("users").document(uid).collection("projects")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SyncedProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = error.unwrapFirestoreException()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getBuildById(buildId: String): Result<BuildSyncRecord?> {
        val uid = requireUserId()
        val safeBuildId = sanitizeId(buildId, "build")
        val docRef = db.collection("users").document(uid).collection("builds").document(safeBuildId)
        return try {
            val snap = docRef.get().await()
            val item = snap.toObject(
                BuildSyncRecord::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(item)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun startBuildRecord(
        projectId: String,
        projectName: String,
        buildType: String,
        totalSteps: Int,
        initialLogs: List<String> = emptyList(),
        buildId: String = newBuildId()
    ): Result<String> {
        val uid = requireUserId()
        val email = requireUserEmail()
        val safeBuildId = sanitizeId(buildId, "build")
        val safeProjectId = sanitizeId(projectId, "proj")
        val docRef = db.collection("users").document(uid).collection("builds").document(safeBuildId)
        val normalizedType = if (buildType.uppercase() == "RELEASE") "RELEASE" else "DEBUG"
        val boundedLogs = initialLogs.takeLast(90).map { it.take(400) }
        val payload = mapOf(
            "userId" to uid,
            "userEmail" to email,
            "projectId" to safeProjectId,
            "projectName" to projectName.ifBlank { "Untitled" }.take(120),
            "buildType" to normalizedType,
            "status" to "VERIFYING_DEPS",
            "currentStepIndex" to 0,
            "totalSteps" to totalSteps.coerceIn(1, 20),
            "currentStepName" to "Initializing & Verifying Packages",
            "progressPercent" to 5,
            "verifiedDependencies" to emptyList<String>(),
            "failedDependencies" to emptyList<String>(),
            "recentLogs" to boundedLogs,
            "errorMessage" to "",
            "artifactName" to "",
            "artifactSizeBytes" to 0L,
            "artifactSha256" to "",
            "durationMs" to 0L,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        return try {
            docRef.set(payload).await()
            Result.success(safeBuildId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateBuildProgress(
        buildId: String,
        status: String,
        currentStepIndex: Int,
        totalSteps: Int,
        currentStepName: String,
        progressPercent: Int,
        verifiedDependencies: List<String>,
        failedDependencies: List<String>,
        recentLogs: List<String>,
        errorMessage: String = "",
        artifactName: String = "",
        artifactSizeBytes: Long = 0L,
        artifactSha256: String = "",
        durationMs: Long = 0L
    ): Result<Unit> {
        val uid = requireUserId()
        val safeBuildId = sanitizeId(buildId, "build")
        val docRef = db.collection("users").document(uid).collection("builds").document(safeBuildId)
        val safeStatus = when (status) {
            "QUEUED", "VERIFYING_DEPS", "BUILDING", "SUCCESS", "FAILED" -> status
            else -> "BUILDING"
        }
        val updates = mapOf(
            "status" to safeStatus,
            "currentStepIndex" to currentStepIndex.coerceIn(0, 20),
            "totalSteps" to totalSteps.coerceIn(1, 20),
            "currentStepName" to currentStepName.take(200),
            "progressPercent" to progressPercent.coerceIn(0, 100),
            "verifiedDependencies" to verifiedDependencies.take(50).map { it.take(180) },
            "failedDependencies" to failedDependencies.take(50).map { it.take(180) },
            "recentLogs" to recentLogs.takeLast(90).map { it.take(400) },
            "errorMessage" to errorMessage.take(2000),
            "artifactName" to artifactName.take(200),
            "artifactSizeBytes" to artifactSizeBytes.coerceAtLeast(0L),
            "artifactSha256" to artifactSha256.take(128),
            "durationMs" to durationMs.coerceIn(0L, 3_600_000L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        return try {
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun upsertSyncedProject(
        projectId: String,
        name: String,
        packageName: String,
        projectType: String,
        targetSdk: Int,
        dependenciesCount: Int,
        lastBuildStatus: String,
        lastBuildId: String
    ): Result<Unit> {
        val uid = requireUserId()
        val email = requireUserEmail()
        val safeProjectId = sanitizeId(projectId, "proj")
        val docRef = db.collection("users").document(uid).collection("projects").document(safeProjectId)
        val safeBuildStatus = when (lastBuildStatus) {
            "NONE", "BUILDING", "SUCCESS", "FAILED" -> lastBuildStatus
            else -> "NONE"
        }
        return try {
            val existing = docRef.get().await()
            if (existing.exists()) {
                val updates = mapOf(
                    "userEmail" to email,
                    "name" to name.ifBlank { "Untitled" }.take(120),
                    "packageName" to packageName.ifBlank { "com.example.app" }.take(200),
                    "projectType" to projectType.ifBlank { "Kotlin" }.take(40),
                    "targetSdk" to targetSdk.coerceIn(4, 60),
                    "dependenciesCount" to dependenciesCount.coerceIn(0, 200),
                    "lastBuildStatus" to safeBuildStatus,
                    "lastBuildId" to lastBuildId.take(128),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "userEmail" to email,
                    "name" to name.ifBlank { "Untitled" }.take(120),
                    "packageName" to packageName.ifBlank { "com.example.app" }.take(200),
                    "projectType" to projectType.ifBlank { "Kotlin" }.take(40),
                    "targetSdk" to targetSdk.coerceIn(4, 60),
                    "dependenciesCount" to dependenciesCount.coerceIn(0, 200),
                    "lastBuildStatus" to safeBuildStatus,
                    "lastBuildId" to lastBuildId.take(128),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteBuildRecord(buildId: String): Result<Unit> {
        val uid = requireUserId()
        val safeBuildId = sanitizeId(buildId, "build")
        val docRef = db.collection("users").document(uid).collection("builds").document(safeBuildId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }
}
