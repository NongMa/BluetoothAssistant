package com.btassistant.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.btassistant.app.R
import com.btassistant.app.bluetooth.BluetoothRepository

/** Keeps an active SPP or BLE connection alive and provides a persistent status notification. */
class ConnectionForegroundService : Service() {

    companion object {
        private const val CHANNEL_ID = "bt_connection"
        private const val NOTIFICATION_ID = 2026
        private const val ACTION_EXTRA = "com.btassistant.app.ACTION_DISCONNECT"

        fun start(context: Context, deviceName: String, kind: String) {
            val intent = Intent(context, ConnectionForegroundService::class.java).apply {
                putExtra("device_name", deviceName)
                putExtra("kind", kind)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ConnectionForegroundService::class.java))
        }
    }

    private val disconnectReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == ACTION_EXTRA) {
                BluetoothRepository.get(context).disconnectAll()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        ContextCompat.registerReceiver(
            this,
            disconnectReceiver,
            IntentFilter(ACTION_EXTRA),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val name = intent?.getStringExtra("device_name") ?: "蓝牙设备"
        val kind = intent?.getStringExtra("kind") ?: "SPP"
        startForeground(NOTIFICATION_ID, buildNotification(name, kind))
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        unregisterReceiver(disconnectReceiver)
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.channel_connection),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.channel_connection_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(deviceName: String, kind: String): Notification {
        val actionIntent = Intent(ACTION_EXTRA).setPackage(packageName)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pendingIntent = PendingIntent.getBroadcast(this, 0, actionIntent, flags)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.notification_connected, "$kind · $deviceName"))
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.notification_disconnect),
                pendingIntent,
            )
            .build()
    }
}
