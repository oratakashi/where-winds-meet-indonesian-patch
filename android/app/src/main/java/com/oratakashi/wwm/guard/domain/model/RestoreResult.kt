package com.oratakashi.wwm.guard.domain.model

data class RestoreResult(val restored: List<String>, val failed: List<String>, val restartGame: Boolean)
