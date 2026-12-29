package com.changjiu.elderlauncher;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.location.Location;
import android.location.LocationManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.CallLog;
import android.provider.MediaStore;
import android.provider.Telephony;
import android.speech.tts.TextToSpeech;
import android.telecom.TelecomManager;
import android.telephony.SmsManager;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;

import com.changjiu.elderlauncher.data.LauncherPrefs;
import com.changjiu.elderlauncher.model.FamilyContact;
import com.changjiu.elderlauncher.ui.AvatarRenderer;
import com.changjiu.elderlauncher.ui.CallOverlayView;
import com.changjiu.elderlauncher.ui.SosOverlayView;
import com.changjiu.elderlauncher.ui.UiKit;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public class MainActivity extends Activity {

    private static final int REQ_PERMISSIONS = 1001;
    private static final String[] WEEKDAYS = {"周日", "周一", "周二", "周三", "周四", "周五", "周六"};

    private LauncherPrefs prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private TextView clockView;
    private TextView dateBatteryView;
    private LinearLayout defaultHomeBanner;
    private FrameLayout contactsContainer;
    private LinearLayout bottomDockWrapper;
    private LinearLayout appTilesRow;
    private TextView missedCallBadge;
    private boolean unlockedInitialized;
    // Retain only the newest pending query when repeatedly returning to HOME.
    private static final ThreadPoolExecutor CALL_LOG_WORKER = new ThreadPoolExecutor(
            0, 1, 30L, TimeUnit.SECONDS, new ArrayBlockingQueue<>(1),
            job -> new Thread(job, "call-log"), new ThreadPoolExecutor.DiscardOldestPolicy());

    private UiKit.VectorIconBadge torchIconBadge;
    private TextView torchLabelView;

    private CallOverlayView callOverlayView;
    private SosOverlayView sosOverlayView;

    private CameraManager cameraManager;
    private String torchCameraId;
    private boolean isTorchOn = false;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private int batteryPct = 100;
    private boolean isCharging = false;

    private int rapidClockTapCount = 0;
    private long lastClockTapMs = 0L;

    private final CameraManager.TorchCallback torchCallback = new CameraManager.TorchCallback() {
        @Override
        public void onTorchModeChanged(String cameraId, boolean enabled) {
            if (cameraId != null && cameraId.equals(torchCameraId)) {
                isTorchOn = enabled;
                updateTorchUi();
            }
        }
    };

    private final BroadcastReceiver timeAndBatteryReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent != null && Intent.ACTION_USER_UNLOCKED.equals(intent.getAction())) {
                refreshDesktop();
            }
            if (intent != null && Intent.ACTION_BATTERY_CHANGED.equals(intent.getAction())) {
                int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                if (level >= 0 && scale > 0) {
                    batteryPct = Math.round(level * 100f / scale);
                }
                isCharging = (status == BatteryManager.BATTERY_STATUS_CHARGING
                        || status == BatteryManager.BATTERY_STATUS_FULL);
            }
            updateClockAndBattery();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new LauncherPrefs(this);

        initFlashlight();
        buildMainUi();
        registerBackLock();
    }

    private void buildMainUi() {
        FrameLayout rootStack = new FrameLayout(this);
        rootStack.setBackgroundColor(UiKit.BG_PAGE);

        LinearLayout mainPage = new LinearLayout(this);
        mainPage.setOrientation(LinearLayout.VERTICAL);
        int padH = UiKit.dp(this, 12);
        int padTop = UiKit.dp(this, 6);
        int padBot = UiKit.dp(this, 10);
        mainPage.setPadding(padH, padTop, padH, padBot);

        // 顶栏优先保留时间、设置和求救，日期按实际可用宽度排版。
        LinearLayout topHeader = new LinearLayout(this);
        topHeader.setOrientation(LinearLayout.HORIZONTAL);
        topHeader.setGravity(Gravity.CENTER_VERTICAL);
        topHeader.setBaselineAligned(false);
        topHeader.setPadding(UiKit.dp(this, 4), UiKit.dp(this, 2), UiKit.dp(this, 2), UiKit.dp(this, 2));

        LinearLayout clockRow = new LinearLayout(this);
        clockRow.setOrientation(LinearLayout.HORIZONTAL);
        clockRow.setGravity(Gravity.BOTTOM);

        clockView = new TextView(this);
        clockView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        clockView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        clockView.setTextColor(UiKit.TEXT_PRIMARY);
        clockView.setIncludeFontPadding(false);
        clockView.setMaxLines(1);
        clockView.setAutoSizeTextTypeUniformWithConfiguration(18, 28, 1, TypedValue.COMPLEX_UNIT_SP);
        clockRow.addView(clockView);

        dateBatteryView = new TextView(this);
        dateBatteryView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        dateBatteryView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        dateBatteryView.setTextColor(UiKit.TEXT_SECONDARY);
        setupAdminHiddenGesture(clockRow);
        topHeader.addView(clockRow, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // 子女隐藏管理按钮（单击仅提示防老人误触，长按0.5秒或连点3次即刻进入后台，100%灵敏可靠）
        TextView adminGearPill = new TextView(this);
        adminGearPill.setText("设置");
        adminGearPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        adminGearPill.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        adminGearPill.setTextColor(UiKit.TEXT_SECONDARY);
        adminGearPill.setSingleLine(true);
        adminGearPill.setMinHeight(UiKit.dp(this, 48));
        adminGearPill.setGravity(Gravity.CENTER);
        adminGearPill.setPadding(UiKit.dp(this, 10), UiKit.dp(this, 6), UiKit.dp(this, 10), UiKit.dp(this, 6));
        adminGearPill.setBackground(UiKit.clickableCard(this, 0xFFE2E8F0, 16, 0, 0));
        setupAdminHiddenGesture(adminGearPill);
        LinearLayout.LayoutParams gearLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gearLp.rightMargin = UiKit.dp(this, 8);
        topHeader.addView(adminGearPill, gearLp);

        // 右上角精致红色求救胶囊
        LinearLayout sosPill = new LinearLayout(this);
        sosPill.setOrientation(LinearLayout.HORIZONTAL);
        sosPill.setGravity(Gravity.CENTER);
        sosPill.setPadding(UiKit.dp(this, 11), UiKit.dp(this, 6), UiKit.dp(this, 13), UiKit.dp(this, 6));
        sosPill.setBackground(UiKit.clickableCard(this, UiKit.ACCENT_RED, 20, 0, 0));
        sosPill.setElevation(UiKit.dp(this, 2));
        UiKit.attachPressBounce(sosPill);

        UiKit.VectorIconBadge sosIcon = new UiKit.VectorIconBadge(
                this, UiKit.VectorIconBadge.ICON_SOS, 0x33FFFFFF, 0x22FFFFFF);
        int sIconPx = UiKit.dp(this, 16);
        sosPill.addView(sosIcon, new LinearLayout.LayoutParams(sIconPx, sIconPx));

        TextView sosText = new TextView(this);
        sosText.setText("求救");
        sosText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        sosText.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        sosText.setTextColor(Color.WHITE);
        sosText.setSingleLine(true);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stLp.leftMargin = UiKit.dp(this, 4);
        sosPill.addView(sosText, stLp);

        sosPill.setOnClickListener(v -> {
            vibrateShort();
            startSosEmergency();
        });
        sosPill.setOnLongClickListener(v -> {
            vibrateShort();
            startSosEmergency();
            return true;
        });
        topHeader.addView(sosPill, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        mainPage.addView(topHeader, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Reserve enough space for the longest date and charge state to prevent
        // the header jumping at midnight, on charge, or after a battery update.
        int free = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        adminGearPill.measure(free, free);
        sosPill.measure(free, free);
        int width = UiKit.dp(this, getResources().getConfiguration().screenWidthDp);
        int available = width - 2 * padH - topHeader.getPaddingLeft() - topHeader.getPaddingRight()
                - adminGearPill.getMeasuredWidth() - gearLp.rightMargin - sosPill.getMeasuredWidth();
        float required = clockView.getPaint().measureText("88:88") + UiKit.dp(this, 16)
                + dateBatteryView.getPaint().measureText("12月28日 周四 · 充电 100%");
        if (required <= available) {
            LinearLayout.LayoutParams dbLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dbLp.leftMargin = UiKit.dp(this, 8);
            dbLp.bottomMargin = UiKit.dp(this, 2);
            clockRow.addView(dateBatteryView, dbLp);
        } else {
            dateBatteryView.setPadding(UiKit.dp(this, 4), UiKit.dp(this, 2), 0, 0);
            dateBatteryView.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_BALANCED);
            mainPage.addView(dateBatteryView, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        // 2. 超薄默认桌面提示条（设为默认后彻底隐藏，不占一丝空间）
        defaultHomeBanner = new LinearLayout(this);
        defaultHomeBanner.setOrientation(LinearLayout.HORIZONTAL);
        defaultHomeBanner.setGravity(Gravity.CENTER_VERTICAL);
        defaultHomeBanner.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 6), UiKit.dp(this, 12), UiKit.dp(this, 6));
        defaultHomeBanner.setBackground(UiKit.clickableCard(this, 0xFFEFF6FF, 10, 0xFFBFDBFE, 1f));

        TextView bannerTv = new TextView(this);
        bannerTv.setText("检查默认桌面");
        bannerTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        bannerTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        bannerTv.setTextColor(0xFF1D4ED8);
        bannerTv.setSingleLine(true);
        bannerTv.setEllipsize(TextUtils.TruncateAt.END);
        defaultHomeBanner.addView(bannerTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView bannerArrow = new TextView(this);
        bannerArrow.setText("设置 ›");
        bannerArrow.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        bannerArrow.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        bannerArrow.setTextColor(UiKit.ACCENT_BLUE);
        defaultHomeBanner.addView(bannerArrow);

        LinearLayout.LayoutParams bannerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bannerLp.topMargin = UiKit.dp(this, 5);
        defaultHomeBanner.setOnClickListener(v -> showDefaultLauncherSetupDialog());
        mainPage.addView(defaultHomeBanner, bannerLp);

        // 3. 核心视觉主体：占全屏 82%+ 的巨幅家人照片容器（整个容器完全撑开！）
        contactsContainer = new FrameLayout(this);
        LinearLayout.LayoutParams centerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        centerLp.topMargin = UiKit.dp(this, 8);
        centerLp.bottomMargin = UiKit.dp(this, 8);
        mainPage.addView(contactsContainer, centerLp);

        // 4. 家人照片下方：大号应用入口（快手、微信等）
        appTilesRow = new LinearLayout(this);
        appTilesRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tilesLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 112));
        tilesLp.bottomMargin = UiKit.dp(this, 10);
        mainPage.addView(appTilesRow, tilesLp);

        // 5. 底部：只保留「电话」「短信」两个大按钮
        bottomDockWrapper = new LinearLayout(this);
        bottomDockWrapper.setOrientation(LinearLayout.VERTICAL);
        mainPage.addView(bottomDockWrapper, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        rootStack.addView(mainPage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 5. 全屏呼吸放大直拨弹层 & SOS 弹层
        callOverlayView = new CallOverlayView(this);
        rootStack.addView(callOverlayView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        sosOverlayView = new SosOverlayView(this);
        rootStack.addView(sosOverlayView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(rootStack);
    }

    /**
     * 动态渲染底部精致小巧 Dock 栏：包含 6 个核心小工具 + 子女自选附加应用（如快手、抖音等）
     */
    private void renderBottomDock() {
        bottomDockWrapper.removeAllViews();

        List<View> allItems = new ArrayList<>();

        // 1. 电话（带未接来电角标）
        FrameLayout phoneWrap = new FrameLayout(this);
        LinearLayout phoneItem = createWideDockItem(UiKit.VectorIconBadge.ICON_PHONE,
                0xFF34D399, 0xFF16A34A, "电话", v -> openDialer());
        phoneWrap.addView(phoneItem, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        missedCallBadge = new TextView(this);
        missedCallBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        missedCallBadge.setTypeface(Typeface.DEFAULT_BOLD);
        missedCallBadge.setTextColor(Color.WHITE);
        missedCallBadge.setGravity(Gravity.CENTER);
        int badgePx = UiKit.dp(this, 17);
        missedCallBadge.setBackground(UiKit.cardDrawable(this, UiKit.ACCENT_RED, 9, Color.WHITE, 1f));
        missedCallBadge.setVisibility(View.GONE);
        FrameLayout.LayoutParams bLp = new FrameLayout.LayoutParams(badgePx, badgePx, Gravity.TOP | Gravity.END);
        bLp.rightMargin = UiKit.dp(this, 6);
        phoneWrap.addView(missedCallBadge, bLp);
        allItems.add(phoneWrap);

        // 2. 短信（底部只保留电话 + 短信两个最基础的功能）
        allItems.add(createWideDockItem(UiKit.VectorIconBadge.ICON_SMS,
                0xFF60A5FA, 0xFF2563EB, "短信", v -> openSmsApp()));

        LinearLayout dockRow = new LinearLayout(this);
        dockRow.setOrientation(LinearLayout.HORIZONTAL);
        int gap = UiKit.dp(this, 10);
        for (int i = 0; i < allItems.size(); i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, UiKit.dp(this, 64), 1f);
            if (i > 0) lp.leftMargin = gap;
            dockRow.addView(allItems.get(i), lp);
        }
        bottomDockWrapper.addView(dockRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    /**
     * 底部宽按钮：左侧大图标 + 右侧大字，老人一眼能认
     */
    private LinearLayout createWideDockItem(int iconType, int gradTop, int gradBot, String label, View.OnClickListener click) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER);
        box.setBackground(UiKit.clickableCard(this, UiKit.BG_CARD, 20, 0xFFE5E9F0, 1f));
        box.setElevation(UiKit.dp(this, 3));
        UiKit.attachPressBounce(box);
        box.setOnClickListener(v -> {
            vibrateShort();
            click.onClick(v);
        });

        UiKit.VectorIconBadge icon = new UiKit.VectorIconBadge(this, iconType, gradTop, gradBot);
        int iconPx = UiKit.dp(this, 40);
        box.addView(icon, new LinearLayout.LayoutParams(iconPx, iconPx));

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setTextColor(UiKit.TEXT_PRIMARY);
        tv.setSingleLine(true);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.leftMargin = UiKit.dp(this, 10);
        box.addView(tv, tLp);
        return box;
    }

    /**
     * 家人照片下方的大应用入口（快手、微信等子女允许的应用）：
     * 大号真实图标 + 名字，老人不识字也能凭图标认出来。
     */
    private void renderAppTiles() {
        appTilesRow.removeAllViews();
        PackageManager pm = getPackageManager();
        List<View> tiles = new ArrayList<>();
        for (final String pkg : prefs.getAllowedExtraApps()) {
            try {
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                Drawable appIcon = pm.getApplicationIcon(ai);
                CharSequence labelCs = pm.getApplicationLabel(ai);
                String appName = labelCs != null ? labelCs.toString().trim() : "应用";
                if (appName.length() > 5) appName = appName.substring(0, 5);
                tiles.add(createBigAppTile(appIcon, appName, v -> openExternalPackage(pkg)));
            } catch (Exception ignored) {
            }
        }
        if (tiles.isEmpty()) {
            appTilesRow.setVisibility(View.GONE);
            return;
        }
        appTilesRow.setVisibility(View.VISIBLE);
        int gap = UiKit.dp(this, 10);
        for (int i = 0; i < tiles.size() && i < 4; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (i > 0) lp.leftMargin = gap;
            appTilesRow.addView(tiles.get(i), lp);
        }
    }

    private LinearLayout createBigAppTile(Drawable appIcon, String label, View.OnClickListener click) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackground(UiKit.clickableCard(this, UiKit.BG_CARD, 22, 0xFFE2E8F0, 1f));
        box.setElevation(UiKit.dp(this, 3));
        UiKit.attachPressBounce(box);
        box.setOnClickListener(v -> {
            vibrateShort();
            click.onClick(v);
        });

        ImageView iv = new ImageView(this);
        iv.setImageDrawable(appIcon);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int iconPx = UiKit.dp(this, 58);
        box.addView(iv, new LinearLayout.LayoutParams(iconPx, iconPx));

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setTextColor(UiKit.TEXT_PRIMARY);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = UiKit.dp(this, 6);
        box.addView(tv, tLp);
        return box;
    }

    private LinearLayout createExtraAppDockItem(Drawable appIcon, String label, View.OnClickListener click) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        UiKit.attachPressBounce(box);
        box.setOnClickListener(v -> {
            vibrateShort();
            click.onClick(v);
        });

        ImageView iv = new ImageView(this);
        iv.setImageDrawable(appIcon);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int iconPx = UiKit.dp(this, 34);
        box.addView(iv, new LinearLayout.LayoutParams(iconPx, iconPx));

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setTextColor(0xFF334155);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = UiKit.dp(this, 4);
        box.addView(tv, tLp);

        return box;
    }

    private void openExternalPackage(String pkg) {
        Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(launch);
        } else {
            Toast.makeText(this, "未找到该应用，可能已被卸载", Toast.LENGTH_SHORT).show();
        }
    }

    private LinearLayout createMiniDockItem(int iconType, int gradTop, int gradBot, String label, View.OnClickListener click) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        UiKit.attachPressBounce(box);
        box.setOnClickListener(v -> {
            vibrateShort();
            click.onClick(v);
        });

        UiKit.VectorIconBadge icon = new UiKit.VectorIconBadge(this, iconType, gradTop, gradBot);
        int iconPx = UiKit.dp(this, 34);
        box.addView(icon, new LinearLayout.LayoutParams(iconPx, iconPx));

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setTextColor(0xFF334155);
        tv.setSingleLine(true);
        tv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = UiKit.dp(this, 4);
        box.addView(tv, tLp);

        return box;
    }

    private void renderFamilyContacts() {
        contactsContainer.removeAllViews();
        List<FamilyContact> contacts = prefs.getContacts();
        String mode = prefs.getLayoutMode();

        if (contacts.isEmpty()) {
            LinearLayout emptyCard = new LinearLayout(this);
            emptyCard.setOrientation(LinearLayout.VERTICAL);
            emptyCard.setGravity(Gravity.CENTER);
            emptyCard.setBackground(UiKit.clickableCard(this, UiKit.BG_CARD, 24, UiKit.BORDER_LIGHT, 1f));
            TextView tv = new TextView(this);
            tv.setText("点击此处从手机通讯录勾选家人\n让家人的大照片铺满桌面");
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            tv.setTextColor(UiKit.ACCENT_BLUE);
            tv.setGravity(Gravity.CENTER);
            tv.setLineSpacing(UiKit.dp(this, 6), 1f);
            emptyCard.addView(tv);
            emptyCard.setOnClickListener(v -> openAdminWithOptionalBind(-1));
            contactsContainer.addView(emptyCard, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            return;
        }

        if ("ring".equals(mode)) {
            renderLargeCircleGridContacts(contacts);
        } else if ("two".equals(mode)) {
            renderTwoFullBleedContacts(contacts);
        } else {
            renderFullBleedPosterGrid(contacts);
        }
    }

    /**
     * 默认推荐模式：满幅高清大照片海报网格（照片 100% 撑满每张大圆角卡片，无多余留白，撑满 82%+ 首页）
     */
    private void renderFullBleedPosterGrid(List<FamilyContact> all) {
        int count = all.size();
        int gap = UiKit.dp(this, 10);

        if (count <= 6) {
            LinearLayout vBox = new LinearLayout(this);
            vBox.setOrientation(LinearLayout.VERTICAL);

            if (count == 1) {
                vBox.addView(new FullBleedPortraitCard(this, all.get(0), 30),
                        new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            } else if (count == 2) {
                // 2人时上下或左右巨幅平分：上下两张超宽巨幅相框更大气易点
                for (int i = 0; i < 2; i++) {
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
                    if (i > 0) lp.topMargin = gap;
                    vBox.addView(new FullBleedPortraitCard(this, all.get(i), 26), lp);
                }
            } else {
                int rows = (count + 1) / 2;
                int nameSp = rows <= 2 ? 23 : 19;
                for (int r = 0; r < rows; r++) {
                    LinearLayout row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
                    if (r > 0) rowLp.topMargin = gap;

                    for (int c = 0; c < 2; c++) {
                        int idx = r * 2 + c;
                        LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(
                                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                        if (c == 0 && idx + 1 < count) cellLp.rightMargin = gap;

                        if (idx < count) {
                            row.addView(new FullBleedPortraitCard(this, all.get(idx), nameSp), cellLp);
                        } else if (count % 2 == 1 && c == 1) {
                            // 奇数个时最后一张自动横向铺满整行，不留空白缺角！
                            ((LinearLayout.LayoutParams) row.getChildAt(0).getLayoutParams()).rightMargin = 0;
                        }
                    }
                    vBox.addView(row, rowLp);
                }
            }

            contactsContainer.addView(vBox, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            // 超过 6 位家人时支持顺滑双列大图滚动，每张卡片依然高达 210dp
            ScrollView sv = new ScrollView(this);
            sv.setVerticalScrollBarEnabled(false);
            LinearLayout vBox = new LinearLayout(this);
            vBox.setOrientation(LinearLayout.VERTICAL);
            int rows = (count + 1) / 2;
            int cardH = UiKit.dp(this, 210);

            for (int r = 0; r < rows; r++) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, cardH);
                if (r > 0) rowLp.topMargin = gap;

                for (int c = 0; c < 2; c++) {
                    int idx = r * 2 + c;
                    if (idx < count) {
                        LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(
                                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                        if (c == 0 && idx + 1 < count) cellLp.rightMargin = gap;
                        row.addView(new FullBleedPortraitCard(this, all.get(idx), 21), cellLp);
                    }
                }
                vBox.addView(row, rowLp);
            }
            sv.addView(vBox);
            contactsContainer.addView(sv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
    }

    /**
     * 模式二：超大双人满幅模式（前 2 位核心家人占满整个大屏）
     */
    private void renderTwoFullBleedContacts(List<FamilyContact> all) {
        List<FamilyContact> topTwo = all.subList(0, Math.min(all.size(), 2));
        renderFullBleedPosterGrid(topTwo);
    }

    /**
     * 模式三：动态满格大圆头像模式（根据容器实际宽高动态撑大圆形直径至 ~90% 卡片宽度，绝不缩成小圆点）
     */
    private void renderLargeCircleGridContacts(List<FamilyContact> all) {
        int maxCount = Math.min(all.size(), 6);
        int rows = (maxCount + 1) / 2;
        int gap = UiKit.dp(this, 10);

        LinearLayout vBox = new LinearLayout(this);
        vBox.setOrientation(LinearLayout.VERTICAL);

        for (int r = 0; r < rows; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            if (r > 0) rowLp.topMargin = gap;

            for (int c = 0; c < 2; c++) {
                int idx = r * 2 + c;
                if (idx < maxCount) {
                    LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                    if (c == 0 && idx + 1 < maxCount) cellLp.rightMargin = gap;
                    row.addView(new DynamicCircleContactCard(this, all.get(idx)), cellLp);
                }
            }
            vBox.addView(row, rowLp);
        }
        contactsContainer.addView(vBox, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    /**
     * 100% 撑满容器的圆角高清人像卡片（随屏幕容器大小自适应重绘高清照片 + 底部大字称呼）
     */
    private class FullBleedPortraitCard extends FrameLayout {
        private final FamilyContact contact;
        private final ImageView photoIv;
        private int lastW = 0;
        private int lastH = 0;

        FullBleedPortraitCard(Context ctx, FamilyContact contact, int nameSp) {
            super(ctx);
            this.contact = contact;
            setBackground(UiKit.cardDrawable(ctx, UiKit.BG_CARD, 22, 0xFFE2E8F0, 1f));
            setElevation(UiKit.dp(ctx, 3));
            UiKit.attachPressBounce(this);
            setOnClickListener(v -> onFamilyAvatarClicked(contact));

            photoIv = new ImageView(ctx);
            photoIv.setScaleType(ImageView.ScaleType.FIT_XY);
            addView(photoIv, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

            LinearLayout bottomBar = new LinearLayout(ctx);
            bottomBar.setOrientation(LinearLayout.VERTICAL);
            int padH = UiKit.dp(ctx, 14);
            int padB = UiKit.dp(ctx, 12);
            bottomBar.setPadding(padH, UiKit.dp(ctx, 16), padH, padB);

            TextView nameTv = new TextView(ctx);
            nameTv.setText(contact.name);
            nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, nameSp);
            nameTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            nameTv.setTextColor(Color.WHITE);
            nameTv.setSingleLine(true);
            nameTv.setEllipsize(TextUtils.TruncateAt.END);
            nameTv.setShadowLayer(6f, 0f, 2f, 0x99000000);
            bottomBar.addView(nameTv);

            boolean emptyPhone = (contact.phone == null || contact.phone.trim().isEmpty());
            if (emptyPhone || (contact.avatarPath == null || contact.avatarPath.isEmpty())) {
                TextView hintTv = new TextView(ctx);
                hintTv.setText(emptyPhone ? "点此从通讯录选号码" : "长按左上角时间可换照片");
                hintTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                hintTv.setTextColor(emptyPhone ? 0xFFFDE047 : 0xCCFFFFFF);
                hintTv.setSingleLine(true);
                hintTv.setEllipsize(TextUtils.TruncateAt.END);
                bottomBar.addView(hintTv);
            }

            addView(bottomBar, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            if (w > 0 && h > 0 && (w != lastW || h != lastH)) {
                lastW = w;
                lastH = h;
                Bitmap poster = AvatarRenderer.createFullCardPortraitBitmap(getContext(), contact, w, h, 22f);
                if (poster != null) {
                    photoIv.setImageBitmap(poster);
                }
            }
        }
    }

    /**
     * 动态撑满格子宽度的超大圆形头像卡片
     */
    private class DynamicCircleContactCard extends LinearLayout {
        private final FamilyContact contact;
        private final ImageView circleIv;
        private int lastDiameter = 0;

        DynamicCircleContactCard(Context ctx, FamilyContact contact) {
            super(ctx);
            this.contact = contact;
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER);
            setBackground(UiKit.clickableCard(ctx, UiKit.BG_CARD, 22, 0xFFE8ECF2, 1f));
            setElevation(UiKit.dp(ctx, 2.5f));
            int pad = UiKit.dp(ctx, 8);
            setPadding(pad, pad, pad, pad);
            UiKit.attachPressBounce(this);
            setOnClickListener(v -> onFamilyAvatarClicked(contact));

            circleIv = new ImageView(ctx);
            addView(circleIv, new LayoutParams(UiKit.dp(ctx, 110), UiKit.dp(ctx, 110)));

            TextView nameTv = new TextView(ctx);
            nameTv.setText(contact.name);
            nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
            nameTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            nameTv.setTextColor(UiKit.TEXT_PRIMARY);
            nameTv.setSingleLine(true);
            nameTv.setEllipsize(TextUtils.TruncateAt.END);
            LayoutParams nLp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            nLp.topMargin = UiKit.dp(ctx, 6);
            addView(nameTv, nLp);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            int maxD = Math.min(w - UiKit.dp(getContext(), 16), h - UiKit.dp(getContext(), 44));
            if (maxD > UiKit.dp(getContext(), 56) && Math.abs(maxD - lastDiameter) > 4) {
                lastDiameter = maxD;
                post(() -> {
                    ViewGroup.LayoutParams lp = circleIv.getLayoutParams();
                    lp.width = lastDiameter;
                    lp.height = lastDiameter;
                    circleIv.setLayoutParams(lp);
                    circleIv.setImageBitmap(AvatarRenderer.createCircularAvatarBitmap(
                            getContext(), contact, lastDiameter, 3.5f));
                });
            }
        }
    }

    private void onFamilyAvatarClicked(FamilyContact contact) {
        vibrateShort();
        if (contact.phone == null || contact.phone.trim().isEmpty()) {
            int idx = findContactIndexById(contact.id);
            openAdminWithOptionalBind(idx);
            return;
        }

        speakText("正在打给" + contact.name);
        callOverlayView.showAndAutoDial(contact, new CallOverlayView.CallActionListener() {
            @Override
            public void onExecuteDial(FamilyContact target) {
                placeDirectPhoneCall(target.phone);
            }

            @Override
            public void onCancelDial() {
                stopSpeaking();
            }
        });
    }

    private int findContactIndexById(String id) {
        List<FamilyContact> list = prefs.getContacts();
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equals(id)) return i;
        }
        return -1;
    }

    private void startSosEmergency() {
        speakText("紧急求救倒计时，三秒后自动发定位并呼叫家人");
        sosOverlayView.startSosFlow(new SosOverlayView.SosActionListener() {
            @Override
            public void onCountdownTick(int secondsLeft) {
                vibrateShort();
            }

            @Override
            public void onExecuteSos() {
                executeSosSmsAndCall();
            }

            @Override
            public void onCancelSos() {
                stopSpeaking();
                Toast.makeText(MainActivity.this, "已取消紧急求救", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void executeSosSmsAndCall() {
        raiseVolumeAsync(true);

        List<FamilyContact> all = prefs.getContacts();
        List<FamilyContact> sosTargets = new ArrayList<>();
        for (FamilyContact c : all) {
            if (c.phone != null && !c.phone.trim().isEmpty() && c.isSos) {
                sosTargets.add(c);
            }
        }
        if (sosTargets.isEmpty()) {
            for (FamilyContact c : all) {
                if (c.phone != null && !c.phone.trim().isEmpty()) {
                    sosTargets.add(c);
                }
            }
        }

        if (sosTargets.isEmpty()) {
            sosOverlayView.updateProgressStatus("尚未配置紧急联系人电话号码\n正在为您打开紧急拨号盘...");
            handler.postDelayed(() -> {
                sosOverlayView.dismissAfterCall();
                openDialer();
            }, 1100);
            return;
        }

        String locText = buildBestEffortLocationText();
        String smsBody = "【SOS紧急求救】我在手机桌面按下了紧急求救键！请立刻联系确认我的安全！" + locText;

        int smsSentCount = 0;
        if (checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) {
            try {
                SmsManager smsManager = getSystemService(SmsManager.class);
                if (smsManager == null) smsManager = SmsManager.getDefault();
                for (FamilyContact target : sosTargets) {
                    String cleanNum = target.phone.replaceAll("[^0-9+]", "");
                    ArrayList<String> parts = smsManager.divideMessage(smsBody);
                    smsManager.sendMultipartTextMessage(cleanNum, null, parts, null, null);
                    smsSentCount++;
                }
            } catch (Exception ignored) {
            }
        }

        FamilyContact primary = sosTargets.get(0);
        String status = "已向 " + smsSentCount + " 位紧急联系人发送位置短信\n"
                + "正在呼叫：" + primary.name + " (" + primary.phone + ")";
        sosOverlayView.updateProgressStatus(status);
        speakText("已发送求救短信，正在呼叫" + primary.name);

        handler.postDelayed(() -> {
            sosOverlayView.dismissAfterCall();
            placeDirectPhoneCall(primary.phone, true);
        }, 950);
    }

    private String buildBestEffortLocationText() {
        try {
            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                    && checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                return "";
            }
            LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
            if (lm == null) return "";
            Location best = null;
            String[] providers = {LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER};
            for (String p : providers) {
                try {
                    Location l = lm.getLastKnownLocation(p);
                    if (l != null && (best == null || l.getTime() > best.getTime())) {
                        best = l;
                    }
                } catch (Exception ignored) {
                }
            }
            if (best != null) {
                String lat = String.format(Locale.US, "%.5f", best.getLatitude());
                String lon = String.format(Locale.US, "%.5f", best.getLongitude());
                return " 当前定位：https://uri.amap.com/marker?position=" + lon + "," + lat + " (北纬" + lat + ",东经" + lon + ")";
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    // AudioService may block for seconds. Never wait for it before placing a call.
    private static final java.util.concurrent.atomic.AtomicBoolean volumeBusy =
            new java.util.concurrent.atomic.AtomicBoolean();

    private void raiseVolumeAsync(boolean sos) {
        if (!volumeBusy.compareAndSet(false, true)) return;
        Context app = getApplicationContext();
        new Thread(() -> {
            try {
                AudioManager am = app.getSystemService(AudioManager.class);
                if (am == null) return;
                am.setStreamVolume(AudioManager.STREAM_VOICE_CALL,
                        am.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL), 0);
                if (sos) {
                    am.setStreamVolume(AudioManager.STREAM_MUSIC,
                            am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), 0);
                }
            } catch (RuntimeException e) {
                HealthLog.record(app, null, "系统未允许自动调节音量");
            } finally {
                volumeBusy.set(false);
            }
        }, "call-volume").start();
    }

    private void placeDirectPhoneCall(String rawPhone) {
        placeDirectPhoneCall(rawPhone, false);
    }

    private void placeDirectPhoneCall(String rawPhone, boolean sos) {
        String cleanPhone = rawPhone.replaceAll("[^0-9+*#]", "");
        if (cleanPhone.isEmpty()) return;
        boolean autoSpeaker = prefs.isAutoSpeakerEnabled();
        Uri uri = Uri.parse("tel:" + cleanPhone);
        try {
            if (checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                Intent callIntent = new Intent(Intent.ACTION_CALL, uri);
                if (autoSpeaker) {
                    callIntent.putExtra(TelecomManager.EXTRA_START_CALL_WITH_SPEAKERPHONE, true);
                }
                callIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(callIntent);
                if (autoSpeaker && !sos) raiseVolumeAsync(false);
            } else {
                requestPermissions(new String[]{Manifest.permission.CALL_PHONE}, REQ_PERMISSIONS);
                Intent dialIntent = new Intent(Intent.ACTION_DIAL, uri);
                dialIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(dialIntent);
            }
        } catch (Exception e) {
            startActivity(new Intent(Intent.ACTION_DIAL, uri));
        }
    }

    /**
     * 原生级灵敏长按（约 0.5 秒）或连点 3 次进入子女后台，单击轻提示防老人误触
     */
    private void setupAdminHiddenGesture(View triggerView) {
        triggerView.setClickable(true);
        triggerView.setLongClickable(true);
        triggerView.setOnLongClickListener(v -> {
            openAdminWithOptionalBind(-1);
            return true;
        });
        triggerView.setOnClickListener(v -> {
            long now = System.currentTimeMillis();
            if (now - lastClockTapMs < 650) {
                rapidClockTapCount++;
            } else {
                rapidClockTapCount = 1;
            }
            lastClockTapMs = now;
            if (rapidClockTapCount >= 3) {
                rapidClockTapCount = 0;
                openAdminWithOptionalBind(-1);
            } else if (rapidClockTapCount == 1) {
                Toast.makeText(MainActivity.this, "请按住「设置」不松手 1 秒进入子女管理", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void openAdminWithOptionalBind(final int autoBindIndex) {
        vibrateShort();
        if (prefs.isAdminSessionActive()) {
            launchAdminActivity(autoBindIndex);
            return;
        }

        final EditText pinInput = UiKit.styledEditText(
                this, "请输入管理密码（初始 1234）", "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);

        UiKit.showCustomDialog(this,
                "子女管理验证",
                "请输入管理密码（验证一次后 30 分钟内免重复输入）：",
                pinInput,
                "进入后台", () -> {
                    String entered = pinInput.getText().toString().trim();
                    if (entered.equals(prefs.getAdminPin())) {
                        prefs.markAdminSessionUnlocked();
                        launchAdminActivity(autoBindIndex);
                    } else {
                        Toast.makeText(MainActivity.this, "密码不正确", Toast.LENGTH_SHORT).show();
                    }
                },
                "取消", null);
    }

    private void launchAdminActivity(int autoBindIndex) {
        Intent intent = new Intent(MainActivity.this, AdminActivity.class);
        if (autoBindIndex >= 0) {
            intent.putExtra(AdminActivity.EXTRA_AUTO_BIND_INDEX, autoBindIndex);
        }
        startActivity(intent);
    }

    private void showDefaultLauncherSetupDialog() {
        UiKit.showCustomDialog(this, "设置默认桌面",
                "在系统弹窗中选择「长久老人桌面」。如没有弹窗，请在子女设置中打开系统桌面列表。设置后请重新启动手机，解锁并按主页键确认。",
                null, "去设置", () -> HomeSetup.request(this), "稍后", null);
    }

    private void openDialer() {
        try {
            Intent intent = new Intent(Intent.ACTION_DIAL);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "无法打开电话拨号盘", Toast.LENGTH_SHORT).show();
        }
    }

    private void openWeChat() {
        PackageManager pm = getPackageManager();
        Intent launch = pm.getLaunchIntentForPackage("com.tencent.mm");
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(launch);
        } else {
            Toast.makeText(this, "手机尚未安装微信", Toast.LENGTH_LONG).show();
        }
    }

    private void openSmsApp() {
        try {
            String defSms = Telephony.Sms.getDefaultSmsPackage(this);
            if (defSms != null) {
                Intent launch = getPackageManager().getLaunchIntentForPackage(defSms);
                if (launch != null) {
                    startActivity(launch);
                    return;
                }
            }
            Intent smsIntent = new Intent(Intent.ACTION_MAIN);
            smsIntent.addCategory(Intent.CATEGORY_APP_MESSAGING);
            startActivity(smsIntent);
        } catch (Exception e) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("sms:")));
            } catch (Exception ignored) {
                Toast.makeText(this, "未找到短信应用", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void openCameraApp() {
        try {
            Intent cam = new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
            cam.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(cam);
        } catch (Exception e) {
            Intent fallback = getPackageManager().getLaunchIntentForPackage("com.android.camera");
            if (fallback != null) {
                startActivity(fallback);
            } else {
                Toast.makeText(this, "无法打开相机", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void openGalleryApp() {
        String[] galleryPkgs = {"com.vivo.gallery", "com.android.gallery3d", "com.google.android.apps.photos"};
        PackageManager pm = getPackageManager();
        for (String pkg : galleryPkgs) {
            Intent launch = pm.getLaunchIntentForPackage(pkg);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(launch);
                return;
            }
        }
        try {
            Intent gal = new Intent(Intent.ACTION_MAIN);
            gal.addCategory(Intent.CATEGORY_APP_GALLERY);
            gal.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(gal);
        } catch (Exception e) {
            try {
                Intent viewImg = new Intent(Intent.ACTION_VIEW);
                viewImg.setType("image/*");
                viewImg.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(viewImg);
            } catch (Exception ignored) {
                Toast.makeText(this, "未找到相册应用", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void initFlashlight() {
        try {
            cameraManager = (CameraManager) getSystemService(CAMERA_SERVICE);
            if (cameraManager != null) {
                for (String id : cameraManager.getCameraIdList()) {
                    CameraCharacteristics cc = cameraManager.getCameraCharacteristics(id);
                    Boolean hasFlash = cc.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                    Integer facing = cc.get(CameraCharacteristics.LENS_FACING);
                    if (Boolean.TRUE.equals(hasFlash)
                            && (facing == null || facing == CameraCharacteristics.LENS_FACING_BACK)) {
                        torchCameraId = id;
                        break;
                    }
                }
                cameraManager.registerTorchCallback(torchCallback, handler);
            }
        } catch (Exception ignored) {
        }
    }

    private void toggleFlashlight() {
        if (cameraManager == null || torchCameraId == null) {
            Toast.makeText(this, "当前设备不支持手电筒", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            boolean next = !isTorchOn;
            cameraManager.setTorchMode(torchCameraId, next);
            isTorchOn = next;
            updateTorchUi();
            speakText(isTorchOn ? "手电筒已打开" : "手电筒已关闭");
        } catch (Exception e) {
            Toast.makeText(this, "手电筒切换失败", Toast.LENGTH_SHORT).show();
        }
    }

    private void updateTorchUi() {
        if (torchLabelView == null || torchIconBadge == null) return;
        if (isTorchOn) {
            torchIconBadge.updateAppearance(UiKit.VectorIconBadge.ICON_TORCH_ON, 0xFFFDE047, 0xFFF59E0B);
            torchLabelView.setText("已开启");
            torchLabelView.setTextColor(0xFFB45309);
        } else {
            torchIconBadge.updateAppearance(UiKit.VectorIconBadge.ICON_TORCH_OFF, 0xFF64748B, 0xFF475569);
            torchLabelView.setText("手电筒");
            torchLabelView.setTextColor(0xFF334155);
        }
    }

    private void initTts() {
        try {
            tts = new TextToSpeech(this, status -> {
                if (status == TextToSpeech.SUCCESS && tts != null) {
                    int r = tts.setLanguage(Locale.CHINA);
                    ttsReady = (r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED);
                }
            });
        } catch (Exception ignored) {
        }
    }

    private void speakText(String text) {
        if (!prefs.isVoiceTtsEnabled() || !ttsReady || tts == null) return;
        try {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "elder_utt");
        } catch (Exception ignored) {
        }
    }

    private void stopSpeaking() {
        if (tts != null) {
            try {
                tts.stop();
            } catch (Exception ignored) {
            }
        }
    }

    private void updateClockAndBattery() {
        Date now = new Date();
        SimpleDateFormat hm = new SimpleDateFormat("HH:mm", Locale.CHINA);
        SimpleDateFormat md = new SimpleDateFormat("M月d日", Locale.CHINA);
        Calendar cal = Calendar.getInstance();
        String wk = WEEKDAYS[cal.get(Calendar.DAY_OF_WEEK) - 1];
        clockView.setText(hm.format(now));

        String chargeTag = isCharging ? "充电 " : "电量 ";
        dateBatteryView.setText(md.format(now) + " " + wk + " · " + chargeTag + batteryPct + "%");
        if (batteryPct <= 20 && !isCharging) {
            dateBatteryView.setTextColor(UiKit.ACCENT_RED);
        } else {
            dateBatteryView.setTextColor(UiKit.TEXT_SECONDARY);
        }
    }

    private void refreshMissedCallsBadge() {
        if (checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) return;
        TextView badge = missedCallBadge;
        android.content.ContentResolver resolver = getContentResolver();
        // The call log provider can still be starting after a reboot or busy after a call.
        CALL_LOG_WORKER.execute(() -> {
            String where = CallLog.Calls.TYPE + "=" + CallLog.Calls.MISSED_TYPE + " AND " + CallLog.Calls.NEW + "=1";
            try (Cursor c = resolver.query(CallLog.Calls.CONTENT_URI,
                    new String[]{CallLog.Calls._ID}, where, null, null)) {
                int missed = c == null ? 0 : c.getCount();
                if (missed > 0) handler.post(() -> {
                    if (badge != missedCallBadge || isDestroyed()) return;
                    badge.setText(missed > 99 ? "99" : String.valueOf(missed));
                    badge.setVisibility(View.VISIBLE);
                });
            } catch (RuntimeException e) {
                android.util.Log.w("MainActivity", "Missed call count unavailable");
            }
        });
    }

    private void requestEssentialPermissionsIfFirstRun() {
        if (prefs.isFirstGuideShown()) return;
        String[] perms = {
                Manifest.permission.CALL_PHONE,
                Manifest.permission.SEND_SMS,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.READ_CALL_LOG,
                Manifest.permission.READ_CONTACTS
        };
        List<String> missing = new ArrayList<>();
        for (String p : perms) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) {
                missing.add(p);
            }
        }
        if (!missing.isEmpty()) {
            requestPermissions(missing.toArray(new String[0]), REQ_PERMISSIONS);
        }
        prefs.setFirstGuideShown(true);
    }

    private void registerBackLock() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    this::handleSafeBackAction
            );
        }
    }

    private void handleSafeBackAction() {
        if (callOverlayView != null && callOverlayView.getVisibility() == View.VISIBLE) {
            callOverlayView.cancelAndDismiss();
            return;
        }
        if (sosOverlayView != null && sosOverlayView.getVisibility() == View.VISIBLE) {
            sosOverlayView.cancelSos();
            return;
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        handleSafeBackAction();
    }

    private void vibrateShort() {
        try {
            Vibrator vib = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vib != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vib.vibrate(VibrationEffect.createOneShot(30, VibrationEffect.DEFAULT_AMPLITUDE));
                } else {
                    vib.vibrate(30);
                }
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_USER_UNLOCKED);
        filter.addAction(Intent.ACTION_TIME_TICK);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_BATTERY_CHANGED);
        registerReceiver(timeAndBatteryReceiver, filter);

        updateClockAndBattery();
        refreshDesktop();
    }

    private void refreshDesktop() {
        boolean unlocked = getSystemService(android.os.UserManager.class).isUserUnlocked();
        if (unlocked && !unlockedInitialized) {
            unlockedInitialized = true;
            initTts();
            requestEssentialPermissionsIfFirstRun();
        }
        // Before first unlock, HOME may still resolve to a temporary system activity.
        defaultHomeBanner.setVisibility(unlocked && HomeSetup.read(this) != HomeState.DEFAULT
                ? View.VISIBLE : View.GONE);
        renderFamilyContacts();
        renderAppTiles();
        renderBottomDock();
        if (unlocked) refreshMissedCallsBadge();
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            unregisterReceiver(timeAndBatteryReceiver);
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (cameraManager != null) {
            try {
                cameraManager.unregisterTorchCallback(torchCallback);
            } catch (Exception ignored) {
            }
        }
        if (tts != null) {
            try {
                tts.shutdown();
            } catch (Exception ignored) {
            }
        }
    }
}
