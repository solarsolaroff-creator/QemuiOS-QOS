package qos.emu;
import android.app.*;
import android.content.Intent;
import android.os.*;

public class Keep extends Service {
    PowerManager.WakeLock lock;
    static Notification note(Service c, String text) {
        return new Notification.Builder(c, "work").setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("QemuiOS").setContentText(text).setOnlyAlertOnce(true)
            .setContentIntent(PendingIntent.getActivity(c, 0, new Intent(c, Main.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)).build();
    }
    static Keep self;
    static void update(String text) { Keep k = self; if (k != null) k.getSystemService(NotificationManager.class).notify(1, note(k, text)); }
    @Override public int onStartCommand(Intent i, int flags, int id) {
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("work", "Работа эмулятора", NotificationManager.IMPORTANCE_LOW));
        startForeground(1, note(this, "Подготовка"));
        self = this;
        if (lock == null) { lock = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "qos:work"); lock.acquire(3600000); }
        return START_NOT_STICKY;
    }
    @Override public void onDestroy() { self = null; if (lock != null && lock.isHeld()) lock.release(); }
    public void onTimeout(int id, int type) { stopSelf(); }
    @Override public IBinder onBind(Intent i) { return null; }
}
