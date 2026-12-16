package com.yize.ardenai;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public class ReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String text = intent.getStringExtra("text");
        if (text == null) text = "提醒时间到";
        NotificationManager nm = (NotificationManager)
                context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(
                    "arden_reminders", "Arden 提醒", NotificationManager.IMPORTANCE_HIGH));
        }
        android.app.Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new android.app.Notification.Builder(context, "arden_reminders")
                : new android.app.Notification.Builder(context);
        builder.setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Arden AI 提醒")
                .setContentText(text)
                .setAutoCancel(true);
        try {
            nm.notify((int) (System.currentTimeMillis() % 100000), builder.build());
        } catch (SecurityException ignored) { }
    }
}
