package com.changjiu.elderlauncher.service;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import android.widget.Toast;

import com.changjiu.elderlauncher.AdminActivity;
import com.changjiu.elderlauncher.MainActivity;
import com.changjiu.elderlauncher.HealthLog;
import com.changjiu.elderlauncher.data.LauncherPrefs;
import com.changjiu.elderlauncher.ui.AvatarRenderer;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Optional accessibility assistance. HOME and Recents are handled by Android. */
public class ElderGuardService extends AccessibilityService {

    private static volatile boolean running = false;

    public static boolean isServiceRunning() {
        return running;
    }

    private final Set<String> systemLauncherPackages = new HashSet<>(Arrays.asList(
            "com.bbk.launcher2",
            "com.vivo.launcher",
            "com.bbk.scene.indoor",
            "com.bbk.launcher",
            "com.android.launcher3",
            "com.vivo.upslide"
    ));

    private static final Set<String> INSTALLER_PACKAGES = new HashSet<>(Arrays.asList(
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.vivo.appfilter",
            "com.android.ApkInstaller"
    ));

    private static final Set<String> QUICK_APP_PACKAGES = new HashSet<>(Arrays.asList(
            "com.vivo.hybrid",
            "com.nearme.instant.platform",
            "org.hapjs.mockup"
    ));

    private static final Set<String> TRUSTED_CORE_PACKAGES = new HashSet<>(Arrays.asList(
            "com.changjiu.elderlauncher",
            "com.tencent.mm",
            "com.android.incallui",
            "com.android.dialer",
            "com.android.server.telecom",
            "com.android.contacts",
            "com.android.mms",
            "com.android.camera",
            "com.vivo.gallery",
            "com.android.systemui",
            "com.android.settings",
            "com.vivo.permissionmanager",
            "com.iqoo.secure",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller"
    ));

    private LauncherPrefs prefs;
    private WindowManager windowManager;
    private TextView floatingHomeBtn;
    private WindowManager.LayoutParams floatLp;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private long lastHomeRedirectMs = 0L;
    private long lastSkipScanMs = 0L;
    private long lastInterceptToastMs = 0L;
    private final ArrayDeque<Long> recentUntrustedClicks = new ArrayDeque<>();

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        prefs = new LauncherPrefs(this);
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        discoverSystemLaunchers();
        setupFloatingRescueButton();
        running = true;
        HealthLog.record(this, "guard", "守护盾已连接");
    }

    private boolean isWhitelistedApp(String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        return TRUSTED_CORE_PACKAGES.contains(pkg) || prefs.getAllowedExtraApps().contains(pkg);
    }

    private void discoverSystemLaunchers() {
        try {
            Intent homeIntent = new Intent(Intent.ACTION_MAIN);
            homeIntent.addCategory(Intent.CATEGORY_HOME);
            List<ResolveInfo> list = getPackageManager().queryIntentActivities(
                    homeIntent, PackageManager.MATCH_ALL);
            if (list != null) {
                for (ResolveInfo ri : list) {
                    if (ri.activityInfo != null && ri.activityInfo.packageName != null) {
                        String p = ri.activityInfo.packageName;
                        if (!p.equals(getPackageName())
                                && !p.equals("com.android.settings")
                                && !p.contains("intentresolver")
                                && !p.contains("FallbackHome")) {
                            systemLauncherPackages.add(p);
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void launchElderHomeInstant() {
        if (AdminActivity.isAdminForeground()) return;
        long now = System.currentTimeMillis();
        if (now - lastHomeRedirectMs < 220L) return;
        lastHomeRedirectMs = now;
        try {
            Intent home = new Intent(this, MainActivity.class);
            home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP
                    | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                    | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            startActivity(home);
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || prefs == null) return;
        int type = event.getEventType();

        CharSequence pkgCs = event.getPackageName();
        if (pkgCs == null) return;
        String pkg = pkgCs.toString();

        // 忽略输入法窗口事件
        if (pkg.contains("inputmethod") || pkg.contains("secime") || pkg.contains("baidu.input") || pkg.contains("sohu.input")) {
            return;
        }

        // 子女正在管理后台配置时绝不抢夺焦点
        if (AdminActivity.isAdminForeground()) {
            return;
        }

        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            updateFloatingButtonVisibility(pkg);
        }
        // Do not interact with the launcher, navigation UI or the HOME chooser.
        if (systemLauncherPackages.contains(pkg) || "com.android.systemui".equals(pkg)
                || "com.android.settings".equals(pkg) || pkg.contains("permissioncontroller")
                || pkg.contains("intentresolver")) return;

        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            // 1. 拦截快应用引擎自动拉起（哪怕在快手广告里点到了快应用，照样精准拦截！）
            if (prefs.isBlockInstallEnabled() && QUICK_APP_PACKAGES.contains(pkg)) {
                rescueToHome("已为您拦截快应用广告跳转");
                return;
            }

            // 2. 拦截未知应用安装弹窗（但若检测到正在升级【长久老人桌面】自身，则智能自动放行！）
            if (prefs.isBlockInstallEnabled() && INSTALLER_PACKAGES.contains(pkg) && !prefs.isInstallTemporarilyAllowed()) {
                if (isInstallingSelfApp()) {
                    prefs.allowInstallTemporarily(90_000L);
                    return;
                }
                performGlobalAction(GLOBAL_ACTION_BACK);
                handler.postDelayed(() -> rescueToHome("已自动拦截未知软件安装（子女可在后台临时放行）"), 180);
                return;
            }

            // 3. 陌生非白名单应用中的全屏激励广告返回保护（对快手/微信等白名单应用不做返回干预，避免打断正常看视频）
            if (!isWhitelistedApp(pkg) && prefs.isRapidTapFuseEnabled()) {
                CharSequence clsCs = event.getClassName();
                if (clsCs != null) {
                    String cls = clsCs.toString().toLowerCase();
                    if (cls.contains("rewardvideo") || cls.contains("ttfullscreendialog") || cls.contains("interstitialad")) {
                        performGlobalAction(GLOBAL_ACTION_BACK);
                    }
                }
            }
        }

        // 4. 自动点击开屏广告“跳过”按钮
        if ((type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || type == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
                && prefs.isSkipSplashAdEnabled()
                && !"com.changjiu.elderlauncher".equals(pkg)
                && !pkg.contains("incallui")) {
            long now = System.currentTimeMillis();
            if (now - lastSkipScanMs > 700L) {
                lastSkipScanMs = now;
                tryClickSkipAdButton();
            }
        }

        // 5. 陌生非白名单页面异常狂点熔断保护（快手等白名单应用完全豁免）
        if (type == AccessibilityEvent.TYPE_VIEW_CLICKED && prefs.isRapidTapFuseEnabled()) {
            handleRapidClickCheck(pkg);
        }
    }

    /**
     * 检查当前安装器窗口是否正在安装/更新“长久老人桌面”自身
     */
    private boolean isInstallingSelfApp() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        try {
            List<AccessibilityNodeInfo> matches = root.findAccessibilityNodeInfosByText("长久老人桌面");
            return matches != null && !matches.isEmpty();
        } catch (Exception e) {
            return false;
        } finally {
            root.recycle();
        }
    }

    private AccessibilityNodeInfo findClickableSelfOrParent(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo cur = node;
        int depth = 0;
        while (cur != null && depth < 4) {
            if (cur.isClickable()) return cur;
            cur = cur.getParent();
            depth++;
        }
        return null;
    }

    private void handleRapidClickCheck(String pkg) {
        if (isWhitelistedApp(pkg) || systemLauncherPackages.contains(pkg)) {
            recentUntrustedClicks.clear();
            return;
        }
        long now = System.currentTimeMillis();
        recentUntrustedClicks.addLast(now);
        while (!recentUntrustedClicks.isEmpty() && now - recentUntrustedClicks.peekFirst() > 3500L) {
            recentUntrustedClicks.removeFirst();
        }
        if (recentUntrustedClicks.size() >= 5) {
            recentUntrustedClicks.clear();
            rescueToHome("检测到广告页面异常连续点击，已自动带您回到桌面");
        }
    }

    private void tryClickSkipAdButton() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;
        try {
            List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText("跳过");
            if (nodes != null) {
                for (AccessibilityNodeInfo node : nodes) {
                    CharSequence t = node.getText();
                    if (t != null) {
                        String s = t.toString().trim();
                        if (s.length() <= 6 && (s.startsWith("跳过") || s.endsWith("跳过"))) {
                            AccessibilityNodeInfo target = findClickableSelfOrParent(node);
                            if (target != null) {
                                target.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                            } else {
                                node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                            }
                            break;
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        } finally {
            root.recycle();
        }
    }

    private void rescueToHome(String toastMessage) {
        launchElderHomeInstant();
        long now = System.currentTimeMillis();
        if (toastMessage != null && now - lastInterceptToastMs > 2500L) {
            lastInterceptToastMs = now;
            handler.post(() -> Toast.makeText(getApplicationContext(), toastMessage, Toast.LENGTH_LONG).show());
        }
    }

    private void setupFloatingRescueButton() {
        if (windowManager == null || floatingHomeBtn != null) return;
        try {
            floatingHomeBtn = new TextView(this);
            floatingHomeBtn.setText("返回桌面");
            floatingHomeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            floatingHomeBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            floatingHomeBtn.setTextColor(0xFFFFFFFF);
            int padH = AvatarRenderer.dp(this, 14);
            int padV = AvatarRenderer.dp(this, 9);
            floatingHomeBtn.setPadding(padH, padV, padH, padV);
            floatingHomeBtn.setBackground(AvatarRenderer.roundedBox(0xF02563EB, 22, 0xFFFFFFFF, 3, this));
            floatingHomeBtn.setElevation(AvatarRenderer.dp(this, 8));
            floatingHomeBtn.setVisibility(View.GONE);

            floatLp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
            );
            floatLp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
            floatLp.x = AvatarRenderer.dp(this, 8);
            floatLp.y = AvatarRenderer.dp(this, 90);

            floatingHomeBtn.setOnTouchListener(new View.OnTouchListener() {
                private float downRawY;
                private int startLpY;
                private boolean moved;

                @Override
                public boolean onTouch(View v, MotionEvent ev) {
                    switch (ev.getActionMasked()) {
                        case MotionEvent.ACTION_DOWN:
                            downRawY = ev.getRawY();
                            startLpY = floatLp.y;
                            moved = false;
                            return true;
                        case MotionEvent.ACTION_MOVE:
                            float dy = ev.getRawY() - downRawY;
                            if (Math.abs(dy) > AvatarRenderer.dp(ElderGuardService.this, 8)) {
                                moved = true;
                                floatLp.y = startLpY + Math.round(dy);
                                try {
                                    windowManager.updateViewLayout(floatingHomeBtn, floatLp);
                                } catch (Exception ignored) {
                                }
                            }
                            return true;
                        case MotionEvent.ACTION_UP:
                            if (!moved) {
                                launchElderHomeInstant();
                            }
                            return true;
                    }
                    return false;
                }
            });

            windowManager.addView(floatingHomeBtn, floatLp);
        } catch (Exception ignored) {
            floatingHomeBtn = null;
        }
    }

    private void updateFloatingButtonVisibility(String fgPkg) {
        if (floatingHomeBtn == null) return;
        handler.post(() -> {
            if (floatingHomeBtn == null) return;
            boolean shouldShow = prefs.isFloatingHomeEnabled()
                    && !"com.changjiu.elderlauncher".equals(fgPkg)
                    && !systemLauncherPackages.contains(fgPkg)
                    && !fgPkg.contains("incallui")
                    && !"com.android.systemui".equals(fgPkg);
            floatingHomeBtn.setVisibility(shouldShow ? View.VISIBLE : View.GONE);
        });
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public boolean onUnbind(Intent intent) {
        cleanupService();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        cleanupService();
        super.onDestroy();
    }

    private void cleanupService() {
        if (running) HealthLog.record(this, "guard", "守护盾已断开");
        running = false;
        handler.removeCallbacksAndMessages(null);
        if (windowManager != null && floatingHomeBtn != null) {
            try {
                windowManager.removeView(floatingHomeBtn);
            } catch (Exception ignored) {
            }
            floatingHomeBtn = null;
        }
    }
}
