package com.mir2.android

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mir2.android.server.transport.LocalSocketHost
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivitySmokeTest {
    @Test
    fun settingsScreenLaunches() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                check(!activity.isFinishing)
            }
        }
    }

    @Test
    fun localSocketAcceptsAuthenticatedSameUidClient() {
        val host = LocalSocketHost()
        host.start()
        try {
            val client = host.connectClient()
            try {
                check(client.isConnected)
                check(!client.isClosed)
            } finally {
                client.close()
            }
        } finally {
            host.close()
        }
    }
}
