package com.changjiu.elderlauncher;

import android.content.Context;
import android.content.SharedPreferences;
import com.changjiu.elderlauncher.data.LauncherPrefs;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Device-local state changes only. Never store phone numbers, contacts or window contents. */
public final class HealthLog {
    private static final int LIMIT = 10;

    private static SharedPreferences log(Context context) {
        return LauncherPrefs.safeStorageContext(context)
                .getSharedPreferences("launcher_health", Context.MODE_PRIVATE);
    }

    public static synchronized void record(Context context, String key, String event) {
        SharedPreferences prefs = log(context);
        if (key != null && event.equals(prefs.getString(key, null))) return;
        String date = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date());
        StringBuilder text = new StringBuilder(date).append("  ").append(event);
        String[] events = prefs.getString("history", "").split("\n");
        for (int i = 0; i < events.length && i < LIMIT - 1; i++) {
            if (!events[i].isEmpty()) text.append('\n').append(events[i]);
        }
        SharedPreferences.Editor editor = prefs.edit().putString("history", text.toString());
        if (key != null) editor.putString(key, event);
        editor.apply();
    }

    static String history(Context context) {
        return log(context).getString("history", "暂无记录");
    }
}
