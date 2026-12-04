package com.chessoverlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs

/**
 * Interactive View for calibrating the 8x8 chess board bounding box.
 * Users can drag the center to move the box or drag near any edge/corner to resize.
 */
class CalibrationView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var boardRect: Rect = Rect(100, 400, 980, 1280)
        set(value) {
            field = value
            invalidate()
        }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.GREEN
        strokeWidth = 6f
        style = Paint.Style.STROKE
    }

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(120, 0, 255, 0)
        strokeWidth = 2f
        style = Paint.Style.STROKE
    }

    private val fillPaint = Paint().apply {
        color = Color.argb(40, 0, 255, 0)
        style = Paint.Style.FILL
    }

    private enum class DragMode { NONE, MOVE, LEFT, TOP, RIGHT, BOTTOM }

    private var dragMode = DragMode.NONE
    private var lastX = 0f
    private var lastY = 0f

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(boardRect, fillPaint)
        canvas.drawRect(boardRect, borderPaint)

        // Draw 8x8 grid lines to help align with the chess board
        val sqW = boardRect.width() / 8f
        val sqH = boardRect.height() / 8f
        for (i in 1 until 8) {
            val x = boardRect.left + i * sqW
            val y = boardRect.top + i * sqH
            canvas.drawLine(x, boardRect.top.toFloat(), x, boardRect.bottom.toFloat(), gridPaint)
            canvas.drawLine(boardRect.left.toFloat(), y, boardRect.right.toFloat(), y, gridPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        val touchSlop = 48f

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                dragMode = when {
                    abs(x - boardRect.left) < touchSlop -> DragMode.LEFT
                    abs(x - boardRect.right) < touchSlop -> DragMode.RIGHT
                    abs(y - boardRect.top) < touchSlop -> DragMode.TOP
                    abs(y - boardRect.bottom) < touchSlop -> DragMode.BOTTOM
                    boardRect.contains(x.toInt(), y.toInt()) -> DragMode.MOVE
                    else -> DragMode.NONE
                }
                lastX = x
                lastY = y
                return dragMode != DragMode.NONE
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = (x - lastX).toInt()
                val dy = (y - lastY).toInt()
                when (dragMode) {
                    DragMode.MOVE -> boardRect.offset(dx, dy)
                    DragMode.LEFT -> boardRect.left = (boardRect.left + dx).coerceAtMost(boardRect.right - 160)
                    DragMode.RIGHT -> boardRect.right = (boardRect.right + dx).coerceAtLeast(boardRect.left + 160)
                    DragMode.TOP -> boardRect.top = (boardRect.top + dy).coerceAtMost(boardRect.bottom - 160)
                    DragMode.BOTTOM -> boardRect.bottom = (boardRect.bottom + dy).coerceAtLeast(boardRect.top + 160)
                    DragMode.NONE -> Unit
                }
                lastX = x
                lastY = y
                invalidate()
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragMode = DragMode.NONE
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
