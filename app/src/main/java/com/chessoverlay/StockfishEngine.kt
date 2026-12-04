package com.chessoverlay

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter

data class ChessMove(val from: String, val to: String, val promotion: String? = null)

/**
 * Runs Stockfish as an isolated child process in the app's sandbox via ProcessBuilder
 * and communicates over UCI (Universal Chess Interface).
 *
 * Manual step required:
 * Place the arm64-v8a Stockfish binary at:
 * `app/src/main/jniLibs/arm64-v8a/libstockfish.so`
 */
class StockfishEngine(private val context: Context) {

    private var process: Process? = null
    private var reader: BufferedReader? = null
    private var writer: BufferedWriter? = null

    suspend fun start(): Boolean = withContext(Dispatchers.IO) {
        if (process != null) return@withContext true

        val binaryFile = File(context.applicationInfo.nativeLibraryDir, "libstockfish.so")
        if (!binaryFile.exists()) {
            Log.e(TAG, "Stockfish binary not found at ${binaryFile.absolutePath}")
            return@withContext false
        }

        try {
            process = ProcessBuilder(binaryFile.absolutePath)
                .redirectErrorStream(true)
                .start()
            reader = BufferedReader(InputStreamReader(process!!.inputStream))
            writer = BufferedWriter(OutputStreamWriter(process!!.outputStream))

            sendCommand("uci")
            waitFor("uciok")
            sendCommand("isready")
            waitFor("readyok")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start Stockfish", e)
            stop()
            false
        }
    }

    suspend fun getBestMove(fen: String, depth: Int = 15): ChessMove? = withContext(Dispatchers.IO) {
        if (process == null && !start()) return@withContext null

        try {
            sendCommand("position fen $fen")
            sendCommand("go depth $depth")

            var line: String?
            while (reader?.readLine().also { line = it } != null) {
                val current = line ?: continue
                if (current.startsWith("bestmove ")) {
                    val moveToken = current.split(" ").getOrNull(1) ?: return@withContext null
                    if (moveToken == "(none)" || moveToken.length < 4) return@withContext null
                    val from = moveToken.substring(0, 2)
                    val to = moveToken.substring(2, 4)
                    val promo = if (moveToken.length > 4) moveToken.substring(4) else null
                    return@withContext ChessMove(from, to, promo)
                }
            }
            null
        } catch (e: Exception) {
            Log.e(TAG, "Error getting best move from Stockfish", e)
            null
        }
    }

    fun stop() {
        try {
            sendCommand("quit")
        } catch (_: Exception) {
        }
        try {
            reader?.close()
            writer?.close()
            process?.destroy()
        } catch (_: Exception) {
        }
        reader = null
        writer = null
        process = null
    }

    private fun sendCommand(cmd: String) {
        writer?.apply {
            write(cmd)
            newLine()
            flush()
        }
    }

    private fun waitFor(expectedPrefix: String) {
        var line: String?
        while (reader?.readLine().also { line = it } != null) {
            if (line?.startsWith(expectedPrefix) == true) break
        }
    }

    companion object {
        private const val TAG = "StockfishEngine"
    }
}
