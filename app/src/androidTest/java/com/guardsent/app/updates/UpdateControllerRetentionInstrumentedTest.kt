package com.guardsent.app.updates

import android.content.Context
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UpdateControllerRetentionInstrumentedTest {
    @Test
    fun controllerSurvivesNewProviderForSameStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = ViewModelStore()
        val owner = object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore = store
        }
        try {
            val first = ViewModelProvider(owner)[UpdateControllerHolder::class.java]
                .initialize(context)
            val second = ViewModelProvider(owner)[UpdateControllerHolder::class.java]
                .initialize(context)
            assertSame(first, second)
        } finally {
            store.clear()
        }
    }
}
