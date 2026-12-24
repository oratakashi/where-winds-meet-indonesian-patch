package com.oratakashi.wwm.guard

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import com.oratakashi.wwm.guard.domain.models.DeviceReadiness
import com.oratakashi.wwm.guard.presentation.navigation.Navigator
import com.oratakashi.wwm.guard.presentation.navigation.Route
import com.oratakashi.wwm.guard.presentation.setup.GuideState
import com.oratakashi.wwm.guard.presentation.setup.GuideStep
import com.oratakashi.wwm.guard.presentation.setup.Spot
import com.oratakashi.wwm.guard.theme.component.NavigationShape
import com.oratakashi.wwm.guard.theme.component.navigationShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PresentationTest {
    private val stacks = Navigator.PAGES.map { mutableListOf<NavKey>(it) }
    private val nav = Navigator(stacks, mutableIntStateOf(0))

    @Test
    fun everyPageKeepsItsPlace() {
        nav.open(Route.EventDetail(1))
        nav.open(Route.EventDetail(1))
        nav.select(Route.Settings)
        assertEquals(listOf(0, 2), nav.visible)
        nav.select(Route.Home)
        assertEquals(Route.EventDetail(1), nav.current)
        nav.select(Route.Home)
        assertEquals(Route.Home, nav.current)
    }

    @Test
    fun backLeadsHome() {
        nav.select(Route.History)
        nav.back()
        assertEquals(Route.Home, nav.current)
        assertEquals(listOf(0), nav.visible)
    }

    @Test
    fun aNotificationOpensItsEventAboveHome() {
        nav.open(Route.EventDetail(1))
        nav.select(Route.Settings)
        nav.openEvent(Route.EventDetail(2, closeGame = true))
        assertEquals(listOf(Route.Home, Route.EventDetail(2, true)), stacks[0])
        nav.back()
        assertEquals(Route.Home, nav.current)
    }

    @Test
    fun navigationFollowsTheWidth() {
        assertEquals(
            listOf(NavigationShape.BottomBar, NavigationShape.Rail, NavigationShape.Rail, NavigationShape.Pane),
            listOf(599.dp, 600.dp, 839.dp, 840.dp).map(::navigationShape),
        )
    }

    @Test
    fun theGuideStartsWhereTheUserIs() {
        val new = DeviceReadiness()
        val developer = new.copy(developerOptions = true)
        val ready = developer.copy(usbDebugging = true, wirelessDebugging = true)
        assertEquals(GuideStep.Developer, GuideStep.of(new, false))
        assertEquals(GuideStep.Debugging, GuideStep.of(developer.copy(usbDebugging = true), false))
        assertEquals(GuideStep.Code, GuideStep.of(ready, false))
        assertEquals(GuideStep.Reply, GuideStep.of(ready, true))
    }

    @Test
    fun theExamplePlaysToTheEnd() {
        val g = GuideState()
        val tapped = mutableListOf<Spot>()
        var turns = 0
        while (g.step != GuideStep.Done) {
            assertTrue(turns++ < 100)
            val hot = g.hot
            when {
                hot == null -> g.next()
                hot == Spot.Send && !g.typeNext() -> {}
                else -> {
                    g.tap(hot)
                    tapped += hot
                }
            }
        }
        val rest = listOf(Spot.Usb, Spot.AllowUsb, Spot.Wireless, Spot.AllowWireless, Spot.Pair, Spot.Reply, Spot.Send)
        assertEquals(List(7) { Spot.Build } + rest, tapped)
    }

    @Test
    fun theGuideForgivesMistakes() {
        val g = GuideState()
        g.tap(Spot.Send)
        assertEquals(0, g.taps)
        g.go(GuideStep.Reply)
        g.tap(Spot.Reply)
        g.type("12a34567")
        assertEquals("123456", g.typed)
        g.tap(Spot.Send)
        assertTrue(g.wrong)
        assertEquals(GuideStep.Reply, g.step)
        // The example takes over from a wrong code.
        while (!g.typeNext()) assertFalse(g.wrong)
        g.tap(Spot.Send)
        assertEquals(GuideStep.Done, g.step)
        g.back()
        assertEquals(GuideStep.Reply, g.step)
    }
}
