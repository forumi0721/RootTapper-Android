package kr.stonecold.roottapper.root

import java.io.BufferedWriter
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter

class RootTapExecutor {
    @Volatile private var process: Process? = null
    private var writer: BufferedWriter? = null
    private var reader: BufferedReader? = null

    @Synchronized
    fun ensureStarted(): Boolean {
        if (process?.isAlive == true && writer != null) return true
        close()
        return try {
            val proc = ProcessBuilder("su").redirectErrorStream(true).start()
            process = proc
            writer = BufferedWriter(OutputStreamWriter(proc.outputStream))
            reader = BufferedReader(InputStreamReader(proc.inputStream))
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
                write("input tap $x $y; echo __ROOT_TAPPER_RESULT__\$?\n")
                flush()
            }
            var line: String?
            do {
                line = reader?.readLine() ?: return false
            } while (!line.startsWith("__ROOT_TAPPER_RESULT__"))
            line == "__ROOT_TAPPER_RESULT__0"
        } catch (_: Exception) {
            close()
            false
        }
    }

    fun close() {
        val proc = process
        process = null
        try {
            proc?.destroy()
        } catch (_: Exception) {
        }
    }
}
