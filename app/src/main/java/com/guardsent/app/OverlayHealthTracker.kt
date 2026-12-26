package com.guardsent.app

/**
 * Estado observável da tentativa de bloquear uma sessão.
 * Não concede acesso nem altera a máquina de autenticação.
 */
internal class OverlayHealthTracker(private val failureThreshold: Int = 3) {
    enum class Status { IDLE, PENDING, ACTIVE, DEGRADED }
    var status: Status = Status.IDLE
        private set
    var consecutiveFailures: Int = 0
        private set
    private var packageName: String? = null
    private var session: Long = -1

    fun begin(pkg: String, sessionId: Long) {
        if (packageName == pkg && session == sessionId) return
        packageName = pkg
        session = sessionId
        consecutiveFailures = 0
        status = Status.PENDING
    }

    fun attached(pkg: String, sessionId: Long) {
        if (!matches(pkg, sessionId)) return
        consecutiveFailures = 0
        status = Status.ACTIVE
    }

    fun attachmentFailed(pkg: String, sessionId: Long) {
        if (!matches(pkg, sessionId)) return
        consecutiveFailures++
        status = if (consecutiveFailures >= failureThreshold) Status.DEGRADED else Status.PENDING
    }

    fun detached(pkg: String, sessionId: Long) {
        if (!matches(pkg, sessionId)) return
        status = Status.PENDING
    }

    fun clear() {
        packageName = null
        session = -1
        consecutiveFailures = 0
        status = Status.IDLE
    }

    private fun matches(pkg: String, sessionId: Long) = packageName == pkg && session == sessionId
}
