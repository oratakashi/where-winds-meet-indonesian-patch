package com.oratakashi.wwm.guard.domain.repository

import com.oratakashi.wwm.guard.domain.models.ReportedIncident

interface GuardNotifier {
    fun show(report: ReportedIncident)

    /** The incident is moot, for example after the original files were put back. */
    fun withdraw(incident: Long)

    /** @param network the user has to allow this Wi-Fi network first */
    fun guardOff(network: Boolean)

    fun guardOn()
}
