package dev.cybersentinel.transcript;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import android.telephony.TelephonyManager;

/** Optional call-state shortcut. Never starts a session, connects or reads a number. */
public final class CallReminder extends BroadcastReceiver {
    private static final String CHANNEL = "sim-call-reminders";
    private static final int ID = 5701;

    static boolean enabled(Context context) {
        return context.getSharedPreferences(CHANNEL, Context.MODE_PRIVATE).getBoolean("enabled", false);
    }
    static void enable(Context context, boolean enabled) {
        context.getSharedPreferences(CHANNEL, Context.MODE_PRIVATE).edit().putBoolean("enabled", enabled).apply();
        if (!enabled) cancel(context);
    }
    static void cancel(Context context) {
        context.getSystemService(NotificationManager.class).cancel(ID);
    }
    static boolean available(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        NotificationChannel channel = manager.getNotificationChannel(CHANNEL);
        return context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
            && (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
            && manager.areNotificationsEnabled()
            && (channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE);
    }
    @Override public void onReceive(Context context, Intent intent) {
        if (!TelephonyManager.ACTION_PHONE_STATE_CHANGED.equals(intent.getAction())) return;
        if (!enabled(context) || !available(context)
                || !TelephonyManager.EXTRA_STATE_OFFHOOK.equals(intent.getStringExtra(TelephonyManager.EXTRA_STATE))) {
            cancel(context);
            return;
        }
        if (TestMessages.screen != null && TestMessages.screen.isChecking()) return;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, "SIM call reminders", NotificationManager.IMPORTANCE_HIGH));
        boolean ready = PhoneLink.ready();
        boolean canReconnect = PhoneLink.canReconnect(context);
        Intent open = new Intent(context, PairActivity.class).putExtra("fromCall", true);
        PendingIntent tap = PendingIntent.getActivity(context, ID, open,
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification notification = new Notification.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(canReconnect ? "Check this call for scams?" : "Live SIM check needs setup")
            .setContentText(ready ? "Tap to confirm consent after the call connects." :
                canReconnect ? "Tap to reconnect and confirm consent." : "Tap to pair this phone.")
            .setVisibility(Notification.VISIBILITY_SECRET)
            .setOnlyAlertOnce(true).setAutoCancel(true).setContentIntent(tap).build();
        try { manager.notify(ID, notification); } catch (SecurityException ignored) { /* Permission revoked. */ }
    }
}
