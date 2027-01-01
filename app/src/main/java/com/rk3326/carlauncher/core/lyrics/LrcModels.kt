package com.rk3326.carlauncher.core.lyrics

data class LrcLine(
    val timeMs: Long,
    val text: String,
)

data class LrcDocument(
    val lines: List<LrcLine>,
    val isSynced: Boolean,
    val source: String,
) {
    companion object {
        val EMPTY = LrcDocument(lines = emptyList(), isSynced = false, source = "none")
    }
}
