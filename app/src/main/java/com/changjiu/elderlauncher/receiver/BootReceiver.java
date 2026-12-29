package com.changjiu.elderlauncher.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.changjiu.elderlauncher.HealthLog;

/** HOME is launched by Android, not by a background receiver. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        switch (intent.getAction()) {
            case Intent.ACTION_LOCKED_BOOT_COMPLETED:
                HealthLog.record(context, null, "收到开机通知，等待首次解锁");
                break;
            case Intent.ACTION_BOOT_COMPLETED:
                HealthLog.record(context, null, "收到系统启动完成通知");
                break;
            case Intent.ACTION_MY_PACKAGE_REPLACED:
                HealthLog.record(context, null, "应用已更新，请复核默认桌面");
                break;
        }
    }
}
