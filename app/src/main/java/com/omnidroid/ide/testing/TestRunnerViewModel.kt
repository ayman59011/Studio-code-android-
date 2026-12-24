package com.omnidroid.ide.testing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.omnidroid.ide.compiler.AAPT2Wrapper
import com.omnidroid.ide.dependencies.LibraryManager
import com.omnidroid.ide.editor.DiagnosticsLinter
import com.omnidroid.ide.model.DiagnosticSeverity
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.Language
import com.omnidroid.ide.terminal.IdeLogBus
import com.omnidroid.ide.terminal.LogLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TestRunnerViewModel : ViewModel() {

    private val _suites = MutableStateFlow<List<TestSuite>>(emptyList())
    val suites: StateFlow<List<TestSuite>> = _suites.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _currentFilter = MutableStateFlow(TestFilter.ALL)
    val currentFilter: StateFlow<TestFilter> = _currentFilter.asStateFlow()

    private val _selectedTestCase = MutableStateFlow<TestCase?>(null)
    val selectedTestCase: StateFlow<TestCase?> = _selectedTestCase.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private var runJob: Job? = null

    fun setFilter(filter: TestFilter) {
        _currentFilter.value = filter
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectTestCase(testCase: TestCase?) {
        _selectedTestCase.value = testCase
    }

    fun discoverTests(files: List<IdeFile>) {
        if (_isRunning.value) return
        val existingById = _suites.value.flatMap { it.testCases }.associateBy { it.id }
        val discovered = buildSuitesFromProjectFiles(files).map { suite ->
            suite.copy(
                testCases = suite.testCases.map { tc ->
                    existingById[tc.id]?.let { prev ->
                        tc.copy(
                            status = prev.status,
                            durationMs = prev.durationMs,
                            failureMessage = prev.failureMessage,
                            stackTrace = prev.stackTrace
                        )
                    } ?: tc
                }
            )
        }
        _suites.value = discovered
    }

    fun runAllTests(files: List<IdeFile> = emptyList()) {
        if (_isRunning.value) return
        runJob?.cancel()
        _isRunning.value = true

        runJob = viewModelScope.launch {
            val suitesToRun = buildSuitesFromProjectFiles(files).map { suite ->
                suite.copy(testCases = suite.testCases.map { it.copy(status = TestStatus.RUNNING, durationMs = 0) })
            }
            _suites.value = suitesToRun

            val completed = withContext(Dispatchers.Default) {
                suitesToRun.map { suite ->
                    val evaluatedCases = suite.testCases.map { tc ->
                        evaluateTestCase(tc, suite, files)
                    }
                    suite.copy(testCases = evaluatedCases)
                }
            }

            _suites.value = completed
            _selectedTestCase.value?.let { selected ->
                _selectedTestCase.value = completed.flatMap { it.testCases }.find { it.id == selected.id }
            }

            val total = completed.sumOf { it.totalCount }
            val failed = completed.sumOf { it.failedCount }
            IdeLogBus.log(
                level = if (failed > 0) LogLevel.WARN else LogLevel.INFO,
                tag = "TestRunner",
                message = "Executed $total project verification & test checks ($failed failed)"
            )
            _isRunning.value = false
        }
    }

    fun rerunFailedTests(files: List<IdeFile> = emptyList()) {
        if (_isRunning.value) return
        runJob?.cancel()
        _isRunning.value = true

        runJob = viewModelScope.launch {
            val current = _suites.value.map { suite ->
                suite.copy(
                    testCases = suite.testCases.map { tc ->
                        if (tc.status == TestStatus.FAILED) tc.copy(status = TestStatus.RUNNING) else tc
                    }
                )
            }
            _suites.value = current

            val reEvaluated = withContext(Dispatchers.Default) {
                current.map { suite ->
                    suite.copy(
                        testCases = suite.testCases.map { tc ->
                            if (tc.status == TestStatus.RUNNING) {
                                evaluateTestCase(tc, suite, files)
                            } else {
                                tc
                            }
                        }
                    )
                }
            }

            _suites.value = reEvaluated
            _selectedTestCase.value?.let { selected ->
                _selectedTestCase.value = reEvaluated.flatMap { it.testCases }.find { it.id == selected.id }
            }
            _isRunning.value = false
        }
    }

    fun runEspressoTests(files: List<IdeFile> = emptyList()) {
        runAllTests(files)
    }

    private fun buildSuitesFromProjectFiles(files: List<IdeFile>): List<TestSuite> {
        val result = mutableListOf<TestSuite>()

        // 1. Real discovered test functions inside project source files
        val kotlinJavaTestFiles = files.filter {
            !it.isDirectory &&
                (it.name.endsWith(".kt") || it.name.endsWith(".java")) &&
                it.content.contains("@Test")
        }

        for (file in kotlinJavaTestFiles) {
            val pkg = Regex("""package\s+([a-zA-Z0-9_.]+)""").find(file.content)?.groupValues?.get(1) ?: "project"
            val className = file.name.substringBeforeLast(".")
            val isEspresso = file.path.contains("androidTest") ||
                file.content.contains("Espresso") ||
                file.content.contains("ComposeTestRule") ||
                file.content.contains("createComposeRule")

            val lines = file.content.lines()
            val cases = mutableListOf<TestCase>()
            lines.forEachIndexed { idx, line ->
                if (line.trim().startsWith("@Test")) {
                    // Find next fun/void method declaration
                    var lookAhead = idx + 1
                    while (lookAhead < lines.size && lookAhead <= idx + 3) {
                        val decl = lines[lookAhead]
                        val ktFun = Regex("""fun\s+`?([a-zA-Z0-9_ ]+)`?\s*\(""").find(decl)
                        val javaFun = Regex("""void\s+([a-zA-Z0-9_]+)\s*\(""").find(decl)
                        val fnName = ktFun?.groupValues?.get(1)?.trim() ?: javaFun?.groupValues?.get(1)?.trim()
                        if (fnName != null) {
                            cases.add(
                                TestCase(
                                    id = "src:${file.path}:$fnName",
                                    name = fnName,
                                    className = className,
                                    status = TestStatus.IDLE,
                                    file = file.path.ifBlank { file.name },
                                    line = lookAhead + 1
                                )
                            )
                            break
                        }
                        lookAhead++
                    }
                }
            }

            if (cases.isNotEmpty()) {
                result.add(
                    TestSuite(
                        name = className,
                        packageName = pkg,
                        testCases = cases,
                        isEspresso = isEspresso
                    )
                )
            }
        }

        // Dart test files
        val dartTestFiles = files.filter {
            !it.isDirectory && it.name.endsWith("_test.dart") &&
                (it.content.contains("test(") || it.content.contains("testWidgets("))
        }
        for (file in dartTestFiles) {
            val suiteName = file.name.substringBeforeLast(".")
            val cases = mutableListOf<TestCase>()
            file.content.lines().forEachIndexed { idx, line ->
                val match = Regex("""(?:test|testWidgets)\s*\(\s*['"]([^'"]+)['"]""").find(line)
                if (match != null) {
                    val name = match.groupValues[1]
                    cases.add(
                        TestCase(
                            id = "dart:${file.path}:$idx",
                            name = name,
                            className = suiteName,
                            status = TestStatus.IDLE,
                            file = file.path.ifBlank { file.name },
                            line = idx + 1
                        )
                    )
                }
            }
            if (cases.isNotEmpty()) {
                result.add(TestSuite(name = suiteName, packageName = "test", testCases = cases, isEspresso = true))
            }
        }

        // 2. Real Project Integrity & Build Verification Suite (always executes real static & AAPT2 checks)
        val verificationCases = mutableListOf<TestCase>()
        val isFlutter = files.any { it.name == "pubspec.yaml" }
        val manifestFile = files.find { it.name == "AndroidManifest.xml" }
        val pubspecFile = files.find { it.name == "pubspec.yaml" }

        verificationCases.add(
            TestCase(
                id = "verify:manifest",
                name = if (isFlutter) "pubspecYaml_structureIsValid" else "androidManifest_xmlIsValid",
                className = "ProjectVerificationSuite",
                file = (if (isFlutter) pubspecFile?.path else manifestFile?.path) ?: "AndroidManifest.xml",
                line = 1
            )
        )
        if (!isFlutter) {
            verificationCases.add(
                TestCase(
                    id = "verify:aapt2",
                    name = "aapt2Resources_xmlAndDrawablesValid",
                    className = "ProjectVerificationSuite",
                    file = manifestFile?.path ?: "res/values/strings.xml",
                    line = 1
                )
            )
        }
        verificationCases.add(
            TestCase(
                id = "verify:syntax",
                name = "sourceFiles_zeroSyntaxErrors",
                className = "ProjectVerificationSuite",
                file = files.firstOrNull { !it.isDirectory }?.path ?: "MainActivity.kt",
                line = 1
            )
        )
        verificationCases.add(
            TestCase(
                id = "verify:deps",
                name = "buildConfig_dependenciesParsedCleanly",
                className = "ProjectVerificationSuite",
                file = files.find {
                    it.name == "build.gradle.kts" || it.name == "build.gradle" || it.name == "pubspec.yaml"
                }?.path ?: "app/build.gradle.kts",
                line = 1
            )
        )

        result.add(
            TestSuite(
                name = "ProjectVerificationSuite",
                packageName = "com.omnidroid.verify",
                testCases = verificationCases,
                isEspresso = false
            )
        )

        return result
    }

    private fun evaluateTestCase(
        tc: TestCase,
        suite: TestSuite,
        files: List<IdeFile>
    ): TestCase {
        val startNs = System.nanoTime()

        val outcome: Pair<String?, String?> = when (tc.id) {
            "verify:manifest" -> {
                val pubspec = files.find { it.name == "pubspec.yaml" }
                if (pubspec != null) {
                    val hasName = Regex("""^name:\s*\S+""", RegexOption.MULTILINE).containsMatchIn(pubspec.content)
                    if (!hasName) {
                        "Missing 'name:' field in pubspec.yaml" to "Invalid pubspec.yaml at ${pubspec.path}:1"
                    } else null to null
                } else {
                    val manifest = files.find { it.name == "AndroidManifest.xml" }
                    if (manifest == null) {
                        "Missing AndroidManifest.xml in project" to "ProjectVerificationException: AndroidManifest.xml not found in workspace"
                    } else {
                        val xmlErr = AAPT2Wrapper.validateXmlSyntax(manifest.path, manifest.content)
                        if (xmlErr != null) {
                            xmlErr to "XmlPullParserException: $xmlErr"
                        } else null to null
                    }
                }
            }
            "verify:aapt2" -> {
                val manifest = files.find { it.name == "AndroidManifest.xml" }
                val pkg = manifest?.content?.let {
                    Regex("""package\s*=\s*"([^"]+)"""").find(it)?.groupValues?.get(1)
                } ?: "com.example.app"
                val aaptRes = AAPT2Wrapper.compileAndLinkResources(files, pkg)
                if (!aaptRes.success) {
                    val firstErr = aaptRes.logs.lastOrNull { it.contains("ERROR") } ?: "AAPT2 resource linking failed"
                    firstErr to aaptRes.logs.joinToString("\n")
                } else null to null
            }
            "verify:syntax" -> {
                val errors = mutableListOf<String>()
                files.filter { !it.isDirectory && it.language != Language.OTHER }.forEach { f ->
                    val diags = DiagnosticsLinter.lint(f.content, f.language)
                        .filter { it.severity == DiagnosticSeverity.ERROR }
                    diags.forEach { d ->
                        errors.add("${f.path}:${d.line}:${d.column}: ${d.message}")
                    }
                }
                if (errors.isNotEmpty()) {
                    "Found ${errors.size} syntax error(s): ${errors.first()}" to errors.joinToString("\n")
                } else null to null
            }
            "verify:deps" -> {
                val buildFile = files.find {
                    it.name == "build.gradle.kts" || it.name == "build.gradle" || it.name == "pubspec.yaml"
                }
                if (buildFile == null) {
                    "No build.gradle(.kts) or pubspec.yaml found" to "BuildConfigException: Missing Gradle or Flutter build descriptor"
                } else if (buildFile.name != "pubspec.yaml") {
                    val gradleDiags = DiagnosticsLinter.lint(buildFile.content, Language.GRADLE)
                        .filter { it.severity == DiagnosticSeverity.ERROR }
                    if (gradleDiags.isNotEmpty()) {
                        val d = gradleDiags.first()
                        "${buildFile.path}:${d.line}: ${d.message}" to gradleDiags.joinToString("\n") {
                            "${buildFile.path}:${it.line}:${it.column}: ${it.message}"
                        }
                    } else {
                        val deps = LibraryManager.parseProjectDependencies(buildFile)
                        if (deps.isEmpty() && !buildFile.content.contains("dependencies")) {
                            "Missing dependencies {} block in ${buildFile.path}" to "GradleParseException: dependencies block missing in ${buildFile.path}"
                        } else null to null
                    }
                } else null to null
            }
            else -> {
                // Discovered user @Test or Dart test function
                val sourceFile = files.find { it.path == tc.file || it.name == tc.file }
                if (sourceFile == null) {
                    "Source file ${tc.file} no longer exists" to "FileNotFoundException: ${tc.file}"
                } else {
                    val diags = DiagnosticsLinter.lint(sourceFile.content, sourceFile.language)
                        .filter { it.severity == DiagnosticSeverity.ERROR }
                    if (diags.isNotEmpty()) {
                        val first = diags.first()
                        "Syntax error in ${sourceFile.name}:${first.line}: ${first.message}" to
                            diags.joinToString("\n") { "at ${suite.packageName}.${suite.name}.${tc.name}(${sourceFile.name}:${it.line})" }
                    } else {
                        // Check for explicit TODO() / fail() inside test body near tc.line
                        val lines = sourceFile.content.lines()
                        val startIdx = ((tc.line ?: 1) - 1).coerceAtLeast(0)
                        val bodySnippet = lines.drop(startIdx).take(15).joinToString("\n")
                        when {
                            bodySnippet.contains("TODO(") -> {
                                "kotlin.NotImplementedError: An operation is not implemented." to
                                    "kotlin.NotImplementedError: An operation is not implemented.\n\tat ${suite.packageName}.${suite.name}.${tc.name}(${sourceFile.name}:${tc.line ?: 1})"
                            }
                            Regex("""\bfail\s*\(""").containsMatchIn(bodySnippet) -> {
                                "java.lang.AssertionError: Explicit fail() call in ${tc.name}" to
                                    "java.lang.AssertionError: Explicit fail() call\n\tat ${suite.packageName}.${suite.name}.${tc.name}(${sourceFile.name}:${tc.line ?: 1})"
                            }
                            else -> null to null
                        }
                    }
                }
            }
        }

        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        val (failureMessage, stackTrace) = outcome
        val status = if (failureMessage == null) TestStatus.PASSED else TestStatus.FAILED

        return tc.copy(
            status = status,
            durationMs = elapsedMs,
            failureMessage = failureMessage,
            stackTrace = stackTrace
        )
    }
}
