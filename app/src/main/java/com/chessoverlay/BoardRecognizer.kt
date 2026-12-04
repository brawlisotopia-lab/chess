package com.chessoverlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.util.Log
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/**
 * Recognizes a chess position from a screen Bitmap using OpenCV template matching.
 *
 * Manual step required:
 * Place 12 cropped piece templates (PNG) in `app/src/main/assets/templates/`:
 * wP.png, wN.png, wB.png, wR.png, wQ.png, wK.png,
 * bP.png, bN.png, bB.png, bR.png, bQ.png, bK.png
 */
class BoardRecognizer(private val context: Context) {

    private val templates = mutableMapOf<Char, Mat>()
    private var isOpenCvInitialized = false

    init {
        isOpenCvInitialized = OpenCVLoader.initLocal()
        if (!isOpenCvInitialized) {
            Log.e(TAG, "OpenCV initialization failed!")
        } else {
            loadTemplates()
        }
    }

    private fun loadTemplates() {
        val pieceMap = mapOf(
            'P' to "templates/wP.png",
            'N' to "templates/wN.png",
            'B' to "templates/wB.png",
            'R' to "templates/wR.png",
            'Q' to "templates/wQ.png",
            'K' to "templates/wK.png",
            'p' to "templates/bP.png",
            'n' to "templates/bN.png",
            'b' to "templates/bB.png",
            'r' to "templates/bR.png",
            'q' to "templates/bQ.png",
            'k' to "templates/bK.png"
        )

        for ((fenChar, assetPath) in pieceMap) {
            try {
                context.assets.open(assetPath).use { stream ->
                    val bmp = BitmapFactory.decodeStream(stream)
                    val mat = Mat()
                    Utils.bitmapToMat(bmp, mat)
                    Imgproc.cvtColor(mat, mat, Imgproc.COLOR_RGBA2GRAY)
                    templates[fenChar] = mat
                    bmp.recycle()
                }
            } catch (e: Exception) {
                // TODO: Add 12 piece PNG templates to app/src/main/assets/templates/
                Log.w(TAG, "Template not found: $assetPath (add PNGs to assets/templates/)")
            }
        }
    }

    /**
     * Converts the board region of [screenshot] into a FEN string.
     * In on-demand mode, the user taps the button on their turn, so side-to-move
     * is determined directly from [isWhiteBottom].
     */
    fun recognize(screenshot: Bitmap, boardRect: Rect, isWhiteBottom: Boolean): String? {
        if (!isOpenCvInitialized || templates.isEmpty()) {
            Log.e(TAG, "Cannot recognize: OpenCV ready=$isOpenCvInitialized, templates=${templates.size}")
            return null
        }

        val safeRect = Rect(
            boardRect.left.coerceIn(0, screenshot.width - 1),
            boardRect.top.coerceIn(0, screenshot.height - 1),
            boardRect.right.coerceIn(1, screenshot.width),
            boardRect.bottom.coerceIn(1, screenshot.height)
        )
        if (safeRect.width() <= 0 || safeRect.height() <= 0) return null

        val boardBitmap = Bitmap.createBitmap(
            screenshot,
            safeRect.left,
            safeRect.top,
            safeRect.width(),
            safeRect.height()
        )

        val boardMat = Mat()
        Utils.bitmapToMat(boardBitmap, boardMat)
        Imgproc.cvtColor(boardMat, boardMat, Imgproc.COLOR_RGBA2GRAY)
        boardBitmap.recycle()

        val squareWidth = boardMat.cols() / 8.0
        val squareHeight = boardMat.rows() / 8.0

        // Standard FEN order is rank 8 -> rank 1, file a -> file h
        val boardGrid = Array(8) { CharArray(8) { ' ' } }

        for (row in 0 until 8) {
            for (col in 0 until 8) {
                val x = (col * squareWidth).toInt()
                val y = (row * squareHeight).toInt()
                val w = squareWidth.toInt().coerceAtMost(boardMat.cols() - x)
                val h = squareHeight.toInt().coerceAtMost(boardMat.rows() - y)

                val squareMat = boardMat.submat(y, y + h, x, x + w)
                val piece = matchSquare(squareMat)
                squareMat.release()

                val fenRow = if (isWhiteBottom) row else 7 - row
                val fenCol = if (isWhiteBottom) col else 7 - col
                boardGrid[fenRow][fenCol] = piece
            }
        }
        boardMat.release()

        val fenPlacement = buildFenPlacement(boardGrid)
        val sideToMove = if (isWhiteBottom) "w" else "b"
        // Castling/en-passant/halfmove/fullmove are defaulted; Stockfish handles this cleanly
        return "$fenPlacement $sideToMove KQkq - 0 1"
    }

    private fun matchSquare(squareMat: Mat): Char {
        var bestChar = ' '
        var bestScore = MATCH_THRESHOLD

        for ((fenChar, template) in templates) {
            val resizedTemplate = if (template.cols() > squareMat.cols() || template.rows() > squareMat.rows()) {
                val dst = Mat()
                Imgproc.resize(
                    template,
                    dst,
                    Size(squareMat.cols() * 0.85, squareMat.rows() * 0.85)
                )
                dst
            } else {
                template
            }

            val resultCols = squareMat.cols() - resizedTemplate.cols() + 1
            val resultRows = squareMat.rows() - resizedTemplate.rows() + 1
            if (resultCols <= 0 || resultRows <= 0) {
                if (resizedTemplate !== template) resizedTemplate.release()
                continue
            }

            val result = Mat(resultRows, resultCols, org.opencv.core.CvType.CV_32FC1)
            Imgproc.matchTemplate(squareMat, resizedTemplate, result, Imgproc.TM_CCOEFF_NORMED)
            val mmr = Core.minMaxLoc(result)
            if (mmr.maxVal > bestScore) {
                bestScore = mmr.maxVal
                bestChar = fenChar
            }

            result.release()
            if (resizedTemplate !== template) resizedTemplate.release()
        }

        return bestChar
    }

    private fun buildFenPlacement(grid: Array<CharArray>): String {
        val sb = StringBuilder()
        for (r in 0 until 8) {
            var emptyCount = 0
            for (c in 0 until 8) {
                val ch = grid[r][c]
                if (ch == ' ') {
                    emptyCount++
                } else {
                    if (emptyCount > 0) {
                        sb.append(emptyCount)
                        emptyCount = 0
                    }
                    sb.append(ch)
                }
            }
            if (emptyCount > 0) sb.append(emptyCount)
            if (r < 7) sb.append('/')
        }
        return sb.toString()
    }

    companion object {
        private const val TAG = "BoardRecognizer"
        private const val MATCH_THRESHOLD = 0.72
    }
}
