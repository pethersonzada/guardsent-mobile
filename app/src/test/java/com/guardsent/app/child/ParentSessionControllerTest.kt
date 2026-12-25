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
