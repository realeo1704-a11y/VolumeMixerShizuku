package io.github.realeo1704.volumemixershizuku.shizuku

sealed interface ShizukuStatus {
    data object Checking : ShizukuStatus

    data object NotInstalled : ShizukuStatus

    data object NotRunning : ShizukuStatus

    data class PermissionRequired(val wasDenied: Boolean = false) : ShizukuStatus

    data object Connecting : ShizukuStatus

    data class Connected(val uid: Int, val version: Int) : ShizukuStatus

    data class Error(val message: String) : ShizukuStatus
}
