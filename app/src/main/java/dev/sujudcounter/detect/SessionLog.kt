package dev.sujudcounter.detect

import android.os.SystemClock
import android.util.Log
import java.io.BufferedWriter
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "SujudLog"

/** One CSV per session (<prefix>-<yyyyMMdd-HHmmss>.csv): t_ms (since session start),wall,source,v1..v4. Also mirrored to logcat. */
class SessionLog(dir: File, prefix: String = "session") {
    val file: File
    private val writer: BufferedWriter
    private val t0 = SystemClock.elapsedRealtime()
    private val wallFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    init {
        dir.mkdirs()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        file = File(dir, "$prefix-$stamp.csv")
        writer = file.bufferedWriter()
        writer.write("t_ms,wall,source,v1,v2,v3,v4\n")
    }

    fun log(source: String, vararg v: Any) = logAt(SystemClock.elapsedRealtime(), source, *v)

    /** [tMs] is on the elapsedRealtime clock, the same clock as SensorEvent.timestamp. */
    @Synchronized
    fun logAt(tMs: Long, source: String, vararg v: Any) {
        val cols = (v.map { it.toString() } + List(4) { "" }).take(4)
        val line = "${tMs - t0},${wallFmt.format(Date())},$source,${cols.joinToString(",")}"
        try {
            writer.write(line)
            writer.write("\n")
        } catch (_: java.io.IOException) {
            return
        }
        Log.i(TAG, line)
    }

    @Synchronized fun flush() = try { writer.flush() } catch (_: java.io.IOException) {}
    @Synchronized fun close() = try { writer.close() } catch (_: java.io.IOException) {}
}
