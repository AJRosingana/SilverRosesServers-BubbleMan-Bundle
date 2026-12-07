package com.example.bubble

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.R

sealed interface BubbleLaunchResult {
    data class Posted(val bubblesEnabledInSystem: Boolean) : BubbleLaunchResult
    data object PermissionRequired : BubbleLaunchResult
    data class Failed(val reason: String) : BubbleLaunchResult
}

object BubbleNotificationHelper {

    private const val CHANNEL_ID = "bubblescope_isolated_bubble_channel"
    private const val SHORTCUT_ID = "bubblescope_sandbox_shortcut"
    private const val NOTIFICATION_ID = 4091
    const val EXTRA_LOWER_PERMISSIVE = "extra_lower_permissive_env"

    fun isNotificationsGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @Suppress("DEPRECATION")
    fun areSystemBubblesEnabled(context: Context): Boolean {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                manager.bubblePreference != NotificationManager.BUBBLE_PREFERENCE_NONE
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                manager.areBubblesAllowed()
            }
            else -> false
        }
    }

    fun ensureBubbleChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.bubble_channel_name),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = context.getString(R.string.bubble_channel_desc)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        setAllowBubbles(true)
                    }
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun launchSystemBubble(context: Context): BubbleLaunchResult {
        if (!isNotificationsGranted(context)) {
            return BubbleLaunchResult.PermissionRequired
        }

        return try {
            ensureBubbleChannel(context)

            val icon = IconCompat.createWithResource(context, R.drawable.ic_bubble_badge)
            val sandboxPerson = Person.Builder()
                .setName(context.getString(R.string.bubble_person_name))
                .setIcon(icon)
                .setImportant(true)
                .build()

            val bubbleIntent = Intent(context, BubbleSurfaceActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                putExtra(EXTRA_LOWER_PERMISSIVE, true)
            }

            // Android Bubbles API requires a mutable PendingIntent on API 31+
            val pendingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }

            val bubblePendingIntent = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                bubbleIntent,
                pendingFlags,
            )

            // Publish long-lived dynamic shortcut required by Android 11+ Bubbles
            val shortcut = ShortcutInfoCompat.Builder(context, SHORTCUT_ID)
                .setShortLabel(context.getString(R.string.bubble_shortcut_label))
                .setLongLived(true)
                .setIcon(icon)
                .setPerson(sandboxPerson)
                .setIntent(bubbleIntent)
                .build()
            ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)

            val bubbleMetadata = NotificationCompat.BubbleMetadata.Builder(
                bubblePendingIntent,
                icon,
            )
                .setDesiredHeight(560)
                .setAutoExpandBubble(true)
                .setSuppressNotification(false)
                .build()

            val messagingStyle = NotificationCompat.MessagingStyle(sandboxPerson)
                .setConversationTitle(context.getString(R.string.bubble_notification_title))
                .addMessage(
                    context.getString(R.string.bubble_notification_text),
                    System.currentTimeMillis(),
                    sandboxPerson,
                )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_bubble_badge)
                .setContentTitle(context.getString(R.string.bubble_notification_title))
                .setContentText(context.getString(R.string.bubble_notification_text))
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setShortcutId(SHORTCUT_ID)
                .setStyle(messagingStyle)
                .setBubbleMetadata(bubbleMetadata)
                .setContentIntent(bubblePendingIntent)
                .addPerson(sandboxPerson)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(false)
                .build()

            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            BubbleLaunchResult.Posted(bubblesEnabledInSystem = areSystemBubblesEnabled(context))
        } catch (se: SecurityException) {
            BubbleLaunchResult.PermissionRequired
        } catch (t: Throwable) {
            BubbleLaunchResult.Failed(t.message ?: "Unable to post Bubble notification")
        }
    }

    fun openIsolatedBubbleWindow(context: Context, launchAdjacent: Boolean) {
        val intent = Intent(context, BubbleSurfaceActivity::class.java).apply {
            putExtra(EXTRA_LOWER_PERMISSIVE, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
            if (launchAdjacent) {
                addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
            }
        }
        context.startActivity(intent)
    }

    fun openSystemBubbleSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.ACTION_APP_NOTIFICATION_BUBBLE_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }
}
