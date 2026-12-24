package com.oratakashi.wwm.guard.domain.repository

import com.oratakashi.wwm.guard.domain.model.ReportedIncident

interface GuardNotifier {
    fun show(report: ReportedIncident)

    /** @param network the user has to allow this Wi-Fi network first */
    fun guardOff(network: Boolean)

    fun guardOn()
}
