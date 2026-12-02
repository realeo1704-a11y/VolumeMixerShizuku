package io.github.realeo1704.volumemixershizuku.ui

import io.github.realeo1704.volumemixershizuku.data.model.AudioOutputInfo
import io.github.realeo1704.volumemixershizuku.data.model.AudioSessionInfo
import io.github.realeo1704.volumemixershizuku.data.model.RouteStatusInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionMappingTest {

    @Test
    fun `groups sessions by uid and keeps playing flag`() {
        val sessions =
            listOf(
                session(uid = 10_100, sessionId = 1, playerId = 11, isPlaying = true, deviceId = 2),
                session(
                    uid = 10_100, sessionId = 2, playerId = 12, isPlaying = false, deviceId = 2),
                session(
                    uid = 10_200, sessionId = 3, playerId = 13, isPlaying = false, deviceId = 3),
            )
        val outputs =
            listOf(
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
        val sessions =
            listOf(
                session(uid = 10_500, sessionId = 4, playerId = 14, packageName = "uid:10500"),
            )

        val apps = mapSessionsToApps(sessions, emptyList())

        assertEquals(1, apps.size)
        assertEquals("uid:10500", apps[0].packageName)
        assertEquals("", apps[0].outputName)
    }

    @Test
    fun `pinned app is listed first and keeps its route`() {
        val sessions =
            listOf(
                session(uid = 10_300, sessionId = 5, playerId = 15, isPlaying = true, deviceId = 2),
            )
        val outputs = listOf(AudioOutputInfo(id = 2, type = 2, name = "Speaker"))
        val route = route(uid = 10_400, packageName = "com.example.pinned", target = "Bluetooth")

        val apps = mapSessionsToApps(sessions, outputs, listOf(route))

        assertEquals(2, apps.size)
        assertEquals("com.example.pinned", apps[0].packageName)
        assertTrue(apps[0].route != null)
        assertFalse(apps[0].volumeControllable)
        assertEquals("Speaker", apps[1].outputName)
        assertEquals(null, apps[1].route)
    }

    @Test
    fun `skipped uids never become mixer rows`() {
        val sessions =
            listOf(
                session(uid = 2000, sessionId = 6, playerId = 16),
                session(uid = 10_600, sessionId = 7, playerId = 17),
            )

        val apps = mapSessionsToApps(sessions, emptyList(), skippedUids = setOf(0, 2000))

        assertEquals(1, apps.size)
        assertEquals(10_600, apps[0].uid)
    }

    private fun route(uid: Int, packageName: String, target: String) =
        RouteStatusInfo(
            uid = uid,
            packageName = packageName,
            label = packageName,
            state = RouteStatusInfo.STATE_PENDING_MEDIA,
            currentDeviceType = 2,
            currentDeviceName = "Speaker",
            targetDeviceType = 8,
            targetDeviceName = target,
            targetDeviceAddress = "AA:BB",
            needsRestart = true,
            note = "",
        )

    private fun session(
        uid: Int,
        sessionId: Int,
        playerId: Int,
        isPlaying: Boolean = true,
        deviceId: Int = 2,
        packageName: String = "io.test.app",
    ) =
        AudioSessionInfo(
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
