package dev.sujudcounter.detect

import kotlin.math.roundToInt

/**
 * Counts sujud from front-camera scene brightness while the phone lies flat, screen up,
 * under the worshipper's chest.
 *
 * Scene brightness is luma / (exposure ms * ISO/100), so it tracks the light reaching the
 * camera even while auto-exposure is adjusting (raw luma barely moves: auto-exposure
 * cancels the drop).
 *
 * Rules (tuned on the 2026-12-21 test session, see SujudDetectorTest):
 *  - Nothing counts until the phone has lain flat (gravity z > [flatGravityZ]) for [flatMs].
 *    Picking the phone up suspends detection and drops any half-finished sujud.
 *  - Baseline = 80th percentile of the last [baselineWindowMs] of brightness while "up",
 *    so it follows slow changes in room light.
 *  - Down: brightness below [downRatio] x baseline for at least [minDownMs].
 *  - Up: brightness back above [upRatio] x the baseline at the moment of going down,
 *    for at least [minUpMs]. One sujud is counted on each return to up.
 *  - Brightness is median-smoothed over the last [medianOf] frames.
 *
 * Thread-safe: gravity arrives on the main thread, camera frames on the camera executor.
 */
class SujudDetector(
    private val downRatio: Double = 0.30,
    private val upRatio: Double = 0.60,
    private val minDownMs: Long = 800,
    private val minUpMs: Long = 500,
    private val baselineWindowMs: Long = 15_000,
    private val flatMs: Long = 3_000,
    private val flatGravityZ: Float = 9.3f,
    private val medianOf: Int = 5,
    private val minBaselineSamples: Int = 15,
) {
    enum class State { NOT_FLAT, ARMING, UP, DOWN }

    var state = State.NOT_FLAT
        private set
    var sujudCount = 0
        private set
    val rakaatCount get() = sujudCount / 2

    /** Most recent baseline, for logging. */
    var baseline = 0.0
        private set

    private var flatSince = -1L
    private val recent = ArrayDeque<Double>()
    private val history = ArrayDeque<Pair<Long, Double>>()
    private var candidateSince = -1L
    private var downBaseline = 0.0

    /** Feed gravity z (m/s^2). Returns true if the state changed. */
    @Synchronized
    fun onGravity(tMs: Long, gravityZ: Float): Boolean {
        val before = state
        if (gravityZ > flatGravityZ) {
            if (flatSince < 0) flatSince = tMs
            if (state == State.NOT_FLAT && tMs - flatSince >= flatMs) state = State.ARMING
        } else {
            flatSince = -1
            enterNotFlat()
        }
        return state != before
    }

    /** Feed one camera frame's scene brightness. Returns true if the state changed. */
    @Synchronized
    fun onScene(tMs: Long, scene: Double): Boolean {
        if (scene < 0 || state == State.NOT_FLAT) return false
        val before = state

        recent.addLast(scene)
        if (recent.size > medianOf) recent.removeFirst()
        val s = median(recent)
        while (history.isNotEmpty() && history.first().first < tMs - baselineWindowMs) {
            history.removeFirst()
        }

        when (state) {
            State.ARMING, State.UP -> {
                history.addLast(tMs to s)
                if (history.size < minBaselineSamples) return false
                if (state == State.ARMING) state = State.UP
                baseline = percentile(history.map { it.second }, 0.8)
                if (s < downRatio * baseline) {
                    if (candidateSince < 0) candidateSince = tMs
                    if (tMs - candidateSince >= minDownMs) {
                        state = State.DOWN
                        downBaseline = baseline
                        candidateSince = -1
                    }
                } else {
                    candidateSince = -1
                }
            }
            State.DOWN -> {
                if (s > upRatio * downBaseline) {
                    if (candidateSince < 0) candidateSince = tMs
                    if (tMs - candidateSince >= minUpMs) {
                        sujudCount++
                        state = State.UP
                        candidateSince = -1
                    }
                } else {
                    candidateSince = -1
                }
            }
            State.NOT_FLAT -> Unit
        }
        return state != before
    }

    /** Stop detecting (e.g. app paused) without losing the count. */
    @Synchronized
    fun suspend() {
        flatSince = -1
        enterNotFlat()
    }

    @Synchronized
    fun resetCount() {
        sujudCount = 0
    }

    private fun enterNotFlat() {
        state = State.NOT_FLAT
        history.clear()
        recent.clear()
        candidateSince = -1
    }

    private fun median(values: Collection<Double>): Double {
        val sorted = values.sorted()
        val n = sorted.size
        return if (n % 2 == 1) sorted[n / 2] else (sorted[n / 2 - 1] + sorted[n / 2]) / 2
    }

    private fun percentile(values: List<Double>, p: Double): Double {
        val sorted = values.sorted()
        return sorted[((sorted.size - 1) * p).roundToInt()]
    }
}
