package com.oratakashi.wwm.guard

import androidx.compose.animation.core.LinearEasing
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import com.oratakashi.wwm.guard.domain.models.DeviceReadiness
import com.oratakashi.wwm.guard.presentation.navigation.Navigator
import com.oratakashi.wwm.guard.presentation.navigation.Route
import com.oratakashi.wwm.guard.presentation.setup.SceneState
import com.oratakashi.wwm.guard.presentation.setup.SetupPage
import com.oratakashi.wwm.guard.presentation.setup.Spot
import com.oratakashi.wwm.guard.presentation.setup.part
import com.oratakashi.wwm.guard.theme.component.NavigationShape
import com.oratakashi.wwm.guard.theme.component.navigationShape
import org.junit.Assert.assertEquals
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
    fun theSetupStopsAtWhatIsMissing() {
        val none = DeviceReadiness()
        val ready = DeviceReadiness(true, true, true, 1, true)
        fun open(d: DeviceReadiness, current: Int = 0) = SetupPage.ADB[SetupPage.reachable(SetupPage.ADB, d, current) - 1]
        assertEquals(SetupPage.Notifications, open(none))
        assertEquals(SetupPage.Wifi, open(ready.copy(wifiNetwork = null)))
        assertEquals(SetupPage.Usb, open(ready.copy(usbDebugging = false)))
        assertEquals(SetupPage.Pair, open(ready))
        // Whatever goes missing, the user stays where they are.
        assertEquals(SetupPage.Pair, open(ready.copy(wifiNetwork = null), SetupPage.ADB.lastIndex))
    }

    @Test
    fun whatIsOnlyRecommendedHoldsUpNothing() {
        fun open(d: DeviceReadiness) = SetupPage.LOCAL[SetupPage.reachable(SetupPage.LOCAL, d, 0) - 1]
        assertEquals(SetupPage.Storage, open(DeviceReadiness(usageAccess = true, unrestricted = true)))
        assertEquals(SetupPage.Battery, open(DeviceReadiness(storage = true)))
    }

    @Test
    fun aLostPairingSkipsTheIntroduction() {
        val ready = DeviceReadiness(true, true, true, 1, true)
        assertEquals(0, SetupPage.start(SetupPage.ADB, ready, lost = false))
        assertEquals(SetupPage.Pair, SetupPage.ADB[SetupPage.start(SetupPage.ADB, ready, lost = true)])
        assertEquals(SetupPage.Wireless, SetupPage.ADB[SetupPage.start(SetupPage.ADB, ready.copy(wirelessDebugging = false), lost = true)])
        assertEquals(SetupPage.Storage, SetupPage.LOCAL[SetupPage.start(SetupPage.LOCAL, DeviceReadiness(), lost = true)])
    }

    @Test
    fun everyExamplePlaysToTheEnd() {
        fun play(page: SetupPage): List<Spot> {
            val scene = SceneState(page)
            return buildList {
                while (true) {
                    val hot = scene.hot ?: break
                    assertTrue(size < 20)
                    if (hot == Spot.Send) while (!scene.typeNext()) assertEquals(Spot.Send, scene.hot)
                    scene.tap()
                    add(hot)
                }
                if (page == SetupPage.Pair) assertEquals(SceneState.CODE, scene.typed)
            }
        }
        assertEquals(List(7) { Spot.Build }, play(SetupPage.Developer))
        assertEquals(listOf(Spot.Toggle, Spot.Allow), play(SetupPage.Usb))
        assertEquals(listOf(Spot.Toggle, Spot.Allow), play(SetupPage.Wireless))
        assertEquals(listOf(Spot.Wireless, Spot.Pair, Spot.Reply, Spot.Send), play(SetupPage.Pair))
        assertEquals(listOf(Spot.App, Spot.Toggle), play(SetupPage.Usage))
    }

    @Test
    fun withoutAnimationsThePictureShowsWhereToTap() {
        val pages = listOf(SetupPage.Developer, SetupPage.Usb, SetupPage.Wireless, SetupPage.Pair, SetupPage.Usage)
        assertEquals(
            listOf(Spot.Build, Spot.Toggle, Spot.Toggle, Spot.Reply, Spot.Toggle),
            pages.map { SceneState.still(it).hot },
        )
    }

    @Test
    fun aMovementStaysWithinItsTime() {
        assertEquals(0f, part(0f, 200, 100), 0.001f)
        assertEquals(1f, part(900f, 200, 100), 0.001f)
        assertEquals(0.5f, part(250f, 200, 100, LinearEasing), 0.001f)
    }
}
