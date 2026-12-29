package com.changjiu.elderlauncher.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.changjiu.elderlauncher.model.FamilyContact;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class LauncherPrefs {
    private static final String PREF_NAME = "changjiu_elder_prefs";

    private static final String KEY_CONTACTS = "family_contacts_json";
    private static final String KEY_ADMIN_PIN = "admin_pin";
    private static final String KEY_LAYOUT_MODE = "layout_mode"; // "grid", "two", "ring"
    private static final String KEY_VOICE_TTS = "voice_tts_enabled";
    private static final String KEY_AUTO_SPEAKER = "auto_speakerphone_enabled";
    private static final String KEY_BLOCK_INSTALL = "block_unknown_install";
    private static final String KEY_SKIP_SPLASH_AD = "skip_splash_ad";
    private static final String KEY_RAPID_TAP_FUSE = "rapid_tap_fuse";
    private static final String KEY_FLOATING_HOME = "floating_home_btn";
    private static final String KEY_ALLOW_INSTALL_UNTIL = "allow_install_until_ms";
    private static final String KEY_EXTRA_ALLOWED_APPS = "extra_allowed_apps_json";
    private static final String KEY_ADMIN_UNLOCKED_UNTIL = "admin_unlocked_until_ms";
    private static final String KEY_REQUIRE_PIN = "require_admin_pin";
    private static final String KEY_FIRST_GUIDE_SHOWN = "first_guide_shown";

    private final SharedPreferences sp;

    public static Context safeStorageContext(Context context) {
        Context app = context.getApplicationContext();
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            Context dps = app.createDeviceProtectedStorageContext();
            if (dps != null) return dps;
        }
        return app;
    }

    public LauncherPrefs(Context context) {
        Context storageCtx = safeStorageContext(context);
        this.sp = storageCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public List<FamilyContact> getContacts() {
        String raw = sp.getString(KEY_CONTACTS, null);
        List<FamilyContact> list = new ArrayList<>();
        if (raw == null) {
            // 首次安装默认提供4个温馨示例卡片（子女长按左上角时间可随时替换为真实照片与电话）
            list.add(new FamilyContact(UUID.randomUUID().toString(), "儿子", "", 0xFF4ADE80, "", true, 0));
            list.add(new FamilyContact(UUID.randomUUID().toString(), "女儿", "", 0xFFF472B6, "", true, 1));
            list.add(new FamilyContact(UUID.randomUUID().toString(), "老伴", "", 0xFFFACC15, "", false, 2));
            list.add(new FamilyContact(UUID.randomUUID().toString(), "紧急联系人", "", 0xFF38BDF8, "", true, 3));
            saveContacts(list);
            return list;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                list.add(FamilyContact.fromJson(arr.getJSONObject(i)));
            }
        } catch (JSONException ignored) {
        }
        return list;
    }

    public void saveContacts(List<FamilyContact> contacts) {
        JSONArray arr = new JSONArray();
        for (FamilyContact c : contacts) {
            try {
                arr.put(c.toJson());
            } catch (JSONException ignored) {
            }
        }
        sp.edit().putString(KEY_CONTACTS, arr.toString()).apply();
    }

    public String getAdminPin() {
        return sp.getString(KEY_ADMIN_PIN, "1234");
    }

    public void setAdminPin(String pin) {
        sp.edit().putString(KEY_ADMIN_PIN, pin).apply();
    }

    public String getLayoutMode() {
        return sp.getString(KEY_LAYOUT_MODE, "grid");
    }

    public void setLayoutMode(String mode) {
        sp.edit().putString(KEY_LAYOUT_MODE, mode).apply();
    }

    public boolean isVoiceTtsEnabled() {
        return sp.getBoolean(KEY_VOICE_TTS, true);
    }

    public void setVoiceTtsEnabled(boolean enabled) {
        sp.edit().putBoolean(KEY_VOICE_TTS, enabled).apply();
    }

    public boolean isAutoSpeakerEnabled() {
        return sp.getBoolean(KEY_AUTO_SPEAKER, true);
    }

    public void setAutoSpeakerEnabled(boolean enabled) {
        sp.edit().putBoolean(KEY_AUTO_SPEAKER, enabled).apply();
    }

    public boolean isBlockInstallEnabled() {
        return sp.getBoolean(KEY_BLOCK_INSTALL, true);
    }

    public void setBlockInstallEnabled(boolean enabled) {
        sp.edit().putBoolean(KEY_BLOCK_INSTALL, enabled).apply();
    }

    public boolean isSkipSplashAdEnabled() {
        return sp.getBoolean(KEY_SKIP_SPLASH_AD, true);
    }

    public void setSkipSplashAdEnabled(boolean enabled) {
        sp.edit().putBoolean(KEY_SKIP_SPLASH_AD, enabled).apply();
    }

    public boolean isRapidTapFuseEnabled() {
        return sp.getBoolean(KEY_RAPID_TAP_FUSE, true);
    }

    public void setRapidTapFuseEnabled(boolean enabled) {
        sp.edit().putBoolean(KEY_RAPID_TAP_FUSE, enabled).apply();
    }

    public boolean isFloatingHomeEnabled() {
        return sp.getBoolean(KEY_FLOATING_HOME, true);
    }

    public void setFloatingHomeEnabled(boolean enabled) {
        sp.edit().putBoolean(KEY_FLOATING_HOME, enabled).apply();
    }

    public void allowInstallTemporarily(long durationMs) {
        sp.edit().putLong(KEY_ALLOW_INSTALL_UNTIL, System.currentTimeMillis() + durationMs).apply();
    }

    public boolean isInstallTemporarilyAllowed() {
        return System.currentTimeMillis() < sp.getLong(KEY_ALLOW_INSTALL_UNTIL, 0L);
    }

    public long getInstallAllowedRemainingSec() {
        long rem = (sp.getLong(KEY_ALLOW_INSTALL_UNTIL, 0L) - System.currentTimeMillis()) / 1000L;
        return Math.max(0L, rem);
    }

    public boolean isFirstGuideShown() {
        return sp.getBoolean(KEY_FIRST_GUIDE_SHOWN, false);
    }

    public void setFirstGuideShown(boolean shown) {
        sp.edit().putBoolean(KEY_FIRST_GUIDE_SHOWN, shown).apply();
    }

    public boolean isRequireAdminPin() {
        return sp.getBoolean(KEY_REQUIRE_PIN, false);
    }

    public void setRequireAdminPin(boolean require) {
        sp.edit().putBoolean(KEY_REQUIRE_PIN, require).apply();
    }

    public void markAdminSessionUnlocked() {
        // 验证一次后 30 分钟内反复进出后台免重复输入验证码
        sp.edit().putLong(KEY_ADMIN_UNLOCKED_UNTIL, System.currentTimeMillis() + 30 * 60 * 1000L).apply();
    }

    public boolean isAdminSessionActive() {
        return !isRequireAdminPin() || System.currentTimeMillis() < sp.getLong(KEY_ADMIN_UNLOCKED_UNTIL, 0L);
    }

    /**
     * 子女额外勾选允许放在老人桌面的第三方应用包名列表（如快手、抖音、戏曲等）
     */
    public List<String> getAllowedExtraApps() {
        // v2.7 升级迁移：微信从底部栏移到大号应用入口，自动放在最前面（只执行一次）
        if (!sp.getBoolean("apps_migrated_v27", false)) {
            List<String> cur = readAllowedExtraAppsRaw();
            if (!cur.contains("com.tencent.mm")) cur.add(0, "com.tencent.mm");
            saveAllowedExtraApps(cur);
            sp.edit().putBoolean("apps_migrated_v27", true).apply();
        }
        return readAllowedExtraAppsRaw();
    }

    private List<String> readAllowedExtraAppsRaw() {
        List<String> pkgs = new ArrayList<>();
        String raw = sp.getString(KEY_EXTRA_ALLOWED_APPS, null);
        if (raw == null || raw.isEmpty()) return pkgs;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                String p = arr.optString(i, "");
                if (!p.isEmpty() && !pkgs.contains(p)) {
                    pkgs.add(p);
                }
            }
        } catch (JSONException ignored) {
        }
        return pkgs;
    }

    public void saveAllowedExtraApps(List<String> pkgs) {
        JSONArray arr = new JSONArray();
        if (pkgs != null) {
            for (String p : pkgs) {
                if (p != null && !p.trim().isEmpty()) {
                    arr.put(p.trim());
                }
            }
        }
        sp.edit().putString(KEY_EXTRA_ALLOWED_APPS, arr.toString()).apply();
    }
}
