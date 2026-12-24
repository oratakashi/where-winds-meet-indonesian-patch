package com.oratakashi.wwm.guard.domain.model

/** An incident as the user knows it. */
data class ReportedIncident(val incident: Incident, val notice: Notice)
