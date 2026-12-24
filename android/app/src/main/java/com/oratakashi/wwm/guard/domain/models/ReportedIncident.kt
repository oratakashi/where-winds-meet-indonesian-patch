package com.oratakashi.wwm.guard.domain.models

/** An incident as the user knows it. */
data class ReportedIncident(val incident: Incident, val notice: Notice)
