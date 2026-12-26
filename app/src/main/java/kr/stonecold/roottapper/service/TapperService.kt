package kr.stonecold.roottapper.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import androidx.core.graphics.toColorInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kr.stonecold.roottapper.MainActivity
import kr.stonecold.roottapper.R
import kr.stonecold.roottapper.data.TapConfigRepository
import kr.stonecold.roottapper.model.TapPoint
import kr.stonecold.roottapper.model.TapperStatus
import kr.stonecold.roottapper.root.RootTapExecutor

class TapperService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val rootExecutor = RootTapExecutor()

    private var windowManager: WindowManager? = null
    private var floatingButton: TextView? = null
    private var floatingControls: View? = null
    private var tapJob: Job? = null
    private var pickerView: View? = null
    private var pickerButton: Button? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startTapper()
            ACTION_STOP -> stopTapper()
            ACTION_PICK -> startPicker()
        }
        return START_NOT_STICKY
    }

    private fun startTapper() {
        if (_status.value != TapperStatus.IDLE) return

        _errorMessage.value = null
        startForegroundCompat(buildNotification("일시 중지"))
        _status.value = TapperStatus.PAUSED
        TapperTileService.requestUpdate(this)
        showFloatingButton()

        val config = TapConfigRepository(this).config.value
        val activePoints = config.points.take(config.count)

        tapJob?.cancel()
        tapJob = serviceScope.launch(Dispatchers.IO) {
            if (!rootExecutor.ensureStarted()) {
                _errorMessage.value = "루트(su) 권한을 획득할 수 없습니다."
                serviceScope.launch { stopTapper() }
                return@launch
            }

            var index = 0
            while (isActive && _status.value != TapperStatus.IDLE) {
                if (_status.value == TapperStatus.RUNNING && activePoints.isNotEmpty()) {
                    val point = activePoints[index % activePoints.size]
                    val ok = rootExecutor.tap(point.x, point.y)
                    if (!ok) {
                        _errorMessage.value = "루트 터치 명령 실행에 실패했습니다."
                        serviceScope.launch { stopTapper() }
                        break
                    }
                    index = (index + 1) % activePoints.size
                }
                delay(config.intervalMs)
            }
        }
    }

    private fun startPicker() {
        if (_status.value != TapperStatus.IDLE || pickerView != null) return
        startForegroundCompat(buildNotification("좌표 선택 중"))
        val repository = TapConfigRepository(this)
        val profileId = repository.state.value.selectedId
        var config = repository.state.value.selected.config
        var index = 0
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val location = IntArray(2)
        val overlay = object : View(this) {
            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                paint.color = Color.argb(65, 0, 0, 0)
                canvas.drawColor(paint.color)
                getLocationOnScreen(location)
                config.points.forEachIndexed { pointIndex, point ->
                    val x = (point.x - location[0]).toFloat()
                    val y = (point.y - location[1]).toFloat()
                    paint.color = if (pointIndex == index) Color.YELLOW else Color.CYAN
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 4f
                    canvas.drawCircle(x, y, 25f, paint)
                    paint.style = Paint.Style.FILL
                    paint.textSize = 30f
                    canvas.drawText("${pointIndex + 1}", x + 28f, y, paint)
                }
            }
            override fun onTouchEvent(event: MotionEvent): Boolean {
                if (event.action == MotionEvent.ACTION_UP) {
                    val points = config.points.toMutableList()
                    points[index] = TapPoint(event.rawX.toInt(), event.rawY.toInt())
                    config = config.copy(points = points)
                    repository.updateConfig(config, profileId)
                    index = (index + 1) % config.count
                    pickerButton?.text = getString(R.string.picker_progress, index + 1)
                    invalidate()
                    performClick()
                }
                return true
            }
            override fun performClick(): Boolean { super.performClick(); return true }
        }
        pickerView = overlay
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.START }
        windowManager?.addView(overlay, params)
        pickerButton = Button(this).apply {
            text = getString(R.string.picker_progress, 1)
            setOnClickListener {
                startActivity(Intent(this@TapperService, MainActivity::class.java).apply {
                    action = ACTION_RETURN_FROM_PICKER
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                })
                stopTapper()
            }
        }
        val buttonParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.END; y = 120 }
        windowManager?.addView(pickerButton, buttonParams)
    }

    private fun removePicker() {
        pickerButton?.let { runCatching { windowManager?.removeView(it) }.onFailure { error -> android.util.Log.w("RootTapper", "Failed to remove picker view", error) } }
        pickerView?.let { runCatching { windowManager?.removeView(it) }.onFailure { error -> android.util.Log.w("RootTapper", "Failed to remove picker view", error) } }
        pickerButton = null
        pickerView = null
    }

    private fun togglePauseResume() {
        val next = when (_status.value) {
            TapperStatus.RUNNING -> TapperStatus.PAUSED
            TapperStatus.PAUSED -> TapperStatus.RUNNING
            TapperStatus.IDLE -> TapperStatus.IDLE
        }
        _status.value = next
        TapperTileService.requestUpdate(this)
        updateFloatingButtonAppearance()
        updateNotification(next.label)
    }

    private fun stopTapper() {
        tapJob?.cancel()
        tapJob = null
        rootExecutor.close()
        removeFloatingButton()
        removePicker()
        _status.value = TapperStatus.IDLE
        TapperTileService.requestUpdate(this)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun showFloatingButton() {
        if (floatingControls != null) return

        fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()
        fun control(label: String) = TextView(this).apply {
            text = label
            textSize = 14f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            minHeight = dp(48)
            setPadding(dp(16), 0, dp(16), 0)
            isClickable = true
            isFocusable = true
        }
        val button = control("▶  시작").apply {
            setOnClickListener { togglePauseResume() }
        }
        val stopButton = control("■  종료").apply {
            setTextColor("#FECACA".toColorInt())
            contentDescription = "자동 터치 종료"
            setOnClickListener { stopTapper() }
        }
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(28).toFloat()
                setColor("#E6222632".toColorInt())
                setStroke(dp(1), "#596474".toColorInt())
            }
            elevation = dp(8).toFloat()
            addView(button)
            addView(stopButton)
        }
        floatingButton = button
        floatingControls = controls
        updateFloatingButtonAppearance()

        val positionPrefs = getSharedPreferences("floating_position", Context.MODE_PRIVATE)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = positionPrefs.getInt("x", 24)
            y = positionPrefs.getInt("y", 120)
        }
        fun clampPosition() {
            val bounds = windowManager?.currentWindowMetrics?.bounds ?: return
            params.x = params.x.coerceIn(0, (bounds.width() - controls.width).coerceAtLeast(0))
            params.y = params.y.coerceIn(0, (bounds.height() - controls.height).coerceAtLeast(0))
        }
        controls.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val oldX = params.x
            val oldY = params.y
            clampPosition()
            if (oldX != params.x || oldY != params.y) windowManager?.updateViewLayout(controls, params)
        }
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        fun enableDrag(view: View) {
            var downX = 0f
            var downY = 0f
            var startX = 0
            var startY = 0
            var moved = false
            view.setOnTouchListener { touched, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = event.rawX
                        downY = event.rawY
                        startX = params.x
                        startY = params.y
                        moved = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.rawX - downX
                        val dy = event.rawY - downY
                        if (abs(dx) > touchSlop || abs(dy) > touchSlop) moved = true
                        if (moved && _status.value == TapperStatus.PAUSED) {
                            params.x = startX + dx.toInt()
                            params.y = startY + dy.toInt()
                            clampPosition()
                            windowManager?.updateViewLayout(controls, params)
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved) {
                            touched.performClick()
                        } else if (_status.value == TapperStatus.PAUSED) {
                            positionPrefs.edit { putInt("x", params.x); putInt("y", params.y) }
                        }
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> true
                    else -> false
                }
            }
        }
        enableDrag(button)
        enableDrag(stopButton)
        windowManager?.addView(controls, params)
    }

    private fun updateFloatingButtonAppearance() {
        val button = floatingButton ?: return
        val isPaused = _status.value == TapperStatus.PAUSED
        button.text = if (isPaused) "▶  시작" else "Ⅱ  일시정지"
        button.contentDescription = if (isPaused) "자동 터치 시작" else "자동 터치 일시정지"
        button.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 24f * resources.displayMetrics.density
            setColor(if (isPaused) "#2563EB".toColorInt() else "#B45309".toColorInt())
        }
    }

    private fun removeFloatingButton() {
        floatingControls?.let { view ->
            runCatching { windowManager?.removeView(view) }.onFailure { error -> android.util.Log.w("RootTapper", "Failed to remove floating controls", error) }
        }
        floatingControls = null
        floatingButton = null
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Root Tapper 실행 상태",
            NotificationManager.IMPORTANCE_LOW,
        )
        manager.createNotificationChannel(channel)
    }

    private fun updateNotification(statusText: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(statusText))
    }

    private fun buildNotification(statusText: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("상태: $statusText (플로팅 버튼에서 종료 가능)")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        tapJob?.cancel()
        rootExecutor.close()
        removeFloatingButton()
        removePicker()
        _status.value = TapperStatus.IDLE
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "kr.stonecold.roottapper.action.START"
        const val ACTION_PICK = "kr.stonecold.roottapper.action.PICK"
        const val ACTION_STOP = "kr.stonecold.roottapper.action.STOP"
        const val ACTION_RETURN_FROM_PICKER = "kr.stonecold.roottapper.action.RETURN_FROM_PICKER"
        private const val CHANNEL_ID = "root_tapper_channel"
        private const val NOTIFICATION_ID = 1001

        private val _status = MutableStateFlow(TapperStatus.IDLE)
        val status: StateFlow<TapperStatus> = _status.asStateFlow()

        private val _errorMessage = MutableStateFlow<String?>(null)
        val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, TapperService::class.java).apply {
                action = ACTION_START
            }
            context.startForegroundService(intent)
        }

        fun pick(context: Context) {
            context.startForegroundService(Intent(context, TapperService::class.java).setAction(ACTION_PICK))
        }

        fun stop(context: Context) {
            val intent = Intent(context, TapperService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
