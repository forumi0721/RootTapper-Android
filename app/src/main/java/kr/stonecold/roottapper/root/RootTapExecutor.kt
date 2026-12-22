package kr.stonecold.roottapper.root

import java.io.BufferedWriter
import java.io.OutputStreamWriter

class RootTapExecutor {
    private var process: Process? = null
    private var writer: BufferedWriter? = null

    @Synchronized
    fun ensureStarted(): Boolean {
        if (process?.isAlive == true && writer != null) return true
        close()
        return try {
            val proc = ProcessBuilder("su").redirectErrorStream(true).start()
            process = proc
            writer = BufferedWriter(OutputStreamWriter(proc.outputStream))
            true
        } catch (_: Exception) {
            close()
            false
        }
    }

    @Synchronized
    fun tap(x: Int, y: Int): Boolean {
        if (!ensureStarted()) return false
        return try {
            writer?.apply {
                write("input tap $x $y\n")
                flush()
            }
            true
        } catch (_: Exception) {
            close()
            false
        }
    }

    @Synchronized
    fun close() {
        try {
            writer?.apply {
                write("exit\n")
                flush()
                close()
            }
        } catch (_: Exception) {
        }
        writer = null
        try {
            process?.destroy()
        } catch (_: Exception) {
        }
        process = null
    }
}
