package com.oratakashi.wwm.guard.data

import com.oratakashi.wwm.guard.data.daemon.wireJson
import com.oratakashi.wwm.guard.data.models.SnapshotDto
import com.oratakashi.wwm.guard.domain.models.AppRelease
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class AppReleaseDtoTest {
    private fun snapshot(releaseField: String) =
        """{"version":"1","game":"closed","files":[],"paused":false$releaseField}"""

    @Test
    fun olderDaemonsAndNullOffersHaveNoAppRelease() {
        for (field in listOf("", ",\"app_release\":null")) {
            assertNull(wireJson.decodeFromString<SnapshotDto>(snapshot(field)).toStatus().appRelease)
        }
    }

    @Test
    fun releaseUsesTheNumericCodeAndPreservesTheVersionText() {
        val field = ",\"app_release\":{\"version_code\":2147483647,\"version\":\"0.4.0-beta\",\"future\":true}"
        assertEquals(AppRelease(Int.MAX_VALUE, "0.4.0-beta"), wireJson.decodeFromString<SnapshotDto>(snapshot(field)).toStatus().appRelease)
    }

    @Test
    fun incompleteOrInvalidReleaseIsNotSilentlyAccepted() {
        for (release in listOf("{}", "{\"version_code\":4}", "{\"version\":\"0.4\"}", "{\"version_code\":2147483648,\"version\":\"0.4\"}")) {
            assertThrows(SerializationException::class.java) {
                wireJson.decodeFromString<SnapshotDto>(snapshot(",\"app_release\":$release"))
            }
        }
    }
}
