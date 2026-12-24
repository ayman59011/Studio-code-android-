package com.omnidroid.ide.sync

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@IgnoreExtraProperties
data class BuildSyncRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val projectId: String = "",
    val projectName: String = "",
    val buildType: String = "DEBUG",
    val status: String = "QUEUED",
    val currentStepIndex: Int = 0,
    val totalSteps: Int = 6,
    val currentStepName: String = "",
    val progressPercent: Int = 0,
    val verifiedDependencies: List<String> = emptyList(),
    val failedDependencies: List<String> = emptyList(),
    val recentLogs: List<String> = emptyList(),
    val errorMessage: String = "",
    val artifactName: String = "",
    val artifactSizeBytes: Long = 0L,
    val artifactSha256: String = "",
    val durationMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class SyncedProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val name: String = "",
    val packageName: String = "",
    val projectType: String = "",
    val targetSdk: Int = 36,
    val dependenciesCount: Int = 0,
    val lastBuildStatus: String = "NONE",
    val lastBuildId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
