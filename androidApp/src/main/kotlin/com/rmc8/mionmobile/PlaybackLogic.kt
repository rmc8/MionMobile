package com.rmc8.mionmobile

internal fun resolveStartPositionMs(
    requestedSeekMs: Long?,
    savedPosMs: Long,
    introSkipMs: Long,
    episodeDurationMs: Long,
): Long = when {
    requestedSeekMs != null -> requestedSeekMs
    savedPosMs == 0L && introSkipMs > 0L && episodeDurationMs > introSkipMs -> introSkipMs
    else -> savedPosMs
}

internal fun outroSkipTargetMs(
    positionMs: Long,
    durationMs: Long,
    outroMs: Long,
    alreadySkipped: Boolean,
): Long? {
    if (alreadySkipped || outroMs <= 0L || durationMs <= outroMs) return null
    return if (positionMs >= durationMs - outroMs && positionMs < durationMs) durationMs else null
}

internal data class PlaybackTickOutcome(
    val saveProgress: Boolean,
    val listenedSecondsToRecord: Long?,
)

internal class PlaybackProgressTracker {
    private var ticks = 0
    private var listenedAccum = 0L

    fun onTick(isPlaying: Boolean): PlaybackTickOutcome {
        ticks++
        var saveProgress = false
        var record: Long? = null
        if (isPlaying) {
            listenedAccum += 1L
            if (ticks % 5 == 0) saveProgress = true
            if (listenedAccum >= 10L) {
                record = listenedAccum
                listenedAccum = 0L
            }
        }
        return PlaybackTickOutcome(saveProgress = saveProgress, listenedSecondsToRecord = record)
    }
}
