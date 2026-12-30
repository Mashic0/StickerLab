package com.whatsticker.app.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.ColorStateList
import android.graphics.*
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ResultReceiver
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.*
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.Toast
import android.graphics.drawable.AnimatedImageDrawable
import android.widget.ProgressBar
import androidx.annotation.RequiresApi
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.NotificationCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.whatsticker.app.util.inspectAnimatedWebp
import com.whatsticker.app.MainActivity
import com.whatsticker.app.R
import com.whatsticker.app.data.local.StickerLabDatabase
import com.whatsticker.app.data.local.UserSettings
import com.whatsticker.app.data.model.CapturedSticker
import com.whatsticker.app.util.ANIMATED_WEBP_TIME_BUDGET_MS
import com.whatsticker.app.util.AnimatedWebpEncoder
import com.whatsticker.app.util.AureusAppsAnimatedWebpWriter
import com.whatsticker.app.util.ImageUtils
import com.whatsticker.app.util.OptimizedWebpEncodingResult
import com.whatsticker.app.util.optimizedEncodingFailureMessage
import com.whatsticker.app.ui.components.CaptureTypeSelectionOverlay
import com.whatsticker.app.ui.theme.StickerLabTheme
import com.whatsticker.app.data.local.PreferencesRepository
import java.io.File
import java.util.Collections
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.getValue

private data class RecordedGifFrame(
    val bytes: ByteArray,
    val captureElapsedMs: Long
)

class FloatingCaptureService : Service() {

    companion object {
        const val ACTION_START = "ACTION_START"
        const val ACTION_STOP = "ACTION_STOP"
        const val ACTION_AUTHORIZATION_RESULT = "ACTION_AUTHORIZATION_RESULT"
        const val ACTION_PREPARE_PROJECTION = "ACTION_PREPARE_PROJECTION"
        const val ACTION_CANCEL_PROJECTION = "ACTION_CANCEL_PROJECTION"
        const val ACTION_CLOSE_REQUEST_ACTIVITY = "com.whatsticker.app.ACTION_CLOSE_REQUEST_ACTIVITY"
        const val EXTRA_RESULT_RECEIVER = "EXTRA_RESULT_RECEIVER"
        const val RESULT_PREPARE_OK = 1
        const val RESULT_PREPARE_ERROR = 0
        const val EXTRA_RESULT_CODE = "EXTRA_RESULT_CODE"
        const val EXTRA_RESULT_DATA = "EXTRA_RESULT_DATA"
        const val CHANNEL_ID = "whatsticker_floating_channel"
        const val NOTIFICATION_ID = 1001
        // Nominal capture schedule only; encoded frame durations use real capture timestamps.
        private const val GIF_CAPTURE_FPS = 13
        private const val MAX_GIF_DURATION_MS = 10_000L
        private const val MAX_GIF_FRAMES = 130
        private const val DRAG_THRESHOLD_PX = 10
        private const val DISCARD_ZONE_SIZE_DP = 72
        private const val DISCARD_ZONE_MARGIN_DP = 16

        private val _isRunning = MutableStateFlow(false)
        val isRunning = _isRunning.asStateFlow()
    }

    private lateinit var windowManager: WindowManager
    private var floatingButtonView: View? = null
    private var floatingButtonIconView: ImageView? = null
    private var floatingButtonLoaderView: ProgressBar? = null
    private var cropOverlayView: View? = null
    private var discardZoneView: FloatingDiscardZoneView? = null
    private var discardZoneBounds: IntRect? = null
    private var typeSelectionOverlayView: View? = null
    private var typeSelectionLifecycle: OverlayLifecycleOwner? = null
    private var pendingSession: CaptureSession? = null
    private var pendingCaptureType: CaptureType? = null
    private var isSessionUiActive = false
    private var isAuthorizationPending = false
    private var isCaptureInProgress = false
    @Volatile private var isRecording = false
    /** True from an own recording stop until cleanupAfterGif completes. */
    @Volatile private var isFinalizingGif = false
    @Volatile private var gifSaveCancelled = false
    private var isStopping = false
    private var recordingJob: Job? = null
    // Capture loop (IO) adds while the main thread may clear on cancel/destroy: synchronize accesses.
    private val recordingFrames = Collections.synchronizedList(mutableListOf<RecordedGifFrame>())
    private var recordingStartMs = 0L
    @Volatile private var recordingStopState: RecordingStopState = RecordingStopState.Idle
    @Volatile private var recordingCloseReason: RecordingCloseReason? = null
    @Volatile private var recordingStopRequestedMs: Long? = null
    @Volatile private var recordingGeometryValid = true

    // Recording indicator (spec 007): all of this is touched on the main thread only.
    private var indicatorView: GifRecordingIndicatorView? = null
    private var indicatorPillView: GifRecordingPillView? = null
    private var indicatorPillParams: WindowManager.LayoutParams? = null
    private var indicatorPillAttached = false
    private var indicatorScreenArea: IntRect? = null
    private var indicatorScreenSize: IntSize? = null
    private var indicatorResolved = false
    private var indicatorShownTime: RecordingTime? = null
    private var indicatorClock: Runnable? = null
    private var indicatorResolveFallback: Runnable? = null
    private var recordingDeadline: Runnable? = null

    private var mediaProjection: MediaProjection? = null
    private var mediaProjectionCallback: MediaProjection.Callback? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    private var screenWidth = 0
    private var screenHeight = 0
    private var screenDensity = 0

    private val serviceScope = CoroutineScope(Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val preferencesRepository by lazy { PreferencesRepository(this) }
    private val userSettingsState = MutableStateFlow(UserSettings())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        serviceScope.launch {
            preferencesRepository.userSettingsFlow.collect { settings ->
                userSettingsState.value = settings
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopCaptureMode()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                startForegroundServiceWithNotification()
                createFloatingButton()
                _isRunning.value = true
            }
            ACTION_PREPARE_PROJECTION -> {
                handlePrepareProjection(intent)
            }
            ACTION_CANCEL_PROJECTION -> {
                resetSessionState()
            }
            ACTION_AUTHORIZATION_RESULT -> {
                handleAuthorizationResult(intent)
            }
        }
        return START_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun startForegroundServiceWithNotification() {
        startForegroundWithType(ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
    }

    private fun startForegroundWithType(foregroundType: Int) {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this, 0, openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, FloatingCaptureService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this, 1, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("StickerLab Capturador Activo")
            .setContentText("Pulsa la burbuja flotante para recortar stickers en pantalla")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentIntent(openPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Detener", stopPendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, foregroundType)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun extractReceiver(intent: Intent): ResultReceiver? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_RECEIVER, ResultReceiver::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_RESULT_RECEIVER)
        }

    /** Only checks that the service can attend the request; the foreground type is not changed. */
    private fun handlePrepareProjection(intent: Intent) {
        val receiver = extractReceiver(intent)
        if (pendingCaptureType != null && isAuthorizationPending) {
            receiver?.send(RESULT_PREPARE_OK, null)
        } else {
            android.util.Log.e("FloatingCaptureService", "Prepare requested without a pending capture")
            resetSessionState()
            receiver?.send(RESULT_PREPARE_ERROR, null)
        }
    }

    /** True while the service holds the MEDIA_PROJECTION foreground type. */
    private var isProjectionForeground = false

    /** Idempotent: only closes the transparent request activity if alive; never cancels a session. */
    private fun closeRequestActivity() {
        sendBroadcast(Intent(ACTION_CLOSE_REQUEST_ACTIVITY).setPackage(packageName))
    }

    /** Reverts to SPECIAL_USE once; must be called after releasing the projection. */
    private fun revertToSpecialUse() {
        // Every session end path (reset, cancel, static/GIF finish, projection stop) goes through here.
        closeRequestActivity()
        if (!isProjectionForeground) return
        isProjectionForeground = false
        try {
            startForegroundWithType(ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } catch (e: Exception) {
            android.util.Log.e("FloatingCaptureService", "Cannot revert foreground type", e)
        }
    }

    /** Releases the projection, reverts to SPECIAL_USE, clears the session state and shows the button. */
    private fun resetSessionState() {
        removeGifRecordingIndicator()
        removeDiscardZone()
        removeTypeSelectionOverlay()
        releaseProjectionResources()
        revertToSpecialUse()
        pendingCaptureType = null
        pendingSession = null
        isAuthorizationPending = false
        isSessionUiActive = false
        isCaptureInProgress = false
        floatingButtonView?.visibility = View.VISIBLE
    }

    private fun initMediaProjection(resultCode: Int, resultData: Intent) {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        screenWidth = metrics.widthPixels
        screenHeight = metrics.heightPixels
        screenDensity = metrics.densityDpi

        val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjection = projectionManager.getMediaProjection(resultCode, resultData)

        val projectionCallback = object : MediaProjection.Callback() {
            override fun onStop() {
                val gifPipelineActive = isRecording || isFinalizingGif || recordingJob != null
                if (gifPipelineActive) {
                    when (classifyProjectionStop(recordingStopState)) {
                        ProjectionStopClassification.Consequence -> {
                            return
                        }
                        ProjectionStopClassification.ExternalRevocation -> {
                            recordingCloseReason = RecordingCloseReason.ProjectionStopped
                            recordingDeadline?.let { mainHandler.removeCallbacks(it) }
                            recordingDeadline = null
                            recordingStopRequestedMs = recordingStopRequestedMs
                                ?: SystemClock.elapsedRealtime()
                            removeGifRecordingIndicator()
                            isRecording = false
                            releaseProjectionResources(stopProjection = false)
                            revertToSpecialUse()
                            return
                        }
                    }
                }

                removeGifRecordingIndicator()
                removeDiscardZone()
                releaseProjectionResources(stopProjection = false)
                pendingSession = null
                removeCropOverlay()
                isSessionUiActive = false
                pendingCaptureType = null
                isAuthorizationPending = false
                isCaptureInProgress = false
                floatingButtonView?.visibility = View.VISIBLE
                revertToSpecialUse()
            }
        }
        mediaProjectionCallback = projectionCallback
        mediaProjection?.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))

        imageReader = ImageReader.newInstance(screenWidth, screenHeight, PixelFormat.RGBA_8888, 2)
        virtualDisplay = mediaProjection?.createVirtualDisplay(
            "StickerLabCapture",
            screenWidth,
            screenHeight,
            screenDensity,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader?.surface,
            null,
            null
        )
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createFloatingButton() {
        if (floatingButtonView != null) return

        val layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            val buttonSize = (56 * resources.displayMetrics.density).toInt()
            val margin = (12 * resources.displayMetrics.density).toInt()
            x = (resources.displayMetrics.widthPixels - buttonSize - margin).coerceAtLeast(0)
            y = ((resources.displayMetrics.heightPixels - buttonSize) / 2).coerceAtLeast(0)
        }

        // Creamos una vista de botón flotante estilizada con icono
        val container = FrameLayout(this)
        container.setPadding(8, 8, 8, 8)

        val imgSizePx = (52 * resources.displayMetrics.density).toInt()
        val imageView = ImageView(this).apply {
            setImageResource(android.R.drawable.ic_menu_camera)
            setColorFilter(Color.WHITE)

            // Fondo circular verde WhatsApp con elevación
            val shape = android.graphics.drawable.GradientDrawable().apply {
                this.shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(0xFF25D366.toInt()) // Verde WhatsApp
                setStroke((2 * resources.displayMetrics.density).toInt(), Color.WHITE)
            }
            background = shape
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            elevation = 12f
        }

        // The icon view paints its opaque circle at elevation 12f, so the loader needs a higher
        // elevation to be drawn above it.
        val loaderView = ProgressBar(this).apply {
            visibility = View.GONE
            indeterminateTintList = ColorStateList.valueOf(Color.WHITE)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            elevation = 13f
        }

        val loaderSizePx = (28 * resources.displayMetrics.density).toInt()

        container.addView(imageView, FrameLayout.LayoutParams(imgSizePx, imgSizePx))
        container.addView(loaderView, FrameLayout.LayoutParams(loaderSizePx, loaderSizePx, Gravity.CENTER))
        floatingButtonIconView = imageView
        floatingButtonLoaderView = loaderView
        floatingButtonView = container

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isMoving = false

        fun buttonSizePx(): Int =
            container.width.takeIf { it > 0 } ?: (56 * resources.displayMetrics.density).toInt()

        fun moveButtonTo(position: Point) {
            val clamped = clampButtonPosition(position, buttonSizePx(), getUsableBounds())
            layoutParams.x = clamped.x
            layoutParams.y = clamped.y
            if (container.isAttachedToWindow) windowManager.updateViewLayout(container, layoutParams)
            if (isRecording) placeGifPill()
        }

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = layoutParams.x
                    initialY = layoutParams.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isMoving = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val deltaX = event.rawX - initialTouchX
                    val deltaY = event.rawY - initialTouchY
                    if (classifyFloatingButtonGesture(deltaX, deltaY, DRAG_THRESHOLD_PX) == ButtonGesture.Drag) {
                        isMoving = true
                    }
                    if (isMoving) {
                        moveButtonTo(Point(initialX + deltaX.toInt(), initialY + deltaY.toInt()))
                        if (canShowDiscardZone(currentButtonState())) {
                            showDiscardZone()
                            val center = buttonCenter(Point(layoutParams.x, layoutParams.y), buttonSizePx())
                            val bounds = discardZoneBounds
                            discardZoneView?.setHighlighted(
                                bounds != null && isPointInDiscardZone(center, bounds)
                            )
                        } else {
                            removeDiscardZone()
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    // DOWN+UP without MOVE can still be a real drag: check the total displacement.
                    if (!isMoving && classifyFloatingButtonGesture(
                            event.rawX - initialTouchX,
                            event.rawY - initialTouchY,
                            DRAG_THRESHOLD_PX
                        ) == ButtonGesture.Drag
                    ) {
                        isMoving = true
                        moveButtonTo(
                            Point(
                                initialX + (event.rawX - initialTouchX).toInt(),
                                initialY + (event.rawY - initialTouchY).toInt()
                            )
                        )
                    }
                    if (!isMoving) {
                        val action = resolveFloatingButtonGesture(
                            currentButtonState(),
                            FloatingButtonTouchEvent.Release(
                                event.rawX - initialTouchX,
                                event.rawY - initialTouchY
                            )
                        )
                        if (action == FloatingButtonGestureAction.Click) {
                            onFloatingButtonClicked()
                        }
                    } else {
                        moveButtonTo(Point(layoutParams.x, layoutParams.y))
                        val bounds = discardZoneBounds
                        val center = buttonCenter(Point(layoutParams.x, layoutParams.y), buttonSizePx())
                        val dropped = discardZoneView != null && bounds != null &&
                            canShowDiscardZone(currentButtonState()) &&
                            isPointInDiscardZone(center, bounds)
                        removeDiscardZone()
                        if (dropped) onButtonDroppedInDiscardZone()
                    }
                    isMoving = false
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    removeDiscardZone()
                    moveButtonTo(Point(layoutParams.x, layoutParams.y))
                    isMoving = false
                    true
                }
                else -> false
            }
        }

        windowManager.addView(container, layoutParams)
        applyFloatingButtonPresentation(currentButtonState())
    }

    private fun applyFloatingButtonPresentation(state: FloatingButtonState) {
        val presentation = resolveFloatingButtonPresentation(state)
        floatingButtonIconView?.setImageResource(
            if (presentation.showCameraIcon) android.R.drawable.ic_menu_camera else
                if (presentation.showPauseIcon) android.R.drawable.ic_media_pause else 0
        )
        floatingButtonLoaderView?.visibility = if (presentation.showLoader) View.VISIBLE else View.GONE
        floatingButtonView?.contentDescription = floatingButtonContentDescription(state)
    }

    /** Maps the service flags to the single availability state used by the discard zone. */
    private fun currentButtonState(): FloatingButtonState = when {
        isAuthorizationPending -> FloatingButtonState.AwaitingPermission
        isSessionUiActive || cropOverlayView != null -> FloatingButtonState.SelectingArea
        isRecording -> FloatingButtonState.GifRecording
        isFinalizingGif -> FloatingButtonState.GifFinishing
        isCaptureInProgress -> FloatingButtonState.StaticCapture
        else -> FloatingButtonState.Available
    }

    /** Visible area usable by the button, in screen coordinates, read at gesture time. */
    private fun getUsableBounds(): IntRect {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or
                    WindowInsets.Type.systemGestures()
            )
            val b = metrics.bounds
            return IntRect(
                b.left + insets.left,
                b.top + insets.top,
                b.right - insets.right,
                b.bottom - insets.bottom
            )
        }
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        var left = 0
        var top = 0
        var right = 0
        var bottom = 0
        @Suppress("DEPRECATION")
        floatingButtonView?.rootWindowInsets?.let {
            left = it.systemWindowInsetLeft
            top = it.systemWindowInsetTop
            right = it.systemWindowInsetRight
            bottom = it.systemWindowInsetBottom
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val g = it.systemGestureInsets
                left = maxOf(left, g.left)
                top = maxOf(top, g.top)
                right = maxOf(right, g.right)
                bottom = maxOf(bottom, g.bottom)
            }
        }
        return IntRect(left, top, metrics.widthPixels - right, metrics.heightPixels - bottom)
    }

    /** Adds the non-touchable discard zone, or repositions it if it already exists. */
    private fun showDiscardZone() {
        val density = resources.displayMetrics.density
        val usable = getUsableBounds()
        val size = (DISCARD_ZONE_SIZE_DP * density).toInt().coerceAtLeast((48 * density).toInt())
        val margin = (DISCARD_ZONE_MARGIN_DP * density).toInt()
        val left = usable.left + ((usable.right - usable.left - size) / 2).coerceAtLeast(0)
        val top = (usable.bottom - margin - size).coerceAtLeast(usable.top)
        val existing = discardZoneView
        if (existing != null) {
            try {
                val newBounds = IntRect(left, top, left + size, top + size)
                if (discardZoneBounds == newBounds) return
                val current = existing.layoutParams as? WindowManager.LayoutParams
                if (current != null) {
                    current.x = left
                    current.y = top
                    current.width = size
                    current.height = size
                    windowManager.updateViewLayout(existing, current)
                }
                discardZoneBounds = newBounds
            } catch (e: Exception) {
                android.util.Log.e("FloatingCaptureService", "Cannot update discard zone", e)
            }
            return
        }
        val params = WindowManager.LayoutParams(
            size,
            size,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = left
            y = top
        }
        val view = FloatingDiscardZoneView(this)
        try {
            windowManager.addView(view, params)
            discardZoneView = view
            discardZoneBounds = IntRect(left, top, left + size, top + size)
        } catch (e: Exception) {
            android.util.Log.e("FloatingCaptureService", "Cannot show discard zone", e)
        }
    }

    /** Idempotent: safe to call when the zone does not exist. */
    private fun removeDiscardZone() {
        val view = discardZoneView
        discardZoneView = null
        discardZoneBounds = null
        if (view != null) {
            try {
                windowManager.removeView(view)
            } catch (_: Exception) {
                // Already detached.
            }
        }
    }

    /** Dropping the button in the discard zone runs the same full stop as ACTION_STOP. */
    private fun onButtonDroppedInDiscardZone() {
        stopCaptureMode()
    }

    /**
     * Single, idempotent stop path (ACTION_STOP and discard zone). The discard zone is removed
     * first; the remaining cleanup (button, overlay, session, projection, notification) runs in
     * onDestroy, which stopSelf() triggers.
     */
    private fun stopCaptureMode() {
        if (isStopping) return
        isStopping = true
        val modeOff = resolveFloatingButtonModeOff(currentButtonState())
        if (modeOff.cancelSaving) {
            gifSaveCancelled = true
            recordingJob?.cancel(CancellationException("Capture mode disabled while saving GIF"))
            recordingJob = null
            // Frames stay until onDestroy: clearing here raced with the capture loop's add().
        }
        removeGifRecordingIndicator()
        removeDiscardZone()
        closeRequestActivity()
        modeOff.userMessage?.let { message ->
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }
        stopSelf()
    }

    private fun onFloatingButtonClicked() {
        if (isRecording) {
            stopGifRecording(OwnStopReason.UserStopClick)
            return
        }
        if (isAuthorizationPending || isCaptureInProgress) return
        if (isSessionUiActive) return
        isSessionUiActive = true
        removeDiscardZone()
        floatingButtonView?.visibility = View.GONE
        showCaptureTypeSelectionDialog()
    }

    private fun showCaptureTypeSelectionDialog() {
        if (typeSelectionOverlayView != null) return

        val lifecycleOwner = OverlayLifecycleOwner().apply { attachAndResume() }

        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setContent {
                val settings by userSettingsState.collectAsState()
                StickerLabTheme(
                    themeMode = settings.themeMode,
                    colorAccent = settings.colorAccent
                ) {
                    CaptureTypeSelectionOverlay(
                        onStaticImage = {
                            dismissCaptureTypeSelectionDialog(notifyCancel = false)
                            requestScreenCaptureAuthorization(CaptureType.STATIC)
                        },
                        onMovingGif = {
                            dismissCaptureTypeSelectionDialog(notifyCancel = false)
                            requestScreenCaptureAuthorization(CaptureType.GIF)
                        },
                        onCancel = {
                            dismissCaptureTypeSelectionDialog(notifyCancel = true)
                        }
                    )
                }
            }
        }

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )

        typeSelectionLifecycle = lifecycleOwner
        typeSelectionOverlayView = composeView
        windowManager.addView(composeView, params)
    }

    /**
     * Idempotent: removes the type selection overlay view and destroys its lifecycle owner.
     * Safe to call when the overlay was already removed.
     */
    private fun removeTypeSelectionOverlay() {
        val view = typeSelectionOverlayView
        val lifecycle = typeSelectionLifecycle
        typeSelectionOverlayView = null
        typeSelectionLifecycle = null
        if (view != null) {
            runCatching { windowManager.removeView(view) }
        }
        lifecycle?.destroy()
    }

    private fun dismissCaptureTypeSelectionDialog(notifyCancel: Boolean) {
        removeTypeSelectionOverlay()
        if (notifyCancel) {
            cancelPendingSession("Captura cancelada")
        }
    }

    private fun captureScreenBitmap(onResult: (Bitmap?) -> Unit) {
        serviceScope.launch {
            var image: Image? = null
            try {
                image = imageReader?.acquireLatestImage()
                if (image == null) {
                    // Si aún no está listo el frame, esperamos un momento
                    for (i in 0 until 5) {
                        kotlinx.coroutines.delay(80)
                        image = imageReader?.acquireLatestImage()
                        if (image != null) break
                    }
                }

                if (image != null) {
                    val planes = image.planes
                    val buffer = planes[0].buffer
                    val pixelStride = planes[0].pixelStride
                    val rowStride = planes[0].rowStride
                    val rowPadding = rowStride - pixelStride * screenWidth

                    val bitmap = Bitmap.createBitmap(
                        screenWidth + rowPadding / pixelStride,
                        screenHeight,
                        Bitmap.Config.ARGB_8888
                    )
                    bitmap.copyPixelsFromBuffer(buffer)

                    // Recortar el padding de fila si es necesario
                    val cleanBitmap = if (bitmap.width > screenWidth) {
                        Bitmap.createBitmap(bitmap, 0, 0, screenWidth, screenHeight)
                    } else {
                        bitmap
                    }
                    onResult(cleanBitmap)
                } else {
                    onResult(null)
                }
            } catch (e: Exception) {
                e.printStackTrace()
                onResult(null)
            } finally {
                image?.close()
            }
        }
    }

    /**
     * Muestra una capa interactiva translúcida para recortar con los dedos
     * la imagen o gif deseado de la pantalla.
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun showCropSelectionOverlay(type: CaptureType) {
        if (cropOverlayView != null) return
        removeDiscardZone()
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        val currentScreenSize = IntSize(metrics.widthPixels, metrics.heightPixels)

        val overlayParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )

        val cropView = CropOverlaySelectionView(this, currentScreenSize) { result ->
            when (result) {
                is CropSelectionResult.Confirmed -> {
                    val liveMetrics = DisplayMetrics()
                    @Suppress("DEPRECATION")
                    windowManager.defaultDisplay.getRealMetrics(liveMetrics)
                    val liveScreenSize = IntSize(liveMetrics.widthPixels, liveMetrics.heightPixels)
                    if (screenWidth <= 0 || screenHeight <= 0 ||
                        !isValidSurfaceGeometry(
                            result.surfaceOriginOnScreen,
                            result.surfaceSize,
                            liveScreenSize
                        )
                    ) {
                        handleUnavailableGeometry()
                        return@CropOverlaySelectionView
                    }
                    val conversion = toCaptureRect(
                        visible = result.localRect,
                        surfaceOriginOnScreen = result.surfaceOriginOnScreen,
                        screenSize = liveScreenSize,
                        imageSize = IntSize(screenWidth, screenHeight)
                    )
                    if (conversion is SelectionResult.InvalidGeometry) {
                        handleUnavailableGeometry()
                    } else if (conversion is SelectionResult.Valid) {
                        removeCropOverlay()
                        val rect = conversion.rect
                        pendingCaptureType = null
                        val session = CaptureSession(
                            type = type,
                            area = android.graphics.Rect(rect.left, rect.top, rect.right, rect.bottom),
                            screenSizeAtStart = liveScreenSize,
                            captureImageSizeAtStart = IntSize(screenWidth, screenHeight)
                        )
                        pendingSession = session
                        isSessionUiActive = false
                        if (type == CaptureType.STATIC) {
                            startStaticCapture(session)
                        } else {
                            startGifRecording(session)
                        }
                    } else {
                        cancelAreaSelection("El área seleccionada es demasiado pequeña")
                    }
                }
                is CropSelectionResult.GeometryUnavailable -> handleUnavailableGeometry()
                is CropSelectionResult.Canceled -> cancelAreaSelection("Selección de área cancelada")
            }
        }

        cropOverlayView = cropView
        windowManager.addView(cropView, overlayParams)
    }

    private fun handleUnavailableGeometry() {
        // Keep the selector attached so the user can retry; drop it only if orphaned.
        if (cropOverlayView?.isAttachedToWindow != true) removeCropOverlay()
        Toast.makeText(
            this,
            "No se pudo determinar el área. Inténtalo de nuevo",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun removeCropOverlay() {
        cropOverlayView?.let {
            windowManager.removeView(it)
            cropOverlayView = null
        }
    }

    private fun cancelAreaSelection(message: String) {
        removeDiscardZone()
        removeCropOverlay()
        pendingSession = null
        pendingCaptureType = null
        isSessionUiActive = false
        isCaptureInProgress = false
        releaseProjectionResources()
        revertToSpecialUse()
        floatingButtonView?.visibility = View.VISIBLE
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun cancelPendingSession(message: String) {
        pendingSession = null
        pendingCaptureType = null
        isAuthorizationPending = false
        removeCropOverlay()
        removeTypeSelectionOverlay()
        isSessionUiActive = false
        floatingButtonView?.visibility = View.VISIBLE
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun requestScreenCaptureAuthorization(type: CaptureType) {
        if (isAuthorizationPending) return

        removeDiscardZone()
        removeTypeSelectionOverlay()
        pendingCaptureType = type
        isAuthorizationPending = true
        val requestIntent = Intent(this, CaptureRequestActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(requestIntent)
    }

    private fun handleAuthorizationResult(intent: Intent) {
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val resultData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }

        val receiver = extractReceiver(intent)
        val type = pendingCaptureType
        if (resultCode == Activity.RESULT_OK && resultData != null && type != null) {
            if (isCaptureInProgress) {
                Toast.makeText(this, "Ya hay una captura en curso", Toast.LENGTH_SHORT).show()
                receiver?.send(RESULT_PREPARE_OK, null)
                return
            }
            try {
                // The activity is still visible, so the app is in the foreground here.
                startForegroundWithType(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
                isProjectionForeground = true
                initMediaProjection(resultCode, resultData)
                isAuthorizationPending = false
                showCropSelectionOverlay(type)
            } catch (e: Exception) {
                android.util.Log.e("FloatingCaptureService", "Cannot start MediaProjection", e)
                resetSessionState()
                Toast.makeText(this, "No se pudo iniciar la captura de pantalla", Toast.LENGTH_SHORT).show()
                receiver?.send(RESULT_PREPARE_ERROR, null)
                return
            }
            receiver?.send(RESULT_PREPARE_OK, null)
        } else {
            resetSessionState()
            Toast.makeText(this, "Permiso de captura cancelado o denegado", Toast.LENGTH_SHORT).show()
            receiver?.send(RESULT_PREPARE_OK, null)
        }
    }

    private fun startStaticCapture(session: CaptureSession) {
        removeDiscardZone()
        isCaptureInProgress = true
        floatingButtonView?.visibility = View.GONE
        serviceScope.launch {
            try {
                delay(150)
                val fullBitmap = captureScreenBitmapSync()
                if (fullBitmap == null) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            this@FloatingCaptureService,
                            "No se pudo generar la captura",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                } else {
                    val area = session.area
                    val croppedBitmap = ImageUtils.cropBitmap(
                        fullBitmap,
                        area.left,
                        area.top,
                        area.width(),
                        area.height()
                    )
                    fullBitmap.recycle()

                    try {
                        saveStickerFromCrop(croppedBitmap)
                    } finally {
                        if (!croppedBitmap.isRecycled) {
                            croppedBitmap.recycle()
                        }
                    }
                }
            } catch (_: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@FloatingCaptureService,
                        "No se pudo generar la captura",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } finally {
                releaseProjectionResources()
                withContext(Dispatchers.Main) {
                    revertToSpecialUse()
                    pendingSession = null
                    isCaptureInProgress = false
                    floatingButtonView?.visibility = View.VISIBLE
                }
            }
        }
    }

    private suspend fun captureScreenBitmapSync(): Bitmap? = withContext(Dispatchers.IO) {
        var image: Image? = null
        try {
            image = imageReader?.acquireLatestImage()
            var attempts = 0
            while (image == null && attempts < 5) {
                delay(80)
                image = imageReader?.acquireLatestImage()
                attempts++
            }

            if (image == null) return@withContext null

            val planes = image!!.planes
            val buffer = planes[0].buffer
            val pixelStride = planes[0].pixelStride
            val rowStride = planes[0].rowStride
            val rowPadding = rowStride - pixelStride * screenWidth

            val bitmap = Bitmap.createBitmap(
                screenWidth + rowPadding / pixelStride,
                screenHeight,
                Bitmap.Config.ARGB_8888
            )
            bitmap.copyPixelsFromBuffer(buffer)

            if (bitmap.width > screenWidth) {
                Bitmap.createBitmap(bitmap, 0, 0, screenWidth, screenHeight).also {
                    bitmap.recycle()
                }
            } else {
                bitmap
            }
        } catch (_: Exception) {
            null
        } finally {
            image?.close()
        }
    }

    private fun startGifRecording(session: CaptureSession) {
        if (isRecording) return
        removeDiscardZone()
        isRecording = true
        isFinalizingGif = false
        gifSaveCancelled = false
        isCaptureInProgress = true
        recordingStartMs = SystemClock.elapsedRealtime()
        recordingStopState = RecordingStopState.Recording
        recordingCloseReason = null
        recordingStopRequestedMs = null
        recordingGeometryValid = true
        recordingFrames.clear()
        floatingButtonView?.visibility = View.VISIBLE
        applyFloatingButtonPresentation(FloatingButtonState.GifRecording)
        showGifRecordingIndicator(session)
        recordingDeadline = Runnable {
            if (isRecording) stopGifRecording(OwnStopReason.DurationLimit)
        }.also { mainHandler.postDelayed(it, MAX_GIF_DURATION_MS) }

        recordingJob = serviceScope.launch {
            val captureJob = launch {
                var frameIndex = 0
            // Reused for every frame check so the loop does not allocate.
            val liveMetrics = DisplayMetrics()
            try {
                // Let the overlay window close and the reader deliver a clean frame.
                delay(200)
                while (isActive && isRecording &&
                    isFrameWithinRecordingWindow(
                        frameTimestampMs = SystemClock.elapsedRealtime(),
                        recordingStartMs = recordingStartMs,
                        maxDurationMs = MAX_GIF_DURATION_MS,
                        stopRequestedMs = recordingStopRequestedMs
                    ) &&
                    recordingFrames.size < MAX_GIF_FRAMES
                ) {
                    val full = captureScreenBitmapSync()
                    val frameTimestampMs = SystemClock.elapsedRealtime()
                    if (full != null) {
                        if (!isFrameWithinRecordingWindow(
                                frameTimestampMs,
                                recordingStartMs,
                                MAX_GIF_DURATION_MS,
                                recordingStopRequestedMs
                            )
                        ) {
                            full.recycle()
                            break
                        }
                        @Suppress("DEPRECATION")
                        windowManager.defaultDisplay.getRealMetrics(liveMetrics)
                        val start = session.captureImageSizeAtStart
                        val screenAtStart = session.screenSizeAtStart
                        val geometryChanged =
                            liveMetrics.widthPixels != screenAtStart.width ||
                                liveMetrics.heightPixels != screenAtStart.height ||
                                full.width != start.width || full.height != start.height ||
                                screenWidth != start.width || screenHeight != start.height
                        if (geometryChanged) {
                            full.recycle()
                            // Never save a GIF cropped with a stale area.
                            recordingGeometryValid = false
                            recordingDeadline?.let { mainHandler.removeCallbacks(it) }
                            recordingDeadline = null
                            withContext(Dispatchers.Main) { removeGifRecordingIndicator() }
                            isRecording = false
                            break
                        }
                        val area = session.area
                        val cropped = ImageUtils.cropBitmap(full, area.left, area.top, area.width(), area.height())
                        full.recycle()
                        val bytes = ImageUtils.processStickerFrame(cropped, 60)
                        cropped.recycle()
                        val frameAccepted = bytes.isNotEmpty() && isRecording &&
                            isFrameWithinRecordingWindow(
                                frameTimestampMs = SystemClock.elapsedRealtime(),
                                recordingStartMs = recordingStartMs,
                                maxDurationMs = MAX_GIF_DURATION_MS,
                                stopRequestedMs = recordingStopRequestedMs
                            )
                        if (frameAccepted) {
                            recordingFrames.add(
                                RecordedGifFrame(
                                    bytes = bytes,
                                    captureElapsedMs = frameTimestampMs - recordingStartMs
                                )
                            )
                        } else if (!bytes.isEmpty()) {
                            break
                        }
                    }
                    frameIndex++
                    val nextFrameAt = recordingStartMs + (frameIndex * 1000L) / GIF_CAPTURE_FPS
                    val wait = nextFrameAt - SystemClock.elapsedRealtime()
                    if (wait > 0) delay(wait)
                }
            } catch (_: Exception) {
                // La limpieza se ejecuta en el finally
                } finally {
                    if (isRecording && recordingStopState == RecordingStopState.Recording) {
                        withContext(Dispatchers.Main) {
                            stopGifRecording(OwnStopReason.DurationLimit)
                        }
                    }
                }
            }
            captureJob.join()
            finishGifRecording()
        }
    }

    /** Main thread: marks precedence, removes indication and enters GifFinishing. */
    private fun stopGifRecording(reason: OwnStopReason) {
        if (recordingStopState != RecordingStopState.Recording) return
        recordingStopRequestedMs = recordingStopRequestedMs ?: SystemClock.elapsedRealtime()
        recordingDeadline?.let { mainHandler.removeCallbacks(it) }
        recordingDeadline = null
        recordingStopState = requestOwnStop(recordingStopState, reason)
        recordingCloseReason = when (reason) {
            OwnStopReason.DurationLimit -> RecordingCloseReason.DurationLimit
            OwnStopReason.UserStopClick -> RecordingCloseReason.UserStopClick
        }
        isRecording = false
        isFinalizingGif = true
        removeGifRecordingIndicator()
        applyFloatingButtonPresentation(FloatingButtonState.GifFinishing)
    }

    private fun bringFloatingButtonToFront() {
        val button = floatingButtonView ?: return
        if (!button.isAttachedToWindow) return

        val params = button.layoutParams as? WindowManager.LayoutParams ?: return

        try {
            windowManager.removeViewImmediate(button)
            windowManager.addView(button, params)
        } catch (e: Exception) {
            android.util.Log.e(
                "FloatingCaptureService",
                "Cannot bring floating button to front",
                e
            )
        }
    }

    private fun overlayWindowType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE

    /**
     * Adds the non-touchable veil window and starts the countdown clock right away, without
     * waiting for any captured frame. Geometry is resolved once the window has been laid out.
     */
    private fun showGifRecordingIndicator(session: CaptureSession) {
        removeGifRecordingIndicator()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            params.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        val view = GifRecordingIndicatorView(this)
        indicatorResolved = false
        view.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            if (v.width > 0 && v.height > 0 && !indicatorResolved) {
                // Out of the layout pass: the pill window is added from a clean main-thread turn.
                mainHandler.post { resolveGifIndicatorGeometry(session) }
            }
        }
        try {
            windowManager.addView(view, params)
            indicatorView = view

            bringFloatingButtonToFront()
        } catch (e: Exception) {
            android.util.Log.e("FloatingCaptureService", "Cannot show recording indicator", e)
            removeGifRecordingIndicator()
            return
        }

        // If no layout is ever reported, decide with what is measurable (-> unavailable).
        val fallback = Runnable { resolveGifIndicatorGeometry(session) }
        indicatorResolveFallback = fallback
        mainHandler.postDelayed(fallback, 1000L)

        val clock = object : Runnable {
            override fun run() {
                if (indicatorClock !== this) return
                val elapsed = SystemClock.elapsedRealtime() - recordingStartMs
                val time = remainingRecordingTime(elapsed)
                if (time != indicatorShownTime) {
                    indicatorShownTime = time
                    indicatorPillView?.setRecordingTime(time)
                    if (indicatorPillAttached) placeGifPill()
                }
                if (time.secondsRemaining == 0) {
                    stopGifRecording(OwnStopReason.DurationLimit)
                    return
                }
                // Next label change: when remaining drops to (seconds - 1) whole seconds.
                val nextAt = recordingStartMs + GIF_RECORDING_MAX_DURATION_MS -
                    (time.secondsRemaining - 1) * 1000L
                mainHandler.postDelayed(
                    this,
                    (nextAt - SystemClock.elapsedRealtime()).coerceAtLeast(1L)
                )
            }
        }
        indicatorClock = clock
        mainHandler.post(clock)
    }

    /** Measures the veil window once and applies/aborts according to validateGifIndicatorGeometry. */
    private fun resolveGifIndicatorGeometry(session: CaptureSession) {
        val view = indicatorView ?: return
        if (indicatorResolved) return
        indicatorResolved = true
        indicatorResolveFallback?.let { mainHandler.removeCallbacks(it) }
        indicatorResolveFallback = null

        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        val screenNow = IntSize(metrics.widthPixels, metrics.heightPixels)
        val imageNow = imageReader?.let { IntSize(it.width, it.height) } ?: IntSize(0, 0)
        val laidOut = view.width > 0 && view.height > 0
        val location = IntArray(2)
        if (laidOut) view.getLocationOnScreen(location)
        val density = resources.displayMetrics.density
        val area = session.area
        val result = validateGifIndicatorGeometry(
            areaInCaptureImage = IntRect(area.left, area.top, area.right, area.bottom),
            captureImageSizeAtStart = session.captureImageSizeAtStart,
            captureImageSizeNow = imageNow,
            screenSizeAtStart = session.screenSizeAtStart,
            screenSizeNow = screenNow,
            indicatorWindowOriginOnScreen = if (laidOut) IntPoint(location[0], location[1]) else null,
            indicatorWindowSize = if (laidOut) IntSize(view.width, view.height) else null,
            contourWidthPx = (3 * density).toInt().coerceAtLeast(1),
            contourGapPx = (2 * density).toInt().coerceAtLeast(1)
        )
        when (result) {
            is GifIndicatorGeometry.Aligned -> {
                view.setGeometry(result.localArea, result.veilRects, result.contourRects)
                indicatorScreenArea = IntRect(
                    result.localArea.left + location[0],
                    result.localArea.top + location[1],
                    result.localArea.right + location[0],
                    result.localArea.bottom + location[1]
                )
                indicatorScreenSize = screenNow
                indicatorPillView = GifRecordingPillView(this).also {
                    it.setRecordingTime(
                        remainingRecordingTime(SystemClock.elapsedRealtime() - recordingStartMs)
                    )
                }
                placeGifPill()
            }
            is GifIndicatorGeometry.IndicatorUnavailable -> {
                // RF-16: no alignable indication; recording continues unchanged.
                removeGifRecordingIndicator()
            }
            is GifIndicatorGeometry.CropInvalid -> {
                // RF-17: the crop no longer maps to the screen; never save this GIF.
                removeGifRecordingIndicator()
                recordingGeometryValid = false
                recordingDeadline?.let { mainHandler.removeCallbacks(it) }
                recordingDeadline = null
                isRecording = false
            }
        }
    }

    private fun currentButtonBounds(): IntRect {
        val container = floatingButtonView ?: return IntRect(0, 0, 0, 0)
        val params = container.layoutParams as? WindowManager.LayoutParams
            ?: return IntRect(0, 0, 0, 0)
        val size = container.width.takeIf { it > 0 } ?: (56 * resources.displayMetrics.density).toInt()
        return IntRect(params.x, params.y, params.x + size, params.y + size)
    }

    private fun currentCutouts(): List<IntRect> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
        return try {
            windowManager.currentWindowMetrics.windowInsets.displayCutout
                ?.boundingRects
                ?.map { IntRect(it.left, it.top, it.right, it.bottom) }
                ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Computes the pill position from the current button/time and adds, moves or detaches its window. */
    private fun placeGifPill() {
        val pill = indicatorPillView ?: return
        val area = indicatorScreenArea ?: return
        val screen = indicatorScreenSize ?: return
        val (complete, compact) = pill.measurePill(screen.width, screen.height)
        val placement = decideGifPillPlacement(
            selectedArea = area,
            completePillSize = complete,
            compactPillSize = compact,
            screenSize = screen,
            floatingButtonBounds = currentButtonBounds(),
            cutoutExclusions = currentCutouts(),
            outsideGapPx = (4 * resources.displayMetrics.density).toInt()
        )
        val bounds: IntRect = when (placement) {
            is GifPillPlacement.Complete -> { pill.setCompact(false); placement.bounds }
            is GifPillPlacement.Compact -> { pill.setCompact(true); placement.bounds }
            is GifPillPlacement.Omitted -> {
                detachGifPill()
                return
            }
        }
        try {
            val existing = indicatorPillParams
            if (indicatorPillAttached && existing != null) {
                existing.x = bounds.left
                existing.y = bounds.top
                windowManager.updateViewLayout(pill, existing)
            } else {
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    overlayWindowType(),
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                    x = bounds.left
                    y = bounds.top
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                windowManager.addView(pill, params)
                indicatorPillParams = params
                indicatorPillAttached = true
            }
        } catch (e: Exception) {
            android.util.Log.e("FloatingCaptureService", "Cannot place recording pill", e)
            detachGifPill()
        }
    }

    /** Removes only the pill window; veil and contour stay. */
    private fun detachGifPill() {
        val pill = indicatorPillView
        val wasAttached = indicatorPillAttached
        indicatorPillAttached = false
        indicatorPillParams = null
        if (pill != null && wasAttached) {
            try {
                windowManager.removeView(pill)
            } catch (_: IllegalArgumentException) {
                // Already detached.
            }
        }
    }

    /** Idempotent: cancels the clock and removes every indicator window; safe from any state. */
    private fun removeGifRecordingIndicator() {
        indicatorClock?.let { mainHandler.removeCallbacks(it) }
        indicatorClock = null
        indicatorResolveFallback?.let { mainHandler.removeCallbacks(it) }
        indicatorResolveFallback = null
        detachGifPill()
        val view = indicatorView
        indicatorView = null
        indicatorPillView = null
        indicatorScreenArea = null
        indicatorScreenSize = null
        indicatorShownTime = null
        indicatorResolved = true
        if (view != null) {
            try {
                windowManager.removeView(view)
            } catch (_: IllegalArgumentException) {
                // Already detached.
            }
        }
    }

    private suspend fun finishGifRecording() {
        isRecording = false
        val stopState = recordingStopState
        val closeReason = recordingCloseReason ?: RecordingCloseReason.DurationLimit

        // The capture loop has ended, so no more frames can be acquired. UI and projection cleanup
        // deliberately complete before any encoding or persistence work starts.
        try {
            withContext(Dispatchers.Main) {
                removeGifRecordingIndicator()
                if (stopState is RecordingStopState.OwnStopRequested) {
                    isFinalizingGif = true
                    applyFloatingButtonPresentation(FloatingButtonState.GifFinishing)
                }
                releaseProjectionResources()
                revertToSpecialUse()
            }
        } catch (_: Exception) {
            // onDestroy performs the same idempotent resource cleanup.
        }

        val frames = recordingFrames.toList()
        recordingFrames.clear()
        val disposition = resolveRecordingCloseDisposition(
            stopState = stopState,
            closeReason = closeReason,
            framesCount = frames.size,
            allFramesIdentical = frames.isNotEmpty() && allByteFramesIdentical(frames.map { it.bytes }),
            geometryValid = recordingGeometryValid
        )
        if (disposition is RecordingCloseDisposition.Discard) {
            cleanupAfterGif(recordingDiscardMessage(disposition))
            return
        }

        val recordingDurationMs = (
            (recordingStopRequestedMs ?: (recordingStartMs + MAX_GIF_DURATION_MS)) - recordingStartMs
        ).coerceIn(0L, MAX_GIF_DURATION_MS)
        val frameDurationsMs = calculateFrameDurationsMs(
            captureInstantsMs = frames.map { it.captureElapsedMs },
            totalDurationMs = recordingDurationMs
        )

        var savedFile: File? = null
        var insertedStickerId: Long? = null
        try {
            withTimeout(ANIMATED_WEBP_TIME_BUDGET_MS) {
                currentCoroutineContext().ensureActive()
                val encoder = AnimatedWebpEncoder(
                    writer = AureusAppsAnimatedWebpWriter(this@FloatingCaptureService)
                )
                val encodingContext = currentCoroutineContext()
                val encoding = encoder.encodeCompressedOptimized(
                    frames = frames.map { it.bytes },
                    frameDurationsMs = frameDurationsMs,
                    timeBudgetMs = ANIMATED_WEBP_TIME_BUDGET_MS,
                    currentTimeMs = SystemClock::elapsedRealtime,
                    isCancelled = { gifSaveCancelled || !encodingContext.isActive }
                )
                if (gifSaveCancelled) throw CancellationException("GIF save cancelled")
                if (encoding !is OptimizedWebpEncodingResult.Success) {
                    // Every non-success result maps to exactly one text; only success maps to null.
                    cleanupAfterGif(checkNotNull(optimizedEncodingFailureMessage(encoding)))
                    return@withTimeout
                }
                val bytes = encoding.bytes

                currentCoroutineContext().ensureActive()
                savedFile = ImageUtils.saveStickerToFile(
                    this@FloatingCaptureService,
                    bytes,
                    "animated"
                )
                val finalFile = savedFile ?: throw IllegalStateException("GIF file was not created")
                if (!finalFile.exists() || finalFile.length() <= 0L) {
                    throw IllegalStateException("GIF file was not written")
                }

                val inspection = inspectAnimatedWebp(bytes)
                val decodeCheck = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    decodeAnimatedWebp(finalFile)
                } else {
                    DecodeCheck.NOT_APPLICABLE
                }
                if (saveDisposition(inspection, decodeCheck) == SaveDisposition.DISCARD) {
                    deleteFileSafely(finalFile)
                    savedFile = null
                    cleanupAfterGif("No se pudo generar un GIF con movimiento")
                    return@withTimeout
                }

                currentCoroutineContext().ensureActive()
                val db = StickerLabDatabase.getInstance(this@FloatingCaptureService)
                insertedStickerId = db.stickerDao().insertSticker(
                    CapturedSticker(
                        filePath = finalFile.absolutePath,
                        originalWidth = 512,
                        originalHeight = 512,
                        isAnimated = true,
                        emojis = "✨",
                        packId = null
                    )
                )
                currentCoroutineContext().ensureActive()
                cleanupAfterGif("¡GIF capturado y guardado en StickerLab!")
            }
        } catch (_: TimeoutCancellationException) {
            rollbackGifSave(savedFile, insertedStickerId)
            cleanupAfterGif("Tiempo de procesamiento excedido")
        } catch (_: CancellationException) {
            rollbackGifSave(savedFile, insertedStickerId)
            if (!gifSaveCancelled && !isStopping) {
                cleanupAfterGif("Captura cancelada")
            }
        } catch (_: Exception) {
            rollbackGifSave(savedFile, insertedStickerId)
            cleanupAfterGif("No se pudo guardar el GIF")
        }
    }

    private suspend fun rollbackGifSave(file: File?, insertedStickerId: Long?) {
        withContext(NonCancellable) {
            insertedStickerId?.let { stickerId ->
                try {
                    StickerLabDatabase.getInstance(this@FloatingCaptureService)
                        .stickerDao()
                        .deleteStickerById(stickerId)
                } catch (e: Exception) {
                    android.util.Log.e("FloatingCaptureService", "Cannot roll back GIF record", e)
                }
            }
            file?.let(::deleteFileSafely)
        }
    }

    private fun deleteFileSafely(file: File) {
        try {
            if (file.exists()) file.delete()
        } catch (e: Exception) {
            android.util.Log.w("FloatingCaptureService", "Cannot delete GIF file", e)
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decodeAnimatedWebp(file: File): DecodeCheck =
        try {
            val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(file))
            if (drawable is AnimatedImageDrawable) DecodeCheck.CONFIRMED_ANIMATED else DecodeCheck.FAILED
        } catch (e: Exception) {
            DecodeCheck.FAILED
        }

    private suspend fun cleanupAfterGif(message: String) {
        withContext(Dispatchers.Main) {
            try {
                removeGifRecordingIndicator()
                removeDiscardZone()
                // Projection release already happened before encoding; this call is an idempotent guard.
                releaseProjectionResources()
                revertToSpecialUse()
                pendingSession = null
                isCaptureInProgress = false
                recordingJob = null
                recordingDeadline?.let { mainHandler.removeCallbacks(it) }
                recordingDeadline = null
                recordingStopState = RecordingStopState.Idle
                recordingCloseReason = null
                recordingStopRequestedMs = null
                recordingGeometryValid = true
                isFinalizingGif = false
                gifSaveCancelled = false
                if (!isStopping) {
                    floatingButtonView?.visibility = View.VISIBLE
                    applyFloatingButtonPresentation(FloatingButtonState.Available)
                    Toast.makeText(this@FloatingCaptureService, message, Toast.LENGTH_SHORT).show()
                }
            } finally {
                // Last assignment: the state only returns to Available once cleanup is complete.
                isFinalizingGif = false
            }
        }
    }

    /** Idempotent; unregisters before stop() to prevent callback recursion. */
    private fun releaseProjectionResources(stopProjection: Boolean = true) {
        val display = virtualDisplay
        val reader = imageReader
        val projection = mediaProjection
        val callback = mediaProjectionCallback
        virtualDisplay = null
        imageReader = null
        mediaProjection = null
        mediaProjectionCallback = null

        try {
            display?.release()
        } catch (_: Exception) {
            // Already released.
        }
        try {
            reader?.close()
        } catch (_: Exception) {
            // Already closed.
        }
        if (projection != null && callback != null) {
            try {
                projection.unregisterCallback(callback)
            } catch (_: Exception) {
                // The callback may already have been detached by the system.
            }
        }
        if (stopProjection && projection != null) {
            try {
                projection.stop()
            } catch (_: Exception) {
                // The platform may already have stopped the projection.
            }
        }
    }

    private suspend fun saveStickerFromCrop(croppedBitmap: Bitmap) {
        withContext(Dispatchers.IO) {
            var savedFile: java.io.File? = null
            try {
                val processedWebpBytes = ImageUtils.processStickerBitmap(croppedBitmap)
                savedFile = ImageUtils.saveStickerToFile(
                    this@FloatingCaptureService,
                    processedWebpBytes,
                    "captured"
                )

                val db = StickerLabDatabase.getInstance(this@FloatingCaptureService)
                val sticker = CapturedSticker(
                    filePath = savedFile.absolutePath,
                    originalWidth = croppedBitmap.width,
                    originalHeight = croppedBitmap.height,
                    isAnimated = false,
                    emojis = "✨",
                    packId = null
                )
                db.stickerDao().insertSticker(sticker)

                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@FloatingCaptureService,
                        "¡Sticker capturado y guardado en StickerLab!",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (_: Exception) {
                savedFile?.let {
                    if (it.exists()) it.delete()
                }
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@FloatingCaptureService,
                        "No se pudo generar la captura",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        closeRequestActivity()
        _isRunning.value = false
        removeGifRecordingIndicator()
        recordingDeadline?.let { mainHandler.removeCallbacks(it) }
        recordingDeadline = null
        removeDiscardZone()
        floatingButtonView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
                // Already detached.
            }
            floatingButtonView = null
            floatingButtonIconView = null
            floatingButtonLoaderView = null
        }
        try {
            removeCropOverlay()
        } catch (_: Exception) {
            cropOverlayView = null
        }
        pendingSession = null
        isAuthorizationPending = false

        recordingJob?.cancel()
        recordingJob = null
        serviceScope.cancel()
        isRecording = false
        recordingStopState = RecordingStopState.Idle
        recordingCloseReason = null
        recordingStopRequestedMs = null
        recordingGeometryValid = true
        isFinalizingGif = false
        isCaptureInProgress = false
        pendingCaptureType = null
        isSessionUiActive = false
        recordingFrames.clear()
        removeTypeSelectionOverlay()

        releaseProjectionResources()
    }
}

