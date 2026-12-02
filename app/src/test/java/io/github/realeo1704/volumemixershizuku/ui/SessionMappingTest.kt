package io.github.realeo1704.volumemixershizuku.ui

import io.github.realeo1704.volumemixershizuku.data.model.AudioOutputInfo
import io.github.realeo1704.volumemixershizuku.data.model.AudioSessionInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionMappingTest {

    @Test
    fun `groups sessions by uid and keeps playing flag`() {
        val sessions = listOf(
            session(uid = 10_100, sessionId = 1, playerId = 11, isPlaying = true, deviceId = 2),
            session(uid = 10_100, sessionId = 2, playerId = 12, isPlaying = false, deviceId = 2),
            session(uid = 10_200, sessionId = 3, playerId = 13, isPlaying = false, deviceId = 3),
        )
        val outputs = listOf(
            AudioOutputInfo(id = 2, type = 2, name = "Speaker"),
            AudioOutputInfo(id = 3, type = 8, name = "Bluetooth"),
        )

        val apps = mapSessionsToApps(sessions, outputs)

        assertEquals(2, apps.size)
        val first = apps.first()
        assertEquals(10_100, first.uid)
        assertEquals(2, first.sessionCount)
        assertTrue(first.isPlaying)
        assertEquals("Speaker", first.outputName)
        assertFalse(apps.last().isPlaying)
        assertEquals("Bluetooth", apps.last().outputName)
    }

    @Test
    fun `falls back to uid label when package is unknown`() {
        val sessions = listOf(
            session(uid = 10_500, sessionId = 4, playerId = 14, packageName = "uid:10500"),
        )

        val apps = mapSessionsToApps(sessions, emptyList())

        assertEquals(1, apps.size)
        assertEquals("UID 10500", apps[0].label)
        assertEquals("", apps[0].outputName)
    }

    private fun session(
        uid: Int,
        sessionId: Int,
        playerId: Int,
        isPlaying: Boolean = true,
        deviceId: Int = 2,
        packageName: String = "io.test.app",
    ) = AudioSessionInfo(
        uid = uid,
        pid = uid + sessionId,
        playerId = playerId,
        packageName = packageName,
        playerState = if (isPlaying) 2 else 3,
        deviceId = deviceId,
        deviceName = "",
        isPlaying = isPlaying,
        volumeControllable = true,
    )
}