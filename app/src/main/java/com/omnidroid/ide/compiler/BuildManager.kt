package com.omnidroid.ide.compiler

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import com.omnidroid.ide.data.AppDatabase
import com.omnidroid.ide.data.FileEntity
import com.omnidroid.ide.dependencies.RealDependencyResolver
import com.omnidroid.ide.model.BuildArtifact
import com.omnidroid.ide.model.BuildStatus
import com.omnidroid.ide.model.BuildStep
import com.omnidroid.ide.model.BuildStepStatus
import com.omnidroid.ide.model.BuildType
import com.omnidroid.ide.model.BuildVerificationSummary
import com.omnidroid.ide.model.Diagnostic
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.model.ProjectType
import com.omnidroid.ide.sdk.SdkPackageManager
import com.omnidroid.ide.sync.BuildSyncRepository
import com.omnidroid.ide.terminal.IdeLogBus
import com.omnidroid.ide.terminal.LogLevel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BuildState(
    val projectId: String? = null,
    val status: BuildStatus = BuildStatus.IDLE,
    val buildType: BuildType = BuildType.DEBUG_APK,
    val currentStepIndex: Int = 0,
    val steps: List<BuildStep> = defaultSteps(),
    val progress: Float = 0f,
    val logs: List<String> = emptyList(),
    val lastArtifact: BuildArtifact? = null,
    val errorMessage: String? = null,
    val buildRootPath: String? = null,
    val cloudSyncEmail: String? = null,
    val verifiedDepsCount: Int = 0,
    val failedDepsCount: Int = 0,
    val diagnostics: List<Diagnostic> = emptyList(),
    val missingSdkPackages: List<String> = emptyList(),
    val verificationSummary: BuildVerificationSummary? = null,
    val buildCompletionNonce: Long = 0L
) {
    companion object {
        fun defaultSteps(): List<BuildStep> = listOf(
            BuildStep(
                "1. Workspace & SDK Setup",
                "Preparing build/ directories, syncing sources & validating installed SDK archives"
            ),
            BuildStep(
                "2. Project & Theme Compatibility",
                "Auditing Gradle SDK targets, Manifest, themes, resources & SDK imports"
            ),
            BuildStep(
                "3. Dependencies & Classpath",
                "Verifying Maven / pub.dev dependencies over HTTPS & caching classpath JARs"
            ),
            BuildStep(
                "4. Resources & Manifest (AAPT2)",
                "Validating XML via DOM parser, linking resources.arsc & generating R.java"
            ),
            BuildStep(
                "5. Compilation & Intermediates (ECJ)",
                "Compiling Java via Eclipse ECJ & validating Kotlin/Compose sources"
            ),
            BuildStep(
                "6. Dexing (D8/R8)",
                "Compiling JVM .class intermediates to classes.dex via D8/R8"
            ),
            BuildStep(
                "7. Packaging, Signing & Verification",
                "Signing with ApkSigner (v1/v2/v3) & running ApkVerifier structural checks"
            )
        )
    }
}

/**
 * Genuine Result-Driven BuildManager:
 * - Requires real SDK packages on disk ([SdkPackageManager.validateBuildPrerequisitesForProject])
 * - Enforces strict compatibility & theme/resource checks ([ProjectCompatibilityValidator])
 * - Compiles Java via Eclipse ECJ ([CompilerService]) -> Dalvik DEX via D8/R8 ([D8R8Dexer])
 * - Signs APK/AAB via ApkSigner & verifies cryptographically ([APKSigner], [APKInstaller.verifyBuiltArtifact])
 * - Never auto-launches system installer before verified completion; exposes result state for UI confirmation.
 */
open class BuildManager(
    protected val context: Context,
    private val injectedSyncRepository: BuildSyncRepository? = null
) {

    val buildDirManager = BuildDirManager(context)
    val toolchainManager = ToolchainManager(context)
    val pluginLoader = PluginLoader(toolchainManager)
    val compilerService = CompilerService(toolchainManager, pluginLoader)
    val apkInstaller = APKInstaller(context)

    private val projectBuildStates = java.util.concurrent.ConcurrentHashMap<String, BuildState>()
    @Volatile
    private var activeProjectId: String? = null

    private val _buildState = MutableStateFlow(BuildState())
    val buildState: StateFlow<BuildState> = _buildState.asStateFlow()

    fun switchProject(projectId: String) {
        if (activeProjectId == projectId && _buildState.value.projectId == projectId) return
        activeProjectId?.let { prevId ->
            projectBuildStates[prevId] = _buildState.value
        }
        activeProjectId = projectId
        _buildState.value = projectBuildStates[projectId] ?: BuildState(projectId = projectId)
    }

    fun clearActiveProject() {
        activeProjectId?.let { prevId ->
            projectBuildStates[prevId] = _buildState.value
        }
        activeProjectId = null
        _buildState.value = BuildState()
    }

    fun removeProjectState(projectId: String) {
        projectBuildStates.remove(projectId)
        if (activeProjectId == projectId) {
            activeProjectId = null
            _buildState.value = BuildState()
        }
    }

    private fun updateBuildStateForProject(projectId: String, transform: (BuildState) -> BuildState) {
        val prev = projectBuildStates[projectId] ?: BuildState(projectId = projectId)
        val next = transform(prev).copy(projectId = projectId)
        projectBuildStates[projectId] = next
        if (activeProjectId == projectId || activeProjectId == null) {
            if (activeProjectId == null) activeProjectId = projectId
            _buildState.value = next
        }
    }

    protected open fun resolveSyncRepository(): Pair<BuildSyncRepository?, String?> {
        if (injectedSyncRepository != null) {
            val email = runCatching {
                if (FirebaseApp.getApps(context).isNotEmpty()) Firebase.auth.currentUser?.email else null
            }.getOrNull()
            return injectedSyncRepository to email
        }
        return runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) return@runCatching null to null
            val user = Firebase.auth.currentUser ?: return@runCatching null to null
            BuildSyncRepository(context) to (user.email ?: user.uid)
        }.getOrDefault(null to null)
    }

    suspend fun runBuild(
        project: IdeProject,
        files: List<IdeFile>,
        buildType: BuildType,
        onLogEmitted: (String) -> Unit = {}
    ): BuildArtifact? = withContext(Dispatchers.IO) {
        val steps = BuildState.defaultSteps().toMutableList()
        val totalSteps = steps.size
        val allLogs = mutableListOf<String>()
        val collectedDiagnostics = mutableListOf<Diagnostic>()
        var currentStagePath = buildDirManager.getBuildRootDir(project).absolutePath
        var currentStageIdx = 0
        var activeDirs: BuildDirManager.BuildDirectories? = null

        val verifiedDeps = mutableListOf<String>()
        val failedDeps = mutableListOf<String>()
        val startTime = System.currentTimeMillis()

        val (syncRepo, syncEmail) = resolveSyncRepository()
        var activeCloudBuildId: String? = null
        var terminalStateWritten = false
        var lastSyncPushMs = 0L

        fun emitStdout(msg: String) {
            allLogs.add(msg)
            onLogEmitted(msg)
            IdeLogBus.log(LogLevel.INFO, "Build", msg)
            updateBuildStateForProject(project.id) { it.copy(logs = allLogs.toList()) }
        }

        fun emitStderr(msg: String) {
            val formatted = if (msg.startsWith("[ERROR]") || msg.startsWith("[FATAL]") || msg.startsWith("[STDERR]") || msg.startsWith("[COMPAT ERROR]")) {
                msg
            } else {
                "[ERROR] $msg"
            }
            allLogs.add(formatted)
            onLogEmitted(formatted)
            IdeLogBus.log(LogLevel.ERROR, "Build", formatted)
            updateBuildStateForProject(project.id) { it.copy(logs = allLogs.toList()) }
        }

        suspend fun pushCloudProgress(
            status: String,
            stepIndexOneBased: Int,
            stepName: String,
            progressPercent: Int,
            errorMessage: String = "",
            artifactName: String = "",
            artifactSizeBytes: Long = 0L,
            artifactSha256: String = "",
            force: Boolean = false
        ) {
            val repo = syncRepo ?: return
            val buildId = activeCloudBuildId ?: return
            if (terminalStateWritten) return

            val now = System.currentTimeMillis()
            if (!force && now - lastSyncPushMs < 350L) return
            lastSyncPushMs = now

            val isTerminal = status == "SUCCESS" || status == "FAILED"
            if (isTerminal) terminalStateWritten = true

            repo.updateBuildProgress(
                buildId = buildId,
                status = status,
                currentStepIndex = stepIndexOneBased.coerceIn(0, totalSteps),
                totalSteps = totalSteps,
                currentStepName = stepName,
                progressPercent = progressPercent.coerceIn(0, 100),
                verifiedDependencies = verifiedDeps.toList(),
                failedDependencies = failedDeps.toList(),
                recentLogs = allLogs.takeLast(90),
                errorMessage = errorMessage,
                artifactName = artifactName,
                artifactSizeBytes = artifactSizeBytes,
                artifactSha256 = artifactSha256,
                durationMs = System.currentTimeMillis() - startTime
            )
        }

        emitStdout("==================================================")
        emitStdout("OmniDroid Studio — Genuine Compilation & Verification Pipeline")
        emitStdout("Project: ${project.name} (${project.packageName})")
        emitStdout("Variant: $buildType | MinSDK=${project.minSdk} | TargetSDK=${project.targetSdk}")
        if (!syncEmail.isNullOrBlank()) {
            emitStdout("Cloud Sync Account: $syncEmail")
        }
        emitStdout("Started: ${SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())}")
        emitStdout("==================================================")

        updateBuildStateForProject(project.id) {
            BuildState(
                projectId = project.id,
                status = BuildStatus.BUILDING,
                buildType = buildType,
                currentStepIndex = 0,
                steps = steps,
                progress = 0.04f,
                logs = allLogs,
                buildRootPath = currentStagePath,
                cloudSyncEmail = syncEmail
            )
        }

        val variantStr = if (buildType == BuildType.RELEASE_APK || buildType == BuildType.AAB_BUNDLE) "RELEASE" else "DEBUG"
        if (syncRepo != null) {
            val created = syncRepo.startBuildRecord(
                projectId = project.id,
                projectName = project.name,
                buildType = variantStr,
                totalSteps = totalSteps,
                initialLogs = allLogs
            )
            activeCloudBuildId = created.getOrNull()
            if (activeCloudBuildId != null) {
                emitStdout("[CloudSync] Live Firestore session started (id=$activeCloudBuildId)")
                syncRepo.upsertSyncedProject(
                    projectId = project.id,
                    name = project.name,
                    packageName = project.packageName,
                    projectType = project.type.displayName,
                    targetSdk = project.targetSdk,
                    dependenciesCount = files.filter { it.name.startsWith("build.gradle") || it.name == "pubspec.yaml" }.size,
                    lastBuildStatus = "BUILDING",
                    lastBuildId = activeCloudBuildId!!
                )
            }
        }

        suspend fun abortWithFailure(
            failedStepIdx: Int,
            error: String,
            failingPath: String,
            dirs: BuildDirManager.BuildDirectories?,
            missingSdks: List<String> = emptyList(),
            extraDiagnostics: List<Diagnostic> = emptyList()
        ): BuildArtifact? {
            if (failedStepIdx in steps.indices) {
                steps[failedStepIdx] = steps[failedStepIdx].copy(status = BuildStepStatus.FAILED)
            }
            val finalDiags = (collectedDiagnostics + extraDiagnostics).distinctBy {
                "${it.file}:${it.line}:${it.column}:${it.message}"
            }
            emitStderr("[FATAL] Build aborted at '$failingPath': $error")
            runCatching {
                if (dirs != null && dirs.logsDir.exists()) {
                    File(dirs.logsDir, "build-log.txt").writeText(allLogs.joinToString("\n"))
                }
            }
            pushCloudProgress(
                status = "FAILED",
                stepIndexOneBased = failedStepIdx + 1,
                stepName = steps.getOrNull(failedStepIdx)?.name ?: "Failed",
                progressPercent = ((failedStepIdx + 1) * 100 / totalSteps).coerceIn(5, 99),
                errorMessage = "$error ($failingPath)",
                force = true
            )
            if (syncRepo != null && activeCloudBuildId != null) {
                syncRepo.upsertSyncedProject(
                    projectId = project.id,
                    name = project.name,
                    packageName = project.packageName,
                    projectType = project.type.displayName,
                    targetSdk = project.targetSdk,
                    dependenciesCount = verifiedDeps.size + failedDeps.size,
                    lastBuildStatus = "FAILED",
                    lastBuildId = activeCloudBuildId!!
                )
            }
            updateBuildStateForProject(project.id) {
                it.copy(
                    status = BuildStatus.FAILED,
                    steps = steps.toList(),
                    logs = allLogs.toList(),
                    lastArtifact = null,
                    errorMessage = "$error (at $failingPath)",
                    verifiedDepsCount = verifiedDeps.size,
                    failedDepsCount = failedDeps.size,
                    diagnostics = finalDiags,
                    missingSdkPackages = missingSdks,
                    verificationSummary = null,
                    buildCompletionNonce = System.currentTimeMillis()
                )
            }
            return null
        }

        try {
            // ------------------------------------------------------------------
            // STEP 1: Workspace & SDK Prerequisites Check
            // ------------------------------------------------------------------
            currentStageIdx = 0
            steps[0] = steps[0].copy(status = BuildStepStatus.RUNNING)
            updateBuildStateForProject(project.id) { it.copy(currentStepIndex = 0, steps = steps.toList(), progress = 0.08f) }
            val s1Start = System.currentTimeMillis()
            emitStdout(">>> [STEP 1/7] Workspace & SDK Verification...")

            val dirs = buildDirManager.prepareBuildDirectories(project, buildType, cleanIntermediates = true)
            activeDirs = dirs
            currentStagePath = dirs.buildRootDir.absolutePath

            emitStdout("[BuildDirManager] Root: ${dirs.buildRootDir.absolutePath}")
            val synced = buildDirManager.syncSourcesToWorkspace(dirs, files)
            emitStdout("[WorkspaceSync] Materialized $synced source file(s) into ${dirs.srcStagingDir.relativeTo(dirs.projectRootDir).path}")

            val sdkMgr = SdkPackageManager.getInstance(context)
            val sdkCheck = sdkMgr.validateBuildPrerequisitesForProject(project, files)
            sdkCheck.statusSummary.lines().forEach { line ->
                if (!sdkCheck.isReady && line.startsWith("✗")) emitStderr(line) else emitStdout("[SDK] $line")
            }

            if (!sdkCheck.isReady) {
                val missingNames = sdkCheck.missingPackages.joinToString(", ")
                return@withContext abortWithFailure(
                    failedStepIdx = 0,
                    error = "حزم SDK المطلوبة للبناء غير مثبّتة أو غير مكتملة: $missingNames. قم بتثبيتها من الإعدادات > مدير SDK.",
                    failingPath = "sdk_packages://missing/${sdkCheck.missingPackages.joinToString("+")}",
                    dirs = dirs,
                    missingSdks = sdkCheck.missingPackages
                )
            }

            val workspaceLocalJars = dirs.srcStagingDir.walkTopDown()
                .filter { file ->
                    if (!file.isFile || !file.extension.equals("jar", ignoreCase = true)) return@filter false
                    val normPath = file.absolutePath.replace('\\', '/')
                    if (normPath.contains("/gradle/wrapper/") || normPath.contains("/build/")) return@filter false
                    isValidZipArchive(file)
                }
                .toList()
            val sdkIndex = sdkMgr.buildSdkToolchainIndex(workspaceLocalJars)

            steps[0] = steps[0].copy(
                status = BuildStepStatus.COMPLETED,
                durationMs = System.currentTimeMillis() - s1Start
            )
            pushCloudProgress("BUILDING", 1, steps[0].name, 14, force = true)

            // ------------------------------------------------------------------
            // STEP 2: Strict Project, Theme, Resource & SDK Compatibility Audit
            // ------------------------------------------------------------------
            currentStageIdx = 1
            currentStagePath = dirs.srcStagingDir.absolutePath
            steps[1] = steps[1].copy(status = BuildStepStatus.RUNNING)
            updateBuildStateForProject(project.id) { it.copy(currentStepIndex = 1, steps = steps.toList(), progress = 0.22f) }
            val s2Start = System.currentTimeMillis()
            emitStdout(">>> [STEP 2/7] Auditing Project, Manifest, Themes, Resources & Imports...")
            pushCloudProgress("BUILDING", 2, steps[1].name, 22, force = true)

            val compatReport = ProjectCompatibilityValidator.validateProject(project, files, sdkIndex)
            collectedDiagnostics.addAll(compatReport.diagnostics)
            compatReport.logs.forEach { log ->
                if (log.contains("ERROR")) emitStderr(log) else emitStdout(log)
            }

            if (!compatReport.isCompatible) {
                val firstErr = compatReport.diagnostics.firstOrNull { it.severity == com.omnidroid.ide.model.DiagnosticSeverity.ERROR }
                val summary = firstErr?.let { "${it.file}:${it.line}: ${it.message}" }
                    ?: "Project compatibility validation failed (${compatReport.errorCount} error(s))"
                return@withContext abortWithFailure(
                    failedStepIdx = 1,
                    error = summary,
                    failingPath = firstErr?.file ?: currentStagePath,
                    dirs = dirs
                )
            }

            steps[1] = steps[1].copy(
                status = BuildStepStatus.COMPLETED,
                durationMs = System.currentTimeMillis() - s2Start
            )
            pushCloudProgress("BUILDING", 2, steps[1].name, 28, force = true)

            // ------------------------------------------------------------------
            // STEP 3: Live Dependency Verification & Classpath Caching
            // ------------------------------------------------------------------
            currentStageIdx = 2
            currentStagePath = "remote-repositories://maven-and-pub"
            steps[2] = steps[2].copy(status = BuildStepStatus.RUNNING)
            updateBuildStateForProject(project.id) { it.copy(currentStepIndex = 2, steps = steps.toList(), progress = 0.36f) }
            val s3Start = System.currentTimeMillis()
            emitStdout(">>> [STEP 3/7] Verifying Dependencies & Caching Classpath JARs...")
            pushCloudProgress("VERIFYING_DEPS", 3, steps[2].name, 36, force = true)

            val depReport = RealDependencyResolver.verifyProjectDependencies(
                files = files,
                cacheDir = File(context.filesDir, "maven_cache")
            ) { line ->
                if (line.contains("[ERROR]") || line.contains("✗")) emitStderr(line) else emitStdout(line)
            }
            verifiedDeps.addAll(depReport.verified.map { "${it.coordinate} (${it.repository})" })
            failedDeps.addAll(depReport.failed.map { "${it.coordinate}: ${it.reason}" })
            updateBuildStateForProject(project.id) {
                it.copy(
                    verifiedDepsCount = verifiedDeps.size,
                    failedDepsCount = failedDeps.size
                )
            }

            if (!depReport.isAllVerified) {
                val summaryErr = depReport.failed.joinToString("; ") { "${it.coordinate} -> ${it.reason}" }
                return@withContext abortWithFailure(
                    failedStepIdx = 2,
                    error = "Dependency verification failed (${depReport.failed.size} unresolved): $summaryErr",
                    failingPath = currentStagePath,
                    dirs = dirs
                )
            }

            val cachedDepJars = if (depReport.verified.isNotEmpty()) {
                RealDependencyResolver.resolveAndCacheJavaClasspathJars(context, files, ::emitStdout)
            } else {
                emptyList()
            }
            val cachedNativeLibs = if (project.type == ProjectType.LIBGDX ||
                files.any { !it.isDirectory && it.content.contains("com.badlogicgames.gdx") }
            ) {
                RealDependencyResolver.resolveAndCacheAndroidNativeLibs(context, files, ::emitStdout)
            } else {
                emptyMap()
            }

            val buildPrefs = runCatching {
                com.omnidroid.ide.data.SettingsManager.getInstance(context).settings.value
            }.getOrNull()

            if ((buildPrefs?.enableDependencyConflictCheck != false) && depReport.verified.isNotEmpty()) {
                val conflictReport = com.omnidroid.ide.dependencies.DependencyConflictAnalyzer.analyze(depReport.verified)
                if (conflictReport.hasConflicts) {
                    emitStdout("  [Deps] Detected ${conflictReport.conflicts.size} version conflict(s):")
                    conflictReport.conflicts.forEach { c ->
                        emitStdout("    ! ${c.moduleKey}: versions ${c.requestedVersions.joinToString(", ")} -> recommend ${c.recommendedVersion}")
                    }
                }
            }

            val incrementalJavaTarget = buildPrefs?.javaTargetVersion ?: "1.8"
            val incrementalCacheEnabled = buildPrefs?.enableIncrementalBuildCache != false
            val incrementalSnapshot = if (incrementalCacheEnabled) {
                IncrementalBuildCache.computeSnapshot(
                    files = files,
                    buildType = buildType,
                    minSdk = project.minSdk,
                    javaTargetVersion = incrementalJavaTarget,
                    extraJarNames = (workspaceLocalJars + cachedDepJars).map { it.name }
                )
            } else null
            if (incrementalSnapshot != null) {
                val prevFileHashes = IncrementalBuildCache.loadFileHashes(dirs.incrementalDir)
                if (prevFileHashes.isNotEmpty()) {
                    val delta = IncrementalBuildCache.computeDelta(prevFileHashes, incrementalSnapshot.fileHashes)
                    emitStdout("  [Incremental] ${delta.summary()}")
                }
            }

            steps[2] = steps[2].copy(
                status = BuildStepStatus.COMPLETED,
                durationMs = System.currentTimeMillis() - s3Start
            )
            pushCloudProgress("BUILDING", 3, steps[2].name, 44, force = true)

            // ------------------------------------------------------------------
            // STEP 4: Resources & Manifest Linking (AAPT2)
            // ------------------------------------------------------------------
            currentStageIdx = 3
            currentStagePath = dirs.compiledResDir.absolutePath
            steps[3] = steps[3].copy(status = BuildStepStatus.RUNNING)
            updateBuildStateForProject(project.id) { it.copy(currentStepIndex = 3, steps = steps.toList(), progress = 0.54f) }
            val s4Start = System.currentTimeMillis()
            emitStdout(">>> [STEP 4/7] Compiling XML Resources, R.java & resources.arsc...")
            pushCloudProgress("BUILDING", 4, steps[3].name, 54, force = true)

            val (rJavaOutput, buildConfigOutput) = compilerService.generateSourcesAndResources(
                project = project,
                files = files,
                buildType = buildType,
                dirs = dirs,
                onStdout = ::emitStdout,
                onStderr = ::emitStderr
            )

            steps[3] = steps[3].copy(
                status = BuildStepStatus.COMPLETED,
                durationMs = System.currentTimeMillis() - s4Start
            )
            pushCloudProgress("BUILDING", 4, steps[3].name, 60, force = true)

            // ------------------------------------------------------------------
            // STEP 5: Compilation & Intermediates (Eclipse ECJ + Kotlin AST)
            // ------------------------------------------------------------------
            currentStageIdx = 4
            currentStagePath = dirs.compiledClassesDir.absolutePath
            steps[4] = steps[4].copy(status = BuildStepStatus.RUNNING)
            updateBuildStateForProject(project.id) { it.copy(currentStepIndex = 4, steps = steps.toList(), progress = 0.70f) }
            val s5Start = System.currentTimeMillis()
            emitStdout(">>> [STEP 5/7] Compiling Java (ECJ) & Verifying Kotlin Intermediates...")
            pushCloudProgress("BUILDING", 5, steps[4].name, 70, force = true)

            val javaTarget = runCatching {
                com.omnidroid.ide.data.SettingsManager.getInstance(context).settings.value.javaTargetVersion
            }.getOrDefault("1.8")
            val compileResult = compilerService.compileProjectSources(
                project = project,
                files = files,
                dirs = dirs,
                rJavaContent = rJavaOutput,
                buildConfigContent = buildConfigOutput,
                onStdout = ::emitStdout,
                onStderr = ::emitStderr,
                extraProjectJars = workspaceLocalJars + cachedDepJars,
                javaTargetVersion = javaTarget
            )
            if (!compileResult.success) {
                return@withContext abortWithFailure(
                    failedStepIdx = 4,
                    error = compileResult.errorMessage ?: "Compilation failed",
                    failingPath = currentStagePath,
                    dirs = dirs,
                    extraDiagnostics = compileResult.diagnostics
                )
            }

            steps[4] = steps[4].copy(
                status = BuildStepStatus.COMPLETED,
                durationMs = System.currentTimeMillis() - s5Start
            )
            pushCloudProgress("BUILDING", 5, steps[4].name, 78, force = true)

            // ------------------------------------------------------------------
            // STEP 6: Real D8 / R8 Dexing (Android App Targets Only)
            // ------------------------------------------------------------------
            currentStageIdx = 5
            currentStagePath = dirs.dexOutDir.absolutePath
            steps[5] = steps[5].copy(status = BuildStepStatus.RUNNING)
            updateBuildStateForProject(project.id) { it.copy(currentStepIndex = 5, steps = steps.toList(), progress = 0.86f) }
            val s6Start = System.currentTimeMillis()

            val dexResult: DexResult = when (project.type) {
                ProjectType.JAVA_APP, ProjectType.JAVA_LIB -> {
                    emitStdout(">>> [STEP 6/7] Skipped D8/R8 — pure JVM module targets .jar output.")
                    DexResult(
                        success = true,
                        dexBytes = ByteArray(0),
                        logs = listOf("[D8/R8] Skipped for JVM JAR target"),
                        classCount = compileResult.compiledClassFiles.size,
                        methodCount = 0,
                        dexOutputFile = null
                    )
                }
                ProjectType.LIBRARY -> {
                    emitStdout(">>> [STEP 6/7] Skipped D8/R8 — Android Library module targets .aar archive.")
                    DexResult(
                        success = true,
                        dexBytes = ByteArray(0),
                        logs = listOf("[D8/R8] Skipped for Android Library AAR target"),
                        classCount = compileResult.compiledClassFiles.size,
                        methodCount = 0,
                        dexOutputFile = null
                    )
                }
                ProjectType.FLUTTER -> {
                    emitStdout(">>> [STEP 6/7] Skipped D8/R8 — Flutter module packages Dart & pubspec bundle.")
                    DexResult(
                        success = true,
                        dexBytes = ByteArray(0),
                        logs = listOf("[D8/R8] Skipped for Flutter Dart bundle target"),
                        classCount = 0,
                        methodCount = 0,
                        dexOutputFile = null
                    )
                }
                ProjectType.RUST_CLI, ProjectType.RUST_LIB -> {
                    emitStdout(">>> [STEP 6/7] Skipped D8/R8 — Pure Rust crate targets Cargo bundle output.")
                    DexResult(
                        success = true,
                        dexBytes = ByteArray(0),
                        logs = listOf("[D8/R8] Skipped for pure Rust Cargo crate target"),
                        classCount = 0,
                        methodCount = 0,
                        dexOutputFile = null
                    )
                }
                else -> {
                    emitStdout(">>> [STEP 6/7] Executing D8/R8 Bytecode Dexer...")
                    pushCloudProgress("BUILDING", 6, steps[5].name, 86, force = true)
                    val isRelease = buildType == BuildType.RELEASE_APK || buildType == BuildType.AAB_BUNDLE
                    D8R8Dexer.compileIntermediatesToDex(
                        dirs = dirs,
                        files = files,
                        isRelease = isRelease,
                        buildType = buildType,
                        androidBootJar = sdkIndex.androidJarFile,
                        classpathJars = emptyList(),
                        minSdk = project.minSdk,
                        programJars = workspaceLocalJars + cachedDepJars
                    ).also { result ->
                        result.logs.forEach { log ->
                            if (log.startsWith("[ERROR]")) emitStderr(log) else emitStdout(log)
                        }
                    }
                }
            }
            if (!dexResult.success) {
                return@withContext abortWithFailure(
                    failedStepIdx = 5,
                    error = dexResult.logs.lastOrNull { it.startsWith("[ERROR]") } ?: "D8/R8 Dexing failed",
                    failingPath = currentStagePath,
                    dirs = dirs
                )
            }

            steps[5] = steps[5].copy(
                status = BuildStepStatus.COMPLETED,
                durationMs = System.currentTimeMillis() - s6Start
            )
            pushCloudProgress("BUILDING", 6, steps[5].name, 92, force = true)

            // ------------------------------------------------------------------
            // STEP 7: Packaging, ApkSigner (v1/v2/v3) & Pre-Install Verification
            // ------------------------------------------------------------------
            currentStageIdx = 6
            currentStagePath = dirs.activeOutputDir(buildType, project.type).absolutePath
            steps[6] = steps[6].copy(status = BuildStepStatus.RUNNING)
            updateBuildStateForProject(project.id) { it.copy(currentStepIndex = 6, steps = steps.toList(), progress = 0.95f) }
            val s7Start = System.currentTimeMillis()
            emitStdout(">>> [STEP 7/7] Packaging, Signing & Verifying Output Artifact...")
            pushCloudProgress("BUILDING", 7, steps[6].name, 95, force = true)

            val signResult = when (project.type) {
                ProjectType.LIBRARY -> APKSigner.packageAarLibrary(project, files, dirs, buildType)
                ProjectType.JAVA_APP, ProjectType.JAVA_LIB -> APKSigner.packageJarArchive(project, dirs, buildType)
                ProjectType.FLUTTER -> APKSigner.packageFlutterBundle(project, files, dirs, buildType)
                ProjectType.RUST_CLI, ProjectType.RUST_LIB -> APKSigner.packageRustBundle(project, files, dirs, buildType)
                else -> APKSigner.packageAndSignFromBuildDirs(
                    context = context,
                    project = project,
                    files = files,
                    dirs = dirs,
                    buildType = buildType,
                    extraNativeEntries = cachedNativeLibs
                )
            }
            signResult.logs.forEach { log ->
                if (log.startsWith("[ERROR]")) emitStderr(log) else emitStdout(log)
            }
            if (!signResult.success || signResult.artifact == null) {
                return@withContext abortWithFailure(
                    failedStepIdx = 6,
                    error = signResult.logs.lastOrNull { it.startsWith("[ERROR]") } ?: "Packaging & Signing failed",
                    failingPath = currentStagePath,
                    dirs = dirs
                )
            }

            val artifact = signResult.artifact
            val verification = apkInstaller.verifyBuiltArtifact(
                artifact = artifact,
                expectedPackageName = project.packageName,
                dexClassCount = dexResult.classCount,
                dexMethodCount = dexResult.methodCount
            )
            if (!verification.isVerified) {
                return@withContext abortWithFailure(
                    failedStepIdx = 6,
                    error = "Artifact verification failed: ${verification.errorReason}",
                    failingPath = artifact.filePath,
                    dirs = dirs
                )
            }

            val artifactFile = File(artifact.filePath)
            val realSha256 = verification.packageSha256.ifBlank { computeSha256(artifactFile) }
            val realSize = if (artifactFile.exists()) artifactFile.length() else artifact.sizeBytes

            steps[6] = steps[6].copy(
                status = BuildStepStatus.COMPLETED,
                durationMs = System.currentTimeMillis() - s7Start
            )

            val totalTime = (System.currentTimeMillis() - startTime) / 1000f
            emitStdout("==================================================")
            emitStdout("BUILD & VERIFICATION SUCCESSFUL in ${String.format(Locale.US, "%.2f", totalTime)}s")
            emitStdout("Output: ${artifact.fileName} (${realSize} bytes)")
            emitStdout("Signature: ${verification.signatureSchemeLabel} | InstallableAPK=${verification.isInstallableApk}")
            emitStdout("SHA-256: $realSha256")
            emitStdout("==================================================")

            incrementalSnapshot?.let { snapshot ->
                runCatching { IncrementalBuildCache.saveSnapshot(dirs.incrementalDir, snapshot) }
            }
            File(dirs.logsDir, "build-log.txt").writeText(allLogs.joinToString("\n"))
            syncBuildArtifactsToDatabase(
                project = project,
                dirs = dirs,
                artifact = artifact,
                buildType = buildType,
                totalTimeSec = totalTime,
                sha256 = realSha256,
                dexClassCount = dexResult.classCount,
                dexMethodCount = dexResult.methodCount
            )

            pushCloudProgress(
                status = "SUCCESS",
                stepIndexOneBased = totalSteps,
                stepName = steps.last().name,
                progressPercent = 100,
                artifactName = artifact.fileName,
                artifactSizeBytes = realSize,
                artifactSha256 = realSha256,
                force = true
            )
            if (syncRepo != null && activeCloudBuildId != null) {
                syncRepo.upsertSyncedProject(
                    projectId = project.id,
                    name = project.name,
                    packageName = project.packageName,
                    projectType = project.type.displayName,
                    targetSdk = project.targetSdk,
                    dependenciesCount = verifiedDeps.size,
                    lastBuildStatus = "SUCCESS",
                    lastBuildId = activeCloudBuildId!!
                )
            }

            updateBuildStateForProject(project.id) {
                it.copy(
                    status = BuildStatus.SUCCESS,
                    currentStepIndex = steps.size,
                    steps = steps.toList(),
                    progress = 1.0f,
                    logs = allLogs,
                    lastArtifact = artifact.copy(sizeBytes = realSize),
                    buildRootPath = dirs.buildRootDir.absolutePath,
                    cloudSyncEmail = syncEmail,
                    verifiedDepsCount = verifiedDeps.size,
                    failedDepsCount = failedDeps.size,
                    diagnostics = collectedDiagnostics.toList(),
                    missingSdkPackages = emptyList(),
                    verificationSummary = verification,
                    buildCompletionNonce = System.currentTimeMillis()
                )
            }

            return@withContext artifact.copy(sizeBytes = realSize)
        } catch (ce: CancellationException) {
            emitStderr("[FATAL] Build cancelled by user at path: $currentStagePath")
            pushCloudProgress(
                status = "FAILED",
                stepIndexOneBased = currentStageIdx + 1,
                stepName = steps.getOrNull(currentStageIdx)?.name ?: "Cancelled",
                progressPercent = ((currentStageIdx + 1) * 100 / totalSteps).coerceIn(5, 99),
                errorMessage = "Build cancelled by user",
                force = true
            )
            throw ce
        } catch (e: Throwable) {
            val topFrame = e.stackTrace.firstOrNull()?.let { "${it.className}.${it.methodName}(${it.fileName}:${it.lineNumber})" } ?: "unknown"
            val detail = "${e::class.java.simpleName}: ${e.message ?: "Unexpected failure"} @ $topFrame"
            emitStderr("[ERROR] Exception in step '${steps.getOrNull(currentStageIdx)?.name ?: "Build"}'")
            emitStderr("[ERROR] Details: $detail")
            return@withContext abortWithFailure(currentStageIdx, detail, currentStagePath, activeDirs)
        }
    }

    private fun computeSha256(file: File): String {
        if (!file.exists()) return ""
        return runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { fis ->
                val buf = ByteArray(16 * 1024)
                var read: Int
                while (fis.read(buf).also { read = it } != -1) {
                    md.update(buf, 0, read)
                }
            }
            md.digest().joinToString("") { "%02x".format(it) }
        }.getOrDefault("")
    }

    private suspend fun syncBuildArtifactsToDatabase(
        project: IdeProject,
        dirs: BuildDirManager.BuildDirectories,
        artifact: BuildArtifact,
        buildType: BuildType,
        totalTimeSec: Float,
        sha256: String,
        dexClassCount: Int,
        dexMethodCount: Int
    ) {
        try {
            val dao = AppDatabase.getDatabase(context).ideDao()
            val variant = dirs.variantName(buildType)
            val pkgPath = project.packageName.replace('.', '/')

            val rJavaFile = File(dirs.generatedRDir, "R.java")
            val buildConfigFile = File(dirs.generatedBuildConfigDir, "BuildConfig.java")
            val mergedManifestFile = File(dirs.mergedManifestDir, "AndroidManifest.xml")
            val metadataFile = File(dirs.activeOutputDir(buildType, project.type), "output-metadata.json")
            val logFile = File(dirs.logsDir, "build-log.txt")
            val classesJarFile = File(dirs.compiledClassesDir, "classes.jar")
            val classesDexFile = File(dirs.dexOutDir, "classes.dex")
            val arscFile = File(dirs.linkedResDir, "resources.arsc")
            val dexMetrics = if (classesDexFile.exists()) {
                D8R8Dexer.parseDexHeaderMetrics(classesDexFile.readBytes())
            } else null

            val relApkPath = File(artifact.filePath).relativeTo(dirs.projectRootDir).path
            val entities = mutableListOf<FileEntity>()
            if (rJavaFile.exists()) {
                entities.add(
                    FileEntity(
                        id = "${project.id}_build_r_java",
                        projectId = project.id,
                        name = "R.java",
                        path = "build/generated/source/r/$variant/$pkgPath/R.java",
                        content = rJavaFile.readText(),
                        isDirectory = false
                    )
                )
            }
            if (buildConfigFile.exists()) {
                entities.add(
                    FileEntity(
                        id = "${project.id}_build_config",
                        projectId = project.id,
                        name = "BuildConfig.java",
                        path = "build/generated/source/buildConfig/$variant/$pkgPath/BuildConfig.java",
                        content = buildConfigFile.readText(),
                        isDirectory = false
                    )
                )
            }
            if (mergedManifestFile.exists()) {
                entities.add(
                    FileEntity(
                        id = "${project.id}_merged_manifest",
                        projectId = project.id,
                        name = "AndroidManifest.xml",
                        path = "build/intermediates/merged_manifest/$variant/AndroidManifest.xml",
                        content = mergedManifestFile.readText(),
                        isDirectory = false
                    )
                )
            }
            if (classesJarFile.exists()) {
                entities.add(
                    FileEntity(
                        id = "${project.id}_classes_jar",
                        projectId = project.id,
                        name = "classes.jar",
                        path = "build/intermediates/compiled_classes/$variant/classes.jar",
                        content = "// ECJ compiled classes.jar on disk: ${classesJarFile.length()} bytes",
                        isDirectory = false
                    )
                )
            }
            if (classesDexFile.exists()) {
                entities.add(
                    FileEntity(
                        id = "${project.id}_classes_dex",
                        projectId = project.id,
                        name = "classes.dex",
                        path = "build/intermediates/dex/$variant/classes.dex",
                        content = "// ${dexMetrics?.magic ?: "DEX"} binary on disk: ${classesDexFile.length()} bytes ($dexClassCount classes, $dexMethodCount methods)",
                        isDirectory = false
                    )
                )
            }
            if (arscFile.exists()) {
                entities.add(
                    FileEntity(
                        id = "${project.id}_resources_arsc",
                        projectId = project.id,
                        name = "resources.arsc",
                        path = "build/intermediates/res_linked/$variant/resources.arsc",
                        content = "// Binary resources.arsc on disk: ${arscFile.length()} bytes",
                        isDirectory = false
                    )
                )
            }
            entities.add(
                FileEntity(
                    id = "${project.id}_build_apk",
                    projectId = project.id,
                    name = artifact.fileName,
                    path = relApkPath,
                    content = "// Verified Artifact: ${artifact.fileName}\n// Type: ${artifact.fileType}\n// Size: ${artifact.sizeBytes} bytes\n// SHA-256: $sha256\n// Path: ${artifact.filePath}",
                    isDirectory = false
                )
            )
            entities.add(
                FileEntity(
                    id = "${project.id}_output_metadata",
                    projectId = project.id,
                    name = "output-metadata.json",
                    path = File(metadataFile.parentFile, "output-metadata.json").relativeTo(dirs.projectRootDir).path,
                    content = if (metadataFile.exists()) metadataFile.readText() else "{}",
                    isDirectory = false
                )
            )
            entities.add(
                FileEntity(
                    id = "${project.id}_build_log",
                    projectId = project.id,
                    name = "build-log.txt",
                    path = "build/outputs/logs/build-log.txt",
                    content = if (logFile.exists()) logFile.readText() else "",
                    isDirectory = false
                )
            )
            entities.add(
                FileEntity(
                    id = "${project.id}_build_summary",
                    projectId = project.id,
                    name = "build-summary.json",
                    path = "build/reports/build-summary.json",
                    content = """{"status":"SUCCESS","buildType":"$buildType","targetSdk":${project.targetSdk},"durationSec":$totalTimeSec,"sha256":"$sha256","outputPath":"${artifact.filePath}"}""",
                    isDirectory = false
                )
            )
            dao.insertFiles(entities)
        } catch (_: Exception) {
        }
    }

    fun installApk(artifact: BuildArtifact, onLog: (String) -> Unit = {}) {
        val targetId = _buildState.value.projectId
        apkInstaller.installApk(artifact) { msg ->
            onLog(msg)
            if (targetId != null) {
                updateBuildStateForProject(targetId) { it.copy(logs = it.logs + msg) }
            } else {
                _buildState.value = _buildState.value.copy(logs = _buildState.value.logs + msg)
            }
        }
    }

    fun shareArtifact(artifact: BuildArtifact) {
        apkInstaller.shareArtifact(artifact)
    }

    fun cancelBuild() {
        val targetId = _buildState.value.projectId
        if (targetId != null) {
            updateBuildStateForProject(targetId) {
                it.copy(status = BuildStatus.FAILED, errorMessage = "Build cancelled by user.")
            }
        } else {
            _buildState.value = _buildState.value.copy(
                status = BuildStatus.FAILED,
                errorMessage = "Build cancelled by user."
            )
        }
    }

    fun dismissBuildStatus() {
        val targetId = _buildState.value.projectId
        if (targetId != null) {
            updateBuildStateForProject(targetId) { it.copy(status = BuildStatus.IDLE) }
        } else {
            _buildState.value = _buildState.value.copy(status = BuildStatus.IDLE)
        }
    }

    private fun isValidZipArchive(file: File): Boolean {
        if (!file.isFile || file.length() <= 22L) return false
        return runCatching {
            file.inputStream().use { input ->
                val header = ByteArray(4)
                input.read(header) == 4 &&
                    header[0] == 0x50.toByte() &&
                    header[1] == 0x4B.toByte() &&
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }
        }.getOrDefault(false)
    }
}
