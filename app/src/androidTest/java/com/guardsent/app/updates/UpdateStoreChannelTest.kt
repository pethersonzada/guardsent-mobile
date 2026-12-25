package com.guardsent.app.updates

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UpdateStoreChannelTest {
    @Test
    fun experimentalChannelRemainsSelectedAcrossStoreInstances() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = UpdateStore(context)
        val previous = store.selection().channel
        try {
            store.setChannel(UpdateChannel.EXPERIMENTAL)
            assertEquals(UpdateChannel.EXPERIMENTAL, UpdateStore(context).selection().channel)
            assertEquals(UpdateChannel.EXPERIMENTAL, UpdateStore(context).selection().channel)
        } finally {
            store.setChannel(previous)
        }
    }

    @Test
    fun changingChannelInvalidatesPendingChecksEvenAfterSwitchingBack() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = UpdateStore(context)
        try {
            store.setChannel(UpdateChannel.STABLE)
            val pending = store.selection()
            assertTrue(store.save(null, pending))
            store.setChannel(UpdateChannel.EXPERIMENTAL)
            assertEquals(0L, store.lastCheckedAt())
            assertFalse(store.save(null, pending))
            assertEquals(UpdateChannel.EXPERIMENTAL, UpdateStore(context).selection().channel)
            store.setChannel(UpdateChannel.STABLE)
            assertFalse(store.save(null, pending))
            assertTrue(store.save(null, store.selection()))
        } finally {
            store.setChannel(UpdateChannel.STABLE)
        }
    }
}
