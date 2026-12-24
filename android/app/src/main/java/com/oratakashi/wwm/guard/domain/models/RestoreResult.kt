package com.oratakashi.wwm.guard.domain.models

data class RestoreResult(val restored: List<String>, val failed: List<String>, val restartGame: Boolean)
