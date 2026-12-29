package com.guardsent.app.child

import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParentSessionControllerTest {
    private class SessionMemory : ChildSessionStorage {
        var value: String? = null
        override fun read() = value
        override fun write(encoded: String?): Boolean { value = encoded; return true }
    }
    private class PinMemory : ParentPinStorage {
        var value: String? = null
        override fun read() = value
        override fun write(encoded: String): Boolean { value = encoded; return true }
    }

    private val minute = ChildSessionEngine.MINUTE_MILLIS
    private var now = ChildClock(1000L, 2_000_000L, 1)
    private fun controller(): ParentSessionController {
        val pins = ParentPinRepository(PinMemory(), ParentPinCrypto(
            PinSealer { bytes, _ -> MessageDigest.getInstance("SHA-256").digest(bytes) },
            iterations = 1_000
        ))
        assertEquals(ParentPinResult.Accepted, pins.configure("123456".toCharArray()))
        return ParentSessionController(ChildSessionRepository(SessionMemory()), pins, { now }, { true })
    }
    private fun ChildSessionResult.session() = (this as ChildSessionResult.Running).session

    @Test fun wrongPinCannotStartSessionAndCorrectPinCan() {
        val controller = controller()
        val denied = controller.start("111111".toCharArray(), ChildTimeMode.CONTINUOUS, setOf("app.a"), 120)
        assertTrue(denied is ParentSessionActionResult.Authentication)
        assertEquals(ChildSessionResult.Idle, controller.read())
        val accepted = controller.start("123456".toCharArray(), ChildTimeMode.CONTINUOUS, setOf("app.a"), 120)
        assertTrue(accepted is ParentSessionActionResult.Session)
        assertEquals(120 * minute, controller.read().session().remainingMillis)
    }

    @Test fun unlimitedSessionRequiresAuthenticationToStartAndEnd() {
        val controller = controller()
        assertTrue(controller.start("111111".toCharArray(), ChildTimeMode.CONTINUOUS, setOf("app.a"), null)
            is ParentSessionActionResult.Authentication)
        assertEquals(ChildSessionResult.Idle, controller.read())
        val started = controller.start("123456".toCharArray(), ChildTimeMode.CONTINUOUS, setOf("app.a"), null)
        val session = (started as ParentSessionActionResult.Session).result.session()
        assertTrue(session.unlimited)
        assertTrue(controller.end(session.ticket, "111111".toCharArray()) is ParentSessionActionResult.Authentication)
        assertTrue(controller.read().session().unlimited)
        assertEquals(ParentSessionActionResult.Session(ChildSessionResult.InvalidRequest),
            controller.extend(session.ticket, 5, "123456".toCharArray()))
        assertEquals(ParentSessionActionResult.Session(ChildSessionResult.Idle),
            controller.end(session.ticket, "123456".toCharArray()))
    }

    @Test fun startRechecksEligibilityAfterAuthenticationBeforePersisting() {
        val controller = controller()
        var checks = 0
        val rejected = controller.start("111111".toCharArray(), ChildTimeMode.CONTINUOUS, setOf("app.a"), 30) {
            checks++; true
        }
        assertTrue(rejected is ParentSessionActionResult.Authentication)
        assertEquals(0, checks)
        val stale = controller.start("123456".toCharArray(), ChildTimeMode.CONTINUOUS, setOf("app.a"), 30) {
            checks++; false
        }
        assertEquals(ParentSessionActionResult.Session(ChildSessionResult.InvalidRequest), stale)
        assertEquals(1, checks)
        assertEquals(ChildSessionResult.Idle, controller.read())
    }

    @Test fun changingAllowedAppsRequiresPinAndInvalidatesOldTicket() {
        val controller = controller()
        controller.start("123456".toCharArray(), ChildTimeMode.CONTINUOUS, setOf("app.a"), 5)
        val ticket = controller.read().session().ticket
        assertTrue(controller.updateAllowed(ticket, "111111".toCharArray(), setOf("app.b"))
            is ParentSessionActionResult.Authentication)
        assertEquals(setOf("app.a"), controller.read().session().allowedPackages)
        now = now.copy(elapsedMillis = now.elapsedMillis + 2 * minute, wallMillis = now.wallMillis + 2 * minute)
        val changed = controller.updateAllowed(ticket, "123456".toCharArray(), setOf("app.b"))
        val updated = (changed as ParentSessionActionResult.Session).result.session()
        assertEquals(setOf("app.b"), updated.allowedPackages)
        assertEquals(3 * minute, updated.remainingMillis)
        assertEquals(ticket.revision + 1, updated.revision)
        assertEquals(ParentSessionActionResult.Session(ChildSessionResult.Conflict),
            controller.updateAllowed(ticket, "123456".toCharArray(), setOf("app.c")))
    }

    @Test fun changingAppsAfterExpiryDoesNotRestoreAccess() {
        val controller = controller()
        controller.start("123456".toCharArray(), ChildTimeMode.CONTINUOUS, setOf("app.a"), 1)
        val ticket = controller.read().session().ticket
        now = now.copy(elapsedMillis = now.elapsedMillis + 2 * minute, wallMillis = now.wallMillis + 2 * minute)
        val changed = controller.updateAllowed(ticket, "123456".toCharArray(), setOf("app.b"))
        assertEquals(ParentSessionActionResult.Session(ChildSessionResult.InvalidRequest), changed)
        val updated = controller.checkpoint().session()
        assertTrue(updated.expired)
        assertEquals(setOf("app.a"), updated.allowedPackages)
        assertEquals(setOf("app.a", "app.b"), childRestrictedPackages(ChildSessionResult.Running(updated), setOf("app.a", "app.b")))
    }

    @Test fun homeChangeRequiresParentalPinAndCurrentSessionWithoutEndingIt() {
        val controller = controller()
        controller.start("123456".toCharArray(), ChildTimeMode.CONTINUOUS, setOf("app.a"), 30)
        val original = controller.read().session()
        assertTrue(controller.authorizeHomeChange(original.ticket, "111111".toCharArray()) is ParentPinResult.Rejected)
        assertEquals(ParentPinResult.Unavailable,
            controller.authorizeHomeChange(original.ticket.copy(revision = 99), "123456".toCharArray()))
        assertEquals(ParentPinResult.Accepted, controller.authorizeHomeChange(original.ticket, "123456".toCharArray()))
        assertEquals(original, controller.read().session())
    }

    @Test fun changingAppsInUnlimitedSessionKeepsSessionUnlimited() {
        val controller = controller()
        controller.start("123456".toCharArray(), ChildTimeMode.ACTIVE_USE, setOf("app.a"), null)
        val initial = controller.read().session()
        val changed = controller.updateAllowed(initial.ticket, "123456".toCharArray(), setOf("app.b"))
        val updated = (changed as ParentSessionActionResult.Session).result.session()
        assertTrue(updated.unlimited)
        assertEquals(initial.id, updated.id)
        assertEquals(initial.revision + 1, updated.revision)
        assertEquals(0L, updated.remainingMillis)
        assertEquals(setOf("app.b"), updated.allowedPackages)
    }

    @Test fun changingAppsRechecksEligibilityAfterPin() {
        val controller = controller()
        controller.start("123456".toCharArray(), ChildTimeMode.CONTINUOUS, setOf("app.a"), null)
        val ticket = controller.read().session().ticket
        val result = controller.updateAllowed(ticket, "123456".toCharArray(), setOf("app.b")) { false }
        assertEquals(ParentSessionActionResult.Session(ChildSessionResult.InvalidRequest), result)
        assertEquals(setOf("app.a"), controller.read().session().allowedPackages)
        assertTrue(controller.read().session().unlimited)
    }

    @Test fun expiryDoesNotEndSessionAndOnlyParentCanExtendOrEnd() {
        val controller = controller()
        controller.start("123456".toCharArray(), ChildTimeMode.CONTINUOUS, emptySet(), 5)
        val ticket = controller.read().session().ticket
        now = now.copy(elapsedMillis = now.elapsedMillis + 5 * minute, wallMillis = now.wallMillis + 5 * minute)
        assertTrue(controller.checkpoint().session().expired)
        assertTrue(controller.extend(ticket, 15, "111111".toCharArray()) is ParentSessionActionResult.Authentication)
        assertTrue(controller.end(ticket, "111111".toCharArray()) is ParentSessionActionResult.Authentication)
        assertTrue(controller.read().session().expired)
        controller.extend(ticket, 15, "123456".toCharArray())
        val updated = controller.read().session()
        assertEquals(15 * minute, updated.remainingMillis)
        assertEquals(ParentSessionActionResult.Session(ChildSessionResult.Conflict), controller.end(ticket, "123456".toCharArray()))
        assertEquals(ParentSessionActionResult.Session(ChildSessionResult.Idle), controller.end(updated.ticket, "123456".toCharArray()))
    }

    @Test fun recoveryDoesNotEndOrExtendExpiredSessionAndNewPinRequiresSeparateAction() {
        val pins = ParentPinRepository(PinMemory(), ParentPinCrypto(
            PinSealer { bytes, _ -> MessageDigest.getInstance("SHA-256").digest(bytes) },
            iterations = 1_000
        ))
        val code = "0123456789ABCDEFFEDCBA9876543210"
        assertEquals(ParentPinResult.Accepted, pins.configure("123456".toCharArray()))
        assertEquals(ParentPinResult.Accepted, pins.setRecovery("123456".toCharArray(), code.toCharArray(), now))
        val controller = ParentSessionController(ChildSessionRepository(SessionMemory()), pins, { now }, { true })
        controller.start("123456".toCharArray(), ChildTimeMode.CONTINUOUS, setOf("app.a"), 1)
        now = now.copy(elapsedMillis = now.elapsedMillis + minute, wallMillis = now.wallMillis + minute)
        val expired = controller.checkpoint().session()
        assertTrue(expired.expired)
        assertEquals(ParentPinResult.Accepted, pins.recover(code.toCharArray(), "654321".toCharArray(), now))
        assertEquals(expired, controller.read().session())
        assertTrue(controller.end(expired.ticket, "123456".toCharArray()) is ParentSessionActionResult.Authentication)
        assertEquals(ParentSessionActionResult.Session(ChildSessionResult.Idle), controller.end(expired.ticket, "654321".toCharArray()))
    }

}
