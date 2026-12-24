package com.oratakashi.wwm.guard.data

import com.oratakashi.wwm.guard.data.settings.PreferencesStore
import com.oratakashi.wwm.guard.domain.models.Change
import com.oratakashi.wwm.guard.domain.models.LastSeen
import com.oratakashi.wwm.guard.domain.models.Notice
import com.oratakashi.wwm.guard.domain.models.ReportedIncident
import com.oratakashi.wwm.guard.incident
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PreferencesStoreTest {
    @Test
    fun everythingComesBackAsItWas() = runBlocking {
        val store = memoryStore()
        val p = PreferencesStore(store)
        assertNull(p.lastSeen.first())
        assertEquals(emptyList<ReportedIncident>(), p.incidents.first())
        val all = Change.entries.mapIndexed { i, c -> ReportedIncident(incident(i.toLong(), 1, c), Notice.of(c, null)) }
        p.setIncidents(all)
        p.setLastSeen(LastSeen(5, true))
        p.setAutoConnect(true)
        p.setRefusedNetwork(7)
        val again = PreferencesStore(store)
        assertEquals(7L, again.refusedNetwork.first())
        p.setRefusedNetwork(null)
        assertNull(again.refusedNetwork.first())
        assertEquals(all, again.incidents.first())
        assertEquals(LastSeen(5, true), again.lastSeen.first())
        assertEquals(listOf(true, false, false), listOf(again.autoConnect, again.offReported, again.debuggingIsOurs).map { it.first() })
    }

    @Test
    fun aRefusedKeyIsNotTheSameAsAFreshApp() = runBlocking {
        val s = sessionStore()
        assertEquals(false to false, s.paired.first() to s.lost.first())
        s.setPaired(true)
        s.setPaired(false)
        assertEquals(false to true, s.paired.first() to s.lost.first())
        s.clear()
        assertEquals(false, s.lost.first())
    }
}
