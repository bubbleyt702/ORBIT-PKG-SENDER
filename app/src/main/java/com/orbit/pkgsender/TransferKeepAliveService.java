package com.orbit.pkgsender;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import androidx.core.app.NotificationCompat;

public class TransferKeepAliveService extends Service {
    public static final String ACTION_START = "com.orbit.pkgsender.action.START_TRANSFER";
    public static final String ACTION_STOP = "com.orbit.pkgsender.action.STOP_TRANSFER";
    private static final String CHANNEL_ID = "orbit_transfer";
    private static final int NOTIFICATION_ID = 4101;

    public static void start(Context context, String fileName) {
        Intent intent = new Intent(context, TransferKeepAliveService.class);
        intent.setAction(ACTION_START);
        intent.putExtra("file_name", fileName == null ? "PKG transfer" : fileName);
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent);
        else context.startService(intent);
    }

    public static void stop(Context context) {
        Intent intent = new Intent(context, TransferKeepAliveService.class);
        intent.setAction(ACTION_STOP);
        context.startService(intent);
    }

    private void ensureChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "ORBIT transfers", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Keeps the local PKG server available while the PS4 downloads a package.");
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification(String fileName) {
        return new NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("ORBIT transfer active")
            .setContentText("Serving " + fileName + " to your PS4. Keep Wi-Fi connected.")
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        ensureChannel();
        String fileName = intent == null ? "PKG transfer" : intent.getStringExtra("file_name");
        if (fileName == null || fileName.isEmpty()) fileName = "PKG transfer";
        startForeground(NOTIFICATION_ID, buildNotification(fileName));
        return START_STICKY;
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}