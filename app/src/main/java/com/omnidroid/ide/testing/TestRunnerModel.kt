package com.omnidroid.ide.testing

enum class TestStatus {
    IDLE,
    RUNNING,
    PASSED,
    FAILED,
    SKIPPED
}

data class TestCase(
    val id: String,
    val name: String,
    val className: String,
    val durationMs: Long = 0,
    val status: TestStatus = TestStatus.IDLE,
    val failureMessage: String? = null,
    val stackTrace: String? = null,
    val file: String? = null,
    val line: Int? = null
)

data class TestSuite(
    val name: String,
    val packageName: String,
    val testCases: List<TestCase>,
    val isEspresso: Boolean = false
) {
    val totalCount: Int get() = testCases.size
    val passedCount: Int get() = testCases.count { it.status == TestStatus.PASSED }
    val failedCount: Int get() = testCases.count { it.status == TestStatus.FAILED }
    val skippedCount: Int get() = testCases.count { it.status == TestStatus.SKIPPED }
    val totalDurationMs: Long get() = testCases.sumOf { it.durationMs }
}

enum class TestFilter {
    ALL,
    FAILED_ONLY,
    PASSED_ONLY
}
