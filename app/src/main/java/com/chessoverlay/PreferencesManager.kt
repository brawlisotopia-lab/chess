package com.chessoverlay

import android.content.Context
import android.graphics.Rect

class PreferencesManager(context: Context) {

    private val prefs = context.getSharedPreferences("chess_overlay_prefs", Context.MODE_PRIVATE)

    var isWhiteBottom: Boolean
        get() = prefs.getBoolean(KEY_IS_WHITE_BOTTOM, true)
        set(value) = prefs.edit().putBoolean(KEY_IS_WHITE_BOTTOM, value).apply()

    var searchDepth: Int
        get() = prefs.getInt(KEY_SEARCH_DEPTH, 15)
        set(value) = prefs.edit().putInt(KEY_SEARCH_DEPTH, value).apply()

    fun getBoardRect(screenWidth: Int, screenHeight: Int): Rect {
        val defaultSize = (minOf(screenWidth, screenHeight) * 0.9f).toInt()
        val defaultLeft = (screenWidth - defaultSize) / 2
        val defaultTop = (screenHeight - defaultSize) / 2

        val left = prefs.getInt(KEY_BOARD_LEFT, defaultLeft)
        val top = prefs.getInt(KEY_BOARD_TOP, defaultTop)
        val right = prefs.getInt(KEY_BOARD_RIGHT, defaultLeft + defaultSize)
        val bottom = prefs.getInt(KEY_BOARD_BOTTOM, defaultTop + defaultSize)
        return Rect(left, top, right, bottom)
    }

    fun saveBoardRect(rect: Rect) {
        prefs.edit()
            .putInt(KEY_BOARD_LEFT, rect.left)
            .putInt(KEY_BOARD_TOP, rect.top)
            .putInt(KEY_BOARD_RIGHT, rect.right)
            .putInt(KEY_BOARD_BOTTOM, rect.bottom)
            .apply()
    }

    companion object {
        private const val KEY_IS_WHITE_BOTTOM = "is_white_bottom"
        private const val KEY_SEARCH_DEPTH = "search_depth"
        private const val KEY_BOARD_LEFT = "board_left"
        private const val KEY_BOARD_TOP = "board_top"
        private const val KEY_BOARD_RIGHT = "board_right"
        private const val KEY_BOARD_BOTTOM = "board_bottom"
    }
}
