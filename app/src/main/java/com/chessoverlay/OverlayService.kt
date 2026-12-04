package com.chessoverlay

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.Toast
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

class OverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private lateinit var windowManager: WindowManager
    private lateinit var prefs: PreferencesManager
    private lateinit var boardRecognizer: BoardRecognizer
    private lateinit var stockfishEngine: StockfishEngine

    private var mediaProjection: MediaProjection? = null
    private var screenCapture: ScreenCapture? = null

    private var arrowView: ArrowView? = null
    private var floatingView: View? = null
    private var btnHint: ImageButton? = null
    private var progressAnalyzing: ProgressBar? = null

    private var clearArrowJob: Job? = null
    private var isAnalyzing = false

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        prefs = PreferencesManager(this)
        boardRecognizer = BoardRecognizer(this)
        stockfishEngine = StockfishEngine(this)

        createNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        setupArrowOverlay()
        setupFloatingButton()

        serviceScope.launch {
            stockfishEngine.start()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED
        val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }

        if (resultCode == Activity.RESULT_OK && data != null) {
            val projectionManager =
                getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjection = projectionManager.getMediaProjection(resultCode, data)

            val metrics = resources.displayMetrics
            screenCapture = ScreenCapture(
                mediaProjection = mediaProjection!!,
                width = metrics.widthPixels,
                height = metrics.heightPixels,
                densityDpi = metrics.densityDpi
            )
        }

        return START_NOT_STICKY
    }

    private fun setupArrowOverlay() {
        arrowView = ArrowView(this)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        windowManager.addView(arrowView, params)
    }

    private fun setupFloatingButton() {
        floatingView = LayoutInflater.from(this).inflate(R.layout.overlay_floating_button, null)
        btnHint = floatingView?.findViewById(R.id.btnFloatingHint)
        progressAnalyzing = floatingView?.findViewById(R.id.progressAnalyzing)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 300
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isClick = false

        btnHint?.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isClick = true
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) {
                        isClick = false
                        params.x = initialX + dx
                        params.y = initialY + dy
                        windowManager.updateViewLayout(floatingView, params)
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (isClick) {
                        onHintButtonTapped()
                    }
                    true
                }

                else -> false
            }
        }

        windowManager.addView(floatingView, params)
    }

    private fun onHintButtonTapped() {
        if (isAnalyzing) return
        val capture = screenCapture
        if (capture == null) {
            Toast.makeText(this, "MediaProjection not ready", Toast.LENGTH_SHORT).show()
            return
        }

        clearArrowJob?.cancel()
        arrowView?.clear()

        isAnalyzing = true
        progressAnalyzing?.visibility = View.VISIBLE

        serviceScope.launch {
            try {
                val bitmap = capture.captureOnce()
                if (bitmap == null) {
                    Toast.makeText(this@OverlayService, "Screen capture failed", Toast.LENGTH_SHORT).show()
                    return@launch
                }

                val metrics = resources.displayMetrics
                val boardRect = prefs.getBoardRect(metrics.widthPixels, metrics.heightPixels)
                val isWhiteBottom = prefs.isWhiteBottom

                val fen = withContext(Dispatchers.Default) {
                    boardRecognizer.recognize(bitmap, boardRect, isWhiteBottom)
                }
                bitmap.recycle()

                if (fen == null) {
                    Toast.makeText(
                        this@OverlayService,
                        "Board not recognized (check templates & calibration)",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@launch
                }

                Log.d(TAG, "Recognized FEN: $fen")
                val bestMove = stockfishEngine.getBestMove(fen, prefs.searchDepth)
                if (bestMove == null) {
                    Toast.makeText(this@OverlayService, "Stockfish returned no move", Toast.LENGTH_SHORT).show()
                    return@launch
                }

                arrowView?.showMove(bestMove, boardRect, isWhiteBottom)
                clearArrowJob = launch {
                    delay(ARROW_AUTO_HIDE_MS)
                    arrowView?.clear()
                }
            } finally {
                isAnalyzing = false
                progressAnalyzing?.visibility = View.GONE
            }
        }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        )
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setSmallIcon(R.drawable.ic_chess_hint)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        serviceScope.cancel()
        stockfishEngine.stop()
        mediaProjection?.stop()
        floatingView?.let { windowManager.removeView(it) }
        arrowView?.let { windowManager.removeView(it) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "OverlayService"
        private const val CHANNEL_ID = "chess_overlay_channel"
        private const val NOTIFICATION_ID = 1001
        private const val ARROW_AUTO_HIDE_MS = 5000L

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        @Volatile
        var isRunning: Boolean = false
            private set
    }
}
