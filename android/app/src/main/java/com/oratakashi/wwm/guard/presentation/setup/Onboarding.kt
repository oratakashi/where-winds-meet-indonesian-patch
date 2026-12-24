package com.oratakashi.wwm.guard.presentation.setup

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.oratakashi.wwm.guard.R
import com.oratakashi.wwm.guard.domain.models.DeviceReadiness
import com.oratakashi.wwm.guard.theme.GuardTheme
import com.oratakashi.wwm.guard.theme.component.ButtonStyle
import com.oratakashi.wwm.guard.theme.component.FluentButton
import com.oratakashi.wwm.guard.theme.component.FluentHeading
import com.oratakashi.wwm.guard.theme.component.FluentInfoBar
import com.oratakashi.wwm.guard.theme.component.FluentPips
import com.oratakashi.wwm.guard.theme.component.FluentStatus
import com.oratakashi.wwm.guard.theme.component.FluentText
import com.oratakashi.wwm.guard.theme.component.Severity
import kotlinx.coroutines.launch

/** From here on the picture stands next to the text. */
private val Wide = 600.dp

/**
 * The setup, one step per page.
 *
 * @param lostText why the setup is back, when it is
 * @param hint what else to know on this device
 * @param action gets the step done
 * @param finish after the last page, if that is up to the user
 */
@Composable
internal fun Onboarding(
    pages: List<SetupPage>,
    state: SetupState,
    lostText: Int,
    hint: @Composable (SetupPage) -> Unit = {},
    finish: PageAction? = null,
    action: (SetupPage) -> PageAction,
) {
    val device = state.device
    var at by rememberSaveable { mutableIntStateOf(SetupPage.start(pages, device, state.lost)) }
    val pager = rememberPagerState(at) { SetupPage.reachable(pages, device, at) }
    val scope = rememberCoroutineScope()
    val body = remember { FocusRequester() }
    val buttons = remember { FocusRequester() }
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { at = it } }
    fun go(to: Int) {
        scope.launch { pager.animateScrollToPage(to) }
    }
    BackHandler(at > 0) { go(at - 1) }

    val blocking = SetupPage.blocking(pages, device)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= Wide
        Column {
            // The pages next to this one may exist already, and Tab would stop at the first of them.
            HorizontalPager(pager, Modifier.weight(1f).focusProperties { onEnter = { body.requestFocus() } }.focusGroup()) { i ->
                val page = pages[i]
                val focus = if (i == at) Modifier.focusRequester(body) else Modifier
                PageBody(wide, page, pages === SetupPage.LOCAL, active = pager.settledPage == i, focus.tabTo(buttons)) {
                    if (state.lost) FluentInfoBar(Severity.Warning, stringResource(lostText), null)
                    FluentHeading(stringResource(page.title))
                    FluentText(stringResource(if (pages === SetupPage.LOCAL) page.localText else page.text))
                    if (!page.informs && page.done(device)) {
                        Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                            FluentStatus(stringResource(R.string.setup_done), Severity.Success)
                        }
                    }
                    hint(page)
                }
            }
            // Next to the button it switches off, where it is seen without scrolling.
            if (blocking < at) {
                val missing = stringResource(pages[blocking].title)
                Box(Modifier.padding(horizontal = if (wide) 32.dp else 16.dp, vertical = 8.dp)) {
                    FluentInfoBar(Severity.Warning, stringResource(R.string.setup_missing, missing), null) {
                        FluentButton(stringResource(R.string.setup_go_there), ButtonStyle.Standard) { go(blocking) }
                    }
                }
            }
            val page = pages[at]
            val forward = when {
                at < pages.lastIndex -> PageAction(page.next(device), enabled = blocking > at) { go(at + 1) }
                else -> finish
            }
            val main = if (page.done(device)) forward else action(page)
            Footer(
                wide, at, pages.size, back = { go(at - 1) }, main,
                // What is only recommended can be left out.
                second = forward.takeIf { !page.required && !page.done(device) },
                Modifier.focusRequester(buttons).focusGroup(),
            )
        }
    }
}

private fun SetupPage.next(device: DeviceReadiness) = when {
    this == SetupPage.Welcome -> R.string.setup_begin
    this == SetupPage.Risk -> R.string.setup_understood
    done(device) -> R.string.setup_next
    else -> R.string.setup_skip
}

/** The Tab key goes on to [buttons]; the pager would turn the page to find something to focus. */
private fun Modifier.tabTo(buttons: FocusRequester) = focusProperties {
    onExit = {
        if (requestedFocusDirection == FocusDirection.Next || requestedFocusDirection == FocusDirection.Previous) buttons.requestFocus()
    }
}.focusGroup()

/** Picture and text, below or next to each other. Scrolls when the font is large or the screen small. */
@Composable
private fun PageBody(
    wide: Boolean,
    page: SetupPage,
    local: Boolean,
    active: Boolean,
    modifier: Modifier,
    text: @Composable () -> Unit,
) = BoxWithConstraints(modifier.fillMaxSize()) {
    val full = maxHeight
    val words = @Composable {
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) { text() }
    }
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (wide) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = full).padding(32.dp),
                horizontalArrangement = Arrangement.spacedBy(32.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { Illustration(page, local, active) }
                Box(Modifier.weight(1f)) { words() }
            }
        } else {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                // In a split screen the picture alone would fill the page.
                val short = full < 360.dp
                if (short) words()
                Illustration(page, local, active)
                if (!short) words()
            }
        }
    }
}

/** Stays where it is while the pages move. */
@Composable
private fun Footer(
    wide: Boolean,
    at: Int,
    count: Int,
    back: () -> Unit,
    main: PageAction?,
    second: PageAction?,
    modifier: Modifier,
) = Column(modifier) {
    val pips = @Composable { FluentPips(count, at, stringResource(R.string.setup_step, at + 1, count)) }
    Box(Modifier.fillMaxWidth().height(1.dp).background(GuardTheme.colors.border))
    if (!wide) Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) { pips() }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = if (wide) 32.dp else 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Both sides as wide as each other, which keeps the pips in the middle.
        Box(if (wide) Modifier.weight(1f) else Modifier) {
            if (at > 0) FluentButton(stringResource(R.string.back), ButtonStyle.Standard, onClick = back)
        }
        if (wide) pips()
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            second?.let { FluentButton(stringResource(it.label), ButtonStyle.Standard, it.enabled, onClick = it.run) }
            main?.let { FluentButton(stringResource(it.label), enabled = it.enabled, onClick = it.run) }
        }
    }
}
