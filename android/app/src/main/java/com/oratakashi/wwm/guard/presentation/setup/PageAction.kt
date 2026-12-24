package com.oratakashi.wwm.guard.presentation.setup

/** What a button of the setup says and does. */
internal class PageAction(val label: Int, val enabled: Boolean = true, val run: () -> Unit)
