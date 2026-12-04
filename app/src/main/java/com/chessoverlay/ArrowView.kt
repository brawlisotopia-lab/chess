package com.chessoverlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Transparent overlay View that draws the best-move arrow over the chess board.
 */
class ArrowView(context: Context) : View(context) {

    private var currentMove: ChessMove? = null
    private var boardRect: Rect = Rect()
    private var isWhiteBottom: Boolean = true

    private val shaftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(215, 76, 175, 80) // Semi-transparent green
        strokeWidth = 18f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(235, 76, 175, 80)
        style = Paint.Style.FILL
    }

    fun showMove(move: ChessMove, boardRect: Rect, isWhiteBottom: Boolean) {
        this.currentMove = move
        this.boardRect = boardRect
        this.isWhiteBottom = isWhiteBottom
        invalidate()
    }

    fun clear() {
        this.currentMove = null
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val move = currentMove ?: return
        if (boardRect.width() <= 0 || boardRect.height() <= 0) return

        val (startX, startY) = squareCenter(move.from) ?: return
        val (endX, endY) = squareCenter(move.to) ?: return

        val angle = atan2((endY - startY).toDouble(), (endX - startX).toDouble())
        val headLength = (boardRect.width() / 8f) * 0.42f
        val headAngle = Math.toRadians(28.0)

        // Shorten shaft slightly so it meets the arrowhead cleanly
        val shaftEndX = endX - (headLength * 0.65f * cos(angle)).toFloat()
        val shaftEndY = endY - (headLength * 0.65f * sin(angle)).toFloat()
        canvas.drawLine(startX, startY, shaftEndX, shaftEndY, shaftPaint)

        // Draw arrowhead triangle
        val x1 = endX - (headLength * cos(angle - headAngle)).toFloat()
        val y1 = endY - (headLength * sin(angle - headAngle)).toFloat()
        val x2 = endX - (headLength * cos(angle + headAngle)).toFloat()
        val y2 = endY - (headLength * sin(angle + headAngle)).toFloat()

        val path = Path().apply {
            moveTo(endX, endY)
            lineTo(x1, y1)
            lineTo(x2, y2)
            close()
        }
        canvas.drawPath(path, headPaint)
    }

    private fun squareCenter(square: String): Pair<Float, Float>? {
        if (square.length < 2) return null
        val file = square[0] - 'a' // 0..7
        val rank = square[1] - '1' // 0..7
        if (file !in 0..7 || rank !in 0..7) return null

        val col = if (isWhiteBottom) file else 7 - file
        val row = if (isWhiteBottom) 7 - rank else rank

        val squareW = boardRect.width() / 8f
        val squareH = boardRect.height() / 8f

        val cx = boardRect.left + (col + 0.5f) * squareW
        val cy = boardRect.top + (row + 0.5f) * squareH
        return cx to cy
    }
}
