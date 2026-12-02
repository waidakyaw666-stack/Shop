package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class ShopNotificationManager(context: Context) {
    private val appContext = context.applicationContext

    init {
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val orderChannel = NotificationChannel(
                CHANNEL_ORDER_UPDATES,
                "Order Status Updates",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Real-time updates when your A&K Mobile Shop order is confirmed, packed, shipped, or delivered."
            }
            val promoChannel = NotificationChannel(
                CHANNEL_PROMO_OFFERS,
                "Promotional Offers & Discounts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Special discount events, flash sales, and promo codes from A&K Mobile Shop."
            }
            manager.createNotificationChannel(orderChannel)
            manager.createNotificationChannel(promoChannel)
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showOrderAlert(orderId: String, title: String, body: String) {
        postNotification(
            channelId = CHANNEL_ORDER_UPDATES,
            notificationId = ("order_$orderId").hashCode(),
            title = title,
            body = body
        )
    }

    fun showPromoAlert(promoId: String, title: String, body: String) {
        postNotification(
            channelId = CHANNEL_PROMO_OFFERS,
            notificationId = ("promo_$promoId").hashCode(),
            title = title,
            body = body
        )
    }

    private fun postNotification(
        channelId: String,
        notificationId: Int,
        title: String,
        body: String
    ) {
        if (!hasNotificationPermission()) return
        val launchIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(appContext, channelId)
            .setSmallIcon(R.drawable.ic_stat_shop)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        try {
            NotificationManagerCompat.from(appContext).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
            // Permission revoked at runtime; handled gracefully without crashing
        }
    }

    companion object {
        const val CHANNEL_ORDER_UPDATES = "ak_order_updates"
        const val CHANNEL_PROMO_OFFERS = "ak_promo_offers"
    }
}
