package com.guardsent.app.child

internal sealed interface ParentSessionActionResult {
    data class Authentication(val result: ParentPinResult) : ParentSessionActionResult
    data class Session(val result: ChildSessionResult) : ParentSessionActionResult
}

/**
 * Joins parental credential and session mutations. UI callers must use this
 * controller rather than invoking the session repository's mutation methods.
 * Authentication is scoped to one action; it never creates a global unlocked flag.
 * Invoke on a worker dispatcher because PIN verification is intentionally expensive.
 */
internal class ParentSessionController(
    private val sessions: ChildSessionRepository,
    private val pins: ParentPinRepository,
    private val clock: () -> ChildClock,
    private val interactiveUnlocked: () -> Boolean
) {
    fun read(): ChildSessionResult = sessions.read()

    fun checkpoint(): ChildSessionResult = sessions.checkpoint(clock(), interactiveUnlocked())

    @Synchronized fun start(
        pin: CharArray, mode: ChildTimeMode, allowed: Set<String>, minutes: Int?,
        stillAllowed: () -> Boolean = { true }
    ): ParentSessionActionResult {
        try {
            if ((minutes != null && minutes !in 1..ChildSessionEngine.MAX_DURATION_MINUTES) || !ChildSessionEngine.validPackages(allowed)) {
                return ParentSessionActionResult.Session(ChildSessionResult.InvalidRequest)
            }
            val state = sessions.read()
            if (state != ChildSessionResult.Idle) return ParentSessionActionResult.Session(
                if (state is ChildSessionResult.Running) ChildSessionResult.Conflict else state)
            // Freeze the caller's selection before the asynchronous UI can edit it.
            val selection = allowed.toSet()
            val auth = pins.verify(pin, clock())
            if (auth != ParentPinResult.Accepted) return ParentSessionActionResult.Authentication(auth)
            if (!stillAllowed()) return ParentSessionActionResult.Session(ChildSessionResult.InvalidRequest)
            return ParentSessionActionResult.Session(sessions.start(mode, selection, minutes, clock(), interactiveUnlocked()))
        } finally { pin.fill('\u0000') }
    }

    @Synchronized fun extend(ticket: ChildSessionTicket, minutes: Int, pin: CharArray): ParentSessionActionResult {
        try {
            if (minutes !in ChildSessionEngine.extensionMinutes) {
                return ParentSessionActionResult.Session(ChildSessionResult.InvalidRequest)
            }
            val before = validateTicket(ticket)
            if (before != null) return ParentSessionActionResult.Session(before)
            val auth = pins.verify(pin, clock())
            if (auth != ParentPinResult.Accepted) return ParentSessionActionResult.Authentication(auth)
            return ParentSessionActionResult.Session(sessions.extend(ticket, minutes, clock(), interactiveUnlocked()))
        } finally { pin.fill('\u0000') }
    }

    @Synchronized fun end(ticket: ChildSessionTicket, pin: CharArray): ParentSessionActionResult {
        try {
            val before = validateTicket(ticket)
            if (before != null) return ParentSessionActionResult.Session(before)
            val auth = pins.verify(pin, clock())
            if (auth != ParentPinResult.Accepted) return ParentSessionActionResult.Authentication(auth)
            return ParentSessionActionResult.Session(sessions.end(ticket))
        } finally { pin.fill('\u0000') }
    }

    @Synchronized fun updateAllowed(
        ticket: ChildSessionTicket, pin: CharArray, allowed: Set<String>, stillAllowed: () -> Boolean = { true }
    ): ParentSessionActionResult {
        try {
            if (allowed.isEmpty() || !ChildSessionEngine.validPackages(allowed))
                return ParentSessionActionResult.Session(ChildSessionResult.InvalidRequest)
            val before = validateTicket(ticket)
            if (before != null) return ParentSessionActionResult.Session(before)
            val selection = allowed.toSet()
            val auth = pins.verify(pin, clock())
            if (auth != ParentPinResult.Accepted) return ParentSessionActionResult.Authentication(auth)
            if (!stillAllowed()) return ParentSessionActionResult.Session(ChildSessionResult.InvalidRequest)
            return ParentSessionActionResult.Session(sessions.updateAllowed(ticket, selection, clock(), interactiveUnlocked()))
        } finally { pin.fill('\u0000') }
    }

    /** One-time authorization for system HOME settings, without ending the session. */
    @Synchronized fun authorizeHomeChange(ticket: ChildSessionTicket, pin: CharArray): ParentPinResult {
        try {
            if (validateTicket(ticket) != null) return ParentPinResult.Unavailable
            val result = pins.verify(pin, clock())
            if (result != ParentPinResult.Accepted) return result
            return if (validateTicket(ticket) == null) ParentPinResult.Accepted else ParentPinResult.Unavailable
        } finally { pin.fill('\u0000') }
    }

    @Synchronized fun completeBiometric(
        gate: ParentBiometricGate,
        request: ParentBiometricRequest,
        returnedCipher: javax.crypto.Cipher?
    ): ParentSessionActionResult {
        val action = request.action
        val before = validateTicket(action.ticket)
        if (before != null) {
            gate.cancel(request)
            return ParentSessionActionResult.Session(before)
        }
        if (!gate.consume(request, returnedCipher, pins.biometricId(), clock().elapsedMillis)) {
            return ParentSessionActionResult.Authentication(ParentPinResult.Unavailable)
        }
        return ParentSessionActionResult.Session(when (action) {
            is ParentBiometricAction.End -> sessions.end(action.ticket)
            is ParentBiometricAction.Extend -> sessions.extend(action.ticket, action.minutes, clock(), interactiveUnlocked())
        })
    }

    private fun validateTicket(ticket: ChildSessionTicket): ChildSessionResult? {
        val state = sessions.read()
        return when {
            state is ChildSessionResult.Running ->
                if (ChildSessionEngine.matches(state.session, ticket)) null else ChildSessionResult.Conflict
            state == ChildSessionResult.Idle -> ChildSessionResult.Conflict
            else -> state
        }
    }
}
