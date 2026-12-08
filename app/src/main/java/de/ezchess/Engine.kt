package de.ezchess

import android.content.Context
import android.util.Log
import java.io.File
import java.io.OutputStreamWriter
import kotlin.concurrent.thread

/** Analysis update from Stockfish. Score is from White's point of view. */
data class Analysis(val fen: String, val depth: Int, val pv: List<String>, val scoreText: String)

/** Runs the bundled Stockfish binary as a child process and talks UCI to it. */
class Engine(private val ctx: Context) {
    private var proc: Process? = null
    private var out: OutputStreamWriter? = null
    @Volatile private var searchesStarted = 0
    @Volatile private var bestmovesSeen = 0
    @Volatile private var currentFen = ""
    var listener: ((Analysis) -> Unit)? = null

    private fun binary(): File {
        val dir = File(ctx.applicationInfo.nativeLibraryDir)
        val dotprod = runCatching { File("/proc/cpuinfo").readText().contains("asimddp") }.getOrDefault(false)
        return File(dir, if (dotprod) "libstockfish_dotprod.so" else "libstockfish_armv8.so")
    }

    /** Copies the NNUE net out of the APK once (Stockfish needs a real file). */
    private fun netFile(): File {
        val name = ctx.assets.list("")!!.first { it.endsWith(".nnue") }
        val f = File(ctx.filesDir, name)
        if (!f.exists() || f.length() == 0L) {
            val tmp = File(ctx.filesDir, "$name.tmp")
            ctx.assets.open(name).use { i -> tmp.outputStream().use { o -> i.copyTo(o, 1 shl 20) } }
            tmp.renameTo(f)
        }
        return f
    }

    @Synchronized
    private fun ensureStarted() {
        if (proc?.isAlive == true) return
        val net = netFile()
        val p = ProcessBuilder(binary().absolutePath).directory(ctx.filesDir).redirectErrorStream(true).start()
        proc = p
        out = OutputStreamWriter(p.outputStream)
        searchesStarted = 0; bestmovesSeen = 0
        thread(name = "sf-reader", isDaemon = true) {
            p.inputStream.bufferedReader().forEachLine { onLine(it) }
            Log.w("ezchess", "stockfish exited")
        }
        val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)
        send("uci")
        send("setoption name EvalFile value ${net.absolutePath}")
        send("setoption name Threads value $threads")
        send("setoption name Hash value 64")
        send("isready")
    }

    @Synchronized
    private fun send(cmd: String) {
        val o = out ?: return
        try { o.write(cmd + "\n"); o.flush() } catch (e: Exception) { Log.w("ezchess", "send failed", e) }
    }

    /** Starts analysing [fen]; any previous search is stopped. */
    @Synchronized
    fun analyze(fen: String, newGame: Boolean, millis: Int = 4000) {
        ensureStarted()
        if (searchesStarted > bestmovesSeen) send("stop")
        if (newGame) send("ucinewgame")
        currentFen = fen
        send("position fen $fen")
        searchesStarted++
        send("go movetime $millis")
    }

    @Synchronized
    fun stop() { if (searchesStarted > bestmovesSeen) send("stop") }

    private fun onLine(line: String) {
        if (line.startsWith("bestmove")) { bestmovesSeen++; return }
        if (!line.startsWith("info") || !line.contains(" pv ")) return
        // only lines of the newest search
        if (bestmovesSeen != searchesStarted - 1) return
        val t = line.split(' ')
        val depth = t.getOrNull(t.indexOf("depth") + 1)?.toIntOrNull() ?: return
        if (t.contains("upperbound") || t.contains("lowerbound")) return
        val si = t.indexOf("score")
        val kind = t.getOrNull(si + 1); val v = t.getOrNull(si + 2)?.toIntOrNull() ?: return
        val pv = t.subList(t.indexOf("pv") + 1, t.size)
        val fen = currentFen
        val whiteToMove = fen.split(' ').getOrNull(1) == "w"
        val wv = if (whiteToMove) v else -v
        val score = if (kind == "mate") (if (wv > 0) "M$wv" else "-M${-wv}")
                    else "%+.2f".format(java.util.Locale.US, wv / 100.0)
        listener?.invoke(Analysis(fen, depth, pv, score))
    }

    fun shutdown() {
        send("quit")
        proc?.destroy()
        proc = null
    }
}
