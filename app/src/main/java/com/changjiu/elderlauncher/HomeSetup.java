package com.changjiu.elderlauncher;

import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;

final class HomeSetup {
    private static final String TAG = "HomeSetup";

    private static HomeState.Role role(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return HomeState.Role.UNSUPPORTED;
        try {
            RoleManager rm = context.getSystemService(RoleManager.class);
            if (rm == null) return HomeState.Role.ERROR;
            if (!rm.isRoleAvailable(RoleManager.ROLE_HOME)) return HomeState.Role.UNSUPPORTED;
            return rm.isRoleHeld(RoleManager.ROLE_HOME)
                    ? HomeState.Role.HELD : HomeState.Role.NOT_HELD;
        } catch (RuntimeException e) {
            Log.w(TAG, "HOME role unavailable", e);
            return HomeState.Role.ERROR;
        }
    }

    static HomeState read(Context context) {
        Boolean here = null;
        try {
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            ResolveInfo ri = context.getPackageManager().resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
            if (ri != null && ri.activityInfo != null) {
                here = context.getPackageName().equals(ri.activityInfo.packageName);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "HOME resolver unavailable", e);
        }
        HomeState state = HomeState.evaluate(role(context), here);
        HealthLog.record(context, "home", state.message);
        return state;
    }

    // Only invoked by a foreground user action. Recheck both signals in onResume.
    static void request(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && role(activity) == HomeState.Role.NOT_HELD) {
            try {
                RoleManager rm = activity.getSystemService(RoleManager.class);
                activity.startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), 3001);
                return;
            } catch (RuntimeException e) {
                Log.w(TAG, "Role request unavailable; trying HOME settings", e);
            }
        }
        openSettings(activity);
    }

    static void openSettings(Activity activity) {
        try {
            activity.startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
        } catch (RuntimeException e) {
            Toast.makeText(activity, "请在系统设置中搜索“默认桌面”或“默认应用”", Toast.LENGTH_LONG).show();
            try {
                activity.startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (RuntimeException failed) {
                Log.w(TAG, "Cannot open settings", failed);
            }
        }
    }
}
