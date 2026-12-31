package com.volcanologist.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.volcanologist.app.MainActivity
import com.volcanologist.app.VolcanologistApp
import com.volcanologist.app.engine.ExecutionPhase
import com.volcanologist.app.engine.RecipeExecutionEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Foreground Service (connectedDevice) that prevents Samsung One UI from killing BLE
 * communication or air-pump timers when the screen is locked or app is backgrounded.
 */
class VolcanoForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val runtime = (application as VolcanologistApp).runtime

        when (intent?.action) {
            ACTION_STOP_BAG_FULL -> {
                runtime.executionEngine.stopBagFull()
                updateNotification(
                    title = "Volcanologist — Pump Stopped",
                    text = runtime.executionEngine.state.value.statusMessage,
                    showStopAction = false,
                )
                return START_NOT_STICKY
            }

            ACTION_STOP_SERVICE -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val initialNotification = buildNotification(
            title = "Volcanologist BLE Active",
            text = "Keeping Bluetooth & recipe timer alive in background",
            showStopAction = runtime.executionEngine.state.value.isRunning,
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                initialNotification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
            )
        } else {
            startForeground(NOTIFICATION_ID, initialNotification)
        }

        observeRuntimeState(runtime)
        return START_STICKY
    }

    private fun observeRuntimeState(runtime: com.volcanologist.app.VolcanoRuntime) {
        serviceScope.launch {
            combine(
                runtime.deviceState,
                runtime.executionEngine.state,
            ) { dev, exec -> dev to exec }.collect { (dev, exec) ->
                val tempStr = String.format(Locale.US, "%.1f°C / %d°C", dev.currentTempC, dev.targetTempC)
                val title = when (exec.phase) {
                    ExecutionPhase.HEATING -> "Heating · $tempStr"
                    ExecutionPhase.WAITING -> "Soaking · ${RecipeExecutionEngine.formatSec(exec.currentStepRemainingSec)}s left"
                    ExecutionPhase.PUMPING -> "Filling Bag · ${RecipeExecutionEngine.formatSec(exec.accumulatedPumpSec)}s pumped"
                    ExecutionPhase.DISCONNECTED_ALERT -> "⚠️ BLE Disconnected!"
                    ExecutionPhase.COMPLETED -> "Bag Complete · ${exec.recipeName}"
                    ExecutionPhase.STOPPED -> "Stopped · $tempStr"
                    ExecutionPhase.IDLE -> "Volcano Connected · $tempStr"
                }
                val text = if (exec.isRunning || exec.phase == ExecutionPhase.COMPLETED || exec.phase == ExecutionPhase.STOPPED) {
                    exec.statusMessage
                } else {
                    "Tap to return to dashboard"
                }
                updateNotification(
                    title = title,
                    text = text,
                    showStopAction = exec.isRunning || dev.pumpOn,
                )
            }
        }
    }

    private fun updateNotification(title: String, text: String, showStopAction: Boolean) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(title, text, showStopAction))
    }

    private fun buildNotification(
        title: String,
        text: String,
        showStopAction: Boolean,
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(contentPendingIntent)

        if (showStopAction) {
            val stopIntent = Intent(this, VolcanoForegroundService::class.java).apply {
                action = ACTION_STOP_BAG_FULL
            }
            val stopPendingIntent = PendingIntent.getService(
                this,
                1,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(
                android.R.drawable.ic_media_pause,
                "Stop (Bag Full)",
                stopPendingIntent,
            )
        }

        return builder.build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Volcano BLE & Recipe Control",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Maintains Volcano Hybrid BLE connection and displays live heating & bag-fill progress"
        }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "volcano_ble_control_channel"
        const val NOTIFICATION_ID = 1011
        const val ACTION_START = "com.volcanologist.app.action.START"
        const val ACTION_STOP_BAG_FULL = "com.volcanologist.app.action.STOP_BAG_FULL"
        const val ACTION_STOP_SERVICE = "com.volcanologist.app.action.STOP_SERVICE"

        fun start(context: Context) {
            val intent = Intent(context, VolcanoForegroundService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, VolcanoForegroundService::class.java).apply {
                action = ACTION_STOP_SERVICE
            }
            context.startService(intent)
        }
    }
}
