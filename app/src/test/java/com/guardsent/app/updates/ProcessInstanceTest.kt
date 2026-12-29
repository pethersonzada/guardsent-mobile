package com.guardsent.app.updates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ProcessInstanceTest {
    @Test fun independentOwnersDoNotRecreateControllerOrDiscardItsState() {
        var created = 0
        val retained = ProcessInstance<MutableList<String>>()
        val first = retained.get { created++; mutableListOf() }
        first.add("download-em-andamento")
        val second = retained.get { created++; mutableListOf() }
        assertSame(first, second)
        assertEquals(listOf("download-em-andamento"), second)
        assertEquals(1, created)
    }
}
