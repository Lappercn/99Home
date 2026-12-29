package com.changjiu.elderlauncher;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.app.Dialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.graphics.drawable.ColorDrawable;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.changjiu.elderlauncher.data.LauncherPrefs;
import com.changjiu.elderlauncher.model.FamilyContact;
import com.changjiu.elderlauncher.service.ElderGuardService;
import com.changjiu.elderlauncher.ui.AvatarRenderer;
import com.changjiu.elderlauncher.ui.UiKit;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class AdminActivity extends Activity {

    public static final String EXTRA_AUTO_BIND_INDEX = "extra_auto_bind_index";

    private static volatile boolean adminActive = false;
    private static volatile long adminSubActivityUntilMs = 0L;

    public static boolean isAdminForeground() {
        return adminActive || System.currentTimeMillis() < adminSubActivityUntilMs;
    }

    private static final int REQ_PICK_AVATAR = 2001;
    private static final int REQ_READ_CONTACTS_MULTI = 2003;
    private static final int REQ_READ_CONTACTS_SINGLE = 2004;

    private static final int[] RING_PALETTE = {
            0xFF22C55E,
            0xFFEC4899,
            0xFFF59E0B,
            0xFF0EA5E9,
            0xFF8B5CF6,
            0xFFF97316
    };

    private static class SysContactEntry {
        String name;
        String phone;
        String normalizedPhone;
        String photoUri;
    }

    private static class InstalledAppEntry {
        String label;
        String packageName;
        Drawable icon;
    }

    private LauncherPrefs prefs;
    private LinearLayout contactsListBox;
    private LinearLayout extraAppsListBox;
    private TextView defaultHomeStatusPill;
    private TextView guardStatusPill;
    private TextView tempInstallStatusTv;

    private TextView segGridBtn;
    private TextView segTwoBtn;
    private TextView segRingBtn;

    private int pendingPhotoContactIndex = -1;
    private int pendingBindContactIndex = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new LauncherPrefs(this);
        buildCleanAdminUi();

        int autoBindIdx = getIntent().getIntExtra(EXTRA_AUTO_BIND_INDEX, -1);
        if (autoBindIdx >= 0) {
            getWindow().getDecorView().post(() -> openSingleBindContactSheet(autoBindIdx));
        }
    }

    private void showPicker(Dialog dialog, LinearLayout sheet) {
        dialog.setContentView(sheet);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            int width = getResources().getDisplayMetrics().widthPixels;
            window.setLayout(Math.min(width - UiKit.dp(this, 24), UiKit.dp(this, 520)),
                    WindowManager.LayoutParams.MATCH_PARENT);
        }
        dialog.show();
    }

    private void buildCleanAdminUi() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(UiKit.BG_PAGE);

        // Keep all three regions measurable, even with large accessibility fonts.
        LinearLayout topNav = new LinearLayout(this);
        topNav.setGravity(Gravity.CENTER_VERTICAL);
        topNav.setBaselineAligned(false);
        topNav.setBackgroundColor(UiKit.BG_CARD);
        topNav.setElevation(UiKit.dp(this, 2));
        int edge = UiKit.dp(this, 10);
        topNav.setPadding(edge, UiKit.dp(this, 7), edge, UiKit.dp(this, 7));

        TextView backBtn = UiKit.pillButton(this, "‹ 返回", 0xFFF1F5F9, UiKit.TEXT_PRIMARY,
                14, 14, 8, 6, v -> finish());
        backBtn.setContentDescription("返回老人桌面");
        topNav.addView(backBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView pageTitle = new TextView(this);
        pageTitle.setText("子女设置");
        pageTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        pageTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        pageTitle.setTextColor(UiKit.TEXT_PRIMARY);
        pageTitle.setGravity(Gravity.CENTER);
        topNav.addView(pageTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.8f));

        TextView indexBtn = UiKit.pillButton(this, "目录", 0xFFEFF6FF, UiKit.ACCENT_BLUE,
                14, 14, 8, 6, null);
        topNav.addView(indexBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        page.addView(topNav, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 2. 滚动主内容区
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int padH = UiKit.dp(this, 10);
        content.setPadding(padH, UiKit.dp(this, 12), padH, UiKit.dp(this, 36));

        // ========== 卡片一：基于手机通讯录直接勾选与编辑家人 ==========
        LinearLayout cardContacts = createSectionCard(content, "家人和紧急联系人",
                "点照片可更换头像，点「编辑」可设置求救联系人。");

        // 醒目的全宽通讯录批量勾选主按钮
        TextView batchPickBtn = UiKit.pillButton(this, "从通讯录添加家人",
                UiKit.ACCENT_BLUE, Color.WHITE, 15, 14, 14, 13, v -> openBatchContactsChecklistModal());
        LinearLayout.LayoutParams bpLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bpLp.bottomMargin = UiKit.dp(this, 12);
        cardContacts.addView(batchPickBtn, bpLp);

        contactsListBox = new LinearLayout(this);
        contactsListBox.setOrientation(LinearLayout.VERTICAL);
        cardContacts.addView(contactsListBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView btnAddManual = UiKit.pillButton(this, "＋ 手动添加家人",
                0xFFF1F5F9, UiKit.TEXT_PRIMARY, 14, 12, 12, 11, v -> showEditContactModal(-1));
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        addLp.topMargin = UiKit.dp(this, 12);
        cardContacts.addView(btnAddManual, addLp);

        // ========== 新增卡片：子女授权老人使用的附加应用（如快手、抖音、戏曲等） ==========
        LinearLayout cardExtraApps = createSectionCard(content, "桌面应用",
                "最多选 4 个应用，显示在家人照片下方。");

        extraAppsListBox = new LinearLayout(this);
        extraAppsListBox.setOrientation(LinearLayout.VERTICAL);
        cardExtraApps.addView(extraAppsListBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView btnPickApps = UiKit.pillButton(this, "＋ 选择应用",
                0xFFEFF6FF, UiKit.ACCENT_BLUE, 15, 14, 14, 12, v -> openAllowedAppsPickerModal());
        LinearLayout.LayoutParams paLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        paLp.topMargin = UiKit.dp(this, 10);
        cardExtraApps.addView(btnPickApps, paLp);

        // ========== 卡片二：桌面布局样式与语音辅助 ==========
        LinearLayout cardLayout = createSectionCard(content, "布局和声音",
                "家人照片的排列方式");

        LinearLayout segTrack = new LinearLayout(this);
        segTrack.setOrientation(LinearLayout.HORIZONTAL);
        int trackPad = UiKit.dp(this, 4);
        segTrack.setPadding(trackPad, trackPad, trackPad, trackPad);
        segTrack.setBackground(UiKit.cardDrawable(this, 0xFFF1F5F9, 14, 0, 0));

        segGridBtn = createSegmentTab("双列", () -> selectLayoutMode("grid"));
        segTwoBtn = createSegmentTab("双人", () -> selectLayoutMode("two"));
        segRingBtn = createSegmentTab("圆形", () -> selectLayoutMode("ring"));

        segTrack.addView(segGridBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        segTrack.addView(segTwoBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        segTrack.addView(segRingBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        cardLayout.addView(segTrack, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        addThinDivider(cardLayout);
        addToggleSettingRow(cardLayout, "自动免提",
                "拨号时请求免提，调大通话音量。",
                prefs.isAutoSpeakerEnabled(), prefs::setAutoSpeakerEnabled);

        addThinDivider(cardLayout);
        addToggleSettingRow(cardLayout, "语音播报",
                "拨号或使用手电筒时播报。",
                prefs.isVoiceTtsEnabled(), prefs::setVoiceTtsEnabled);

        LinearLayout homeCard = createSectionCard(content, "系统默认桌面",
                "若按首页键仍回到 vivo 桌面，请在「更换系统桌面」中关闭「点击主屏键锁定系统桌面」。");
        defaultHomeStatusPill = createStatusBannerPill();
        homeCard.addView(defaultHomeStatusPill);
        addThinDivider(homeCard);
        addNavActionRow(homeCard, "设为默认桌面",
                "在系统弹窗中选择「长久老人桌面」并确认", v -> HomeSetup.request(this));
        addThinDivider(homeCard);
        addNavActionRow(homeCard, "切换桌面",
                "打开系统桌面列表，也可恢复原桌面。", v -> HomeSetup.openSettings(this));
        addThinDivider(homeCard);
        addNavActionRow(homeCard, "检查桌面状态",
                "查看最近的启动和异常记录。", v -> showHealthLog());

        // ========== 卡片四：防广告、防未知安装与悬浮回桌面键 ==========
        LinearLayout cardShield = createSectionCard(content, "守护盾",
                "可选功能，关闭不影响默认桌面。");

        guardStatusPill = createStatusBannerPill();
        cardShield.addView(guardStatusPill);

        TextView openAccBtn = UiKit.pillButton(this, "检查无障碍权限",
                UiKit.ACCENT_GREEN, Color.WHITE, 15, 14, 14, 12, v -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                        Toast.makeText(this, "需要辅助功能时，请检查「长久桌面守护盾」开关", Toast.LENGTH_LONG).show();
                    } catch (Exception ignored) {
                    }
                });
        LinearLayout.LayoutParams accBtnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        accBtnLp.topMargin = UiKit.dp(this, 10);
        cardShield.addView(openAccBtn, accBtnLp);

        addThinDivider(cardShield);
        addToggleSettingRow(cardShield, "安装防护",
                "拦截未知应用安装和快应用跳转。",
                prefs.isBlockInstallEnabled(), checked -> {
                    prefs.setBlockInstallEnabled(checked);
                    refreshLiveStatuses();
                });

        addThinDivider(cardShield);
        addToggleSettingRow(cardShield, "跳过开屏广告",
                "尝试点击应用的「跳过」按钮。",
                prefs.isSkipSplashAdEnabled(), prefs::setSkipSplashAdEnabled);

        addThinDivider(cardShield);
        addToggleSettingRow(cardShield, "连续误触保护",
                "在陌生页面连续点击时返回桌面。",
                prefs.isRapidTapFuseEnabled(), prefs::setRapidTapFuseEnabled);

        addThinDivider(cardShield);
        addToggleSettingRow(cardShield, "回桌面悬浮球",
                "在其他应用中，点右侧悬浮球回家。",
                prefs.isFloatingHomeEnabled(), prefs::setFloatingHomeEnabled);

        addThinDivider(cardShield);
        tempInstallStatusTv = new TextView(this);
        tempInstallStatusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tempInstallStatusTv.setTextColor(UiKit.TEXT_SECONDARY);
        LinearLayout.LayoutParams tisLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tisLp.topMargin = UiKit.dp(this, 10);
        cardShield.addView(tempInstallStatusTv, tisLp);

        TextView allow5MinBtn = UiKit.pillButton(this, "暂停拦截 5 分钟",
                0xFFF1F5F9, UiKit.TEXT_PRIMARY, 14, 12, 12, 11, v -> {
                    prefs.allowInstallTemporarily(5 * 60 * 1000L);
                    refreshLiveStatuses();
                    Toast.makeText(this, "已暂停守护盾的安装拦截 5 分钟", Toast.LENGTH_SHORT).show();
                });
        LinearLayout.LayoutParams a5Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        a5Lp.topMargin = UiKit.dp(this, 8);
        cardShield.addView(allow5MinBtn, a5Lp);

        // ========== 卡片五：后台免验证开关与系统原生设置 ==========
        LinearLayout cardSystem = createSectionCard(content, "权限和密码", null);
        addNavActionRow(cardSystem, "检查应用权限",
                "检查电话、短信和定位等权限。", v -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + getPackageName())));
                    } catch (RuntimeException e) {
                        Toast.makeText(this, "请在系统设置中打开长久老人桌面的应用信息", Toast.LENGTH_LONG).show();
                    }
                });
        addThinDivider(cardSystem);
        addToggleSettingRow(cardSystem, "管理密码锁",
                "开启后，进入子女设置需要密码。",
                prefs.isRequireAdminPin(), prefs::setRequireAdminPin);
        addThinDivider(cardSystem);
        addNavActionRow(cardSystem, "修改管理密码",
                "设置 4 至 6 位数字密码。", v -> showChangePinModal());
        addThinDivider(cardSystem);
        addNavActionRow(cardSystem, "手机系统设置",
                "调整 Wi-Fi、移动网络、铃声音量或系统更新", v -> startActivity(new Intent(Settings.ACTION_SETTINGS)));

        indexBtn.setOnClickListener(anchor -> {
            android.widget.PopupMenu menu = new android.widget.PopupMenu(this, anchor);
            View[] sections = {cardContacts, cardExtraApps, cardLayout, homeCard, cardShield, cardSystem};
            String[] labels = {"家人和求救", "桌面应用", "布局和声音", "默认桌面", "守护盾", "权限和密码"};
            for (int i = 0; i < sections.length; i++) {
                View section = sections[i];
                menu.getMenu().add(labels[i]).setOnMenuItemClickListener(item -> {
                    scroll.smoothScrollTo(0, Math.max(0, section.getTop() - UiKit.dp(this, 10)));
                    return true;
                });
            }
            menu.show();
        });

        scroll.addView(content);
        page.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(page);

        refreshContactsList();
        refreshExtraAppsList();
        selectLayoutMode(prefs.getLayoutMode());
    }

    private void refreshExtraAppsList() {
        if (extraAppsListBox == null) return;
        extraAppsListBox.removeAllViews();
        final List<String> allowed = prefs.getAllowedExtraApps();
        if (allowed.isEmpty()) {
            TextView emptyTv = new TextView(this);
            emptyTv.setText("尚未添加应用");
            emptyTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            emptyTv.setTextColor(UiKit.TEXT_SECONDARY);
            extraAppsListBox.addView(emptyTv);
            return;
        }

        PackageManager pm = getPackageManager();
        for (int i = 0; i < allowed.size(); i++) {
            final String pkg = allowed.get(i);
            String label = pkg;
            Drawable icon = null;
            try {
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                CharSequence cs = pm.getApplicationLabel(ai);
                if (cs != null) label = cs.toString();
                icon = pm.getApplicationIcon(ai);
            } catch (Exception ignored) {
            }

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            int pad = UiKit.dp(this, 10);
            row.setPadding(pad, pad, pad, pad);
            row.setBackground(UiKit.cardDrawable(this, UiKit.BG_SUBCARD, 14, UiKit.BORDER_LIGHT, 1f));
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) rLp.topMargin = UiKit.dp(this, 8);

            if (icon != null) {
                ImageView iv = new ImageView(this);
                iv.setImageDrawable(icon);
                int s = UiKit.dp(this, 36);
                row.addView(iv, new LinearLayout.LayoutParams(s, s));
            }

            TextView nameTv = new TextView(this);
            nameTv.setText(label);
            nameTv.setEllipsize(TextUtils.TruncateAt.END);
            nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            nameTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            nameTv.setTextColor(UiKit.TEXT_PRIMARY);
            nameTv.setMaxLines(2);
            LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            nLp.leftMargin = UiKit.dp(this, 12);
            row.addView(nameTv, nLp);

            TextView removeBtn = UiKit.pillButton(this, "移除", 0xFFFEF2F2, 0xFFDC2626,
                    13, 10, 12, 6, v -> {
                        allowed.remove(pkg);
                        prefs.saveAllowedExtraApps(allowed);
                        refreshExtraAppsList();
                    });
            row.addView(removeBtn);

            extraAppsListBox.addView(row, rLp);
        }
    }

    private List<InstalledAppEntry> queryLaunchableApps() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN, null);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> list = pm.queryIntentActivities(main, 0);

        Set<String> skipBuiltins = new HashSet<>();
        skipBuiltins.add(getPackageName());
        skipBuiltins.add("com.android.dialer");
        skipBuiltins.add("com.android.contacts");
        skipBuiltins.add("com.android.mms");
        skipBuiltins.add("com.android.settings");

        Map<String, InstalledAppEntry> map = new LinkedHashMap<>();
        if (list != null) {
            for (ResolveInfo ri : list) {
                if (ri.activityInfo == null || ri.activityInfo.packageName == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (skipBuiltins.contains(pkg) || map.containsKey(pkg)) continue;
                InstalledAppEntry entry = new InstalledAppEntry();
                entry.packageName = pkg;
                CharSequence lb = ri.loadLabel(pm);
                entry.label = lb != null ? lb.toString().trim() : pkg;
                entry.icon = ri.loadIcon(pm);
                map.put(pkg, entry);
            }
        }

        List<InstalledAppEntry> res = new ArrayList<>(map.values());
        res.sort((a, b) -> {
            boolean aPop = isPopularElderApp(a.packageName, a.label);
            boolean bPop = isPopularElderApp(b.packageName, b.label);
            if (aPop != bPop) return aPop ? -1 : 1;
            return a.label.compareToIgnoreCase(b.label);
        });
        return res;
    }

    private boolean isPopularElderApp(String pkg, String label) {
        return pkg.contains("gifmaker") || pkg.contains("kuaishou") || label.contains("快手")
                || pkg.contains("aweme") || label.contains("抖音")
                || label.contains("头条") || label.contains("西瓜")
                || label.contains("支付宝") || label.contains("拼多多");
    }

    private void openAllowedAppsPickerModal() {
        final List<InstalledAppEntry> apps = queryLaunchableApps();
        if (apps.isEmpty()) {
            Toast.makeText(this, "未扫描到可添加的其他应用", Toast.LENGTH_SHORT).show();
            return;
        }

        final Set<String> selectedPkgs = new HashSet<>(prefs.getAllowedExtraApps());

        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        int pad = UiKit.dp(this, 14);
        sheet.setPadding(pad, pad, pad, pad);
        sheet.setBackground(UiKit.cardDrawable(this, UiKit.BG_CARD, 24, 0, 0));

        TextView titleTv = new TextView(this);
        titleTv.setText("选择桌面应用");
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleTv.setTextColor(UiKit.TEXT_PRIMARY);
        sheet.addView(titleTv);

        TextView subTv = new TextView(this);
        subTv.setText("最多选择 4 个应用。");
        subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        subTv.setTextColor(UiKit.TEXT_SECONDARY);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = UiKit.dp(this, 4);
        sheet.addView(subTv, subLp);

        final EditText searchEt = UiKit.styledEditText(this, "搜索应用", "", InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = UiKit.dp(this, 10);
        sLp.bottomMargin = UiKit.dp(this, 10);
        sheet.addView(searchEt, sLp);

        ScrollView listScroll = new ScrollView(this);
        final LinearLayout itemsBox = new LinearLayout(this);
        itemsBox.setOrientation(LinearLayout.VERTICAL);
        listScroll.addView(itemsBox);
        sheet.addView(listScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final TextView confirmBtn = UiKit.pillButton(this, "保存所选应用", UiKit.ACCENT_BLUE, Color.WHITE,
                15, 14, 14, 12, null);

        final Runnable renderAppRows = () -> {
            itemsBox.removeAllViews();
            String kw = searchEt.getText().toString().trim().toLowerCase();
            for (final InstalledAppEntry app : apps) {
                if (!kw.isEmpty() && !app.label.toLowerCase().contains(kw)) continue;

                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                int p = UiKit.dp(this, 10);
                row.setPadding(p, p, p, p);
                row.setBackground(UiKit.clickableCard(this, UiKit.BG_SUBCARD, 14, UiKit.BORDER_LIGHT, 1f));
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rLp.bottomMargin = UiKit.dp(this, 8);

                ImageView iv = new ImageView(this);
                iv.setImageDrawable(app.icon);
                int iconPx = UiKit.dp(this, 38);
                row.addView(iv, new LinearLayout.LayoutParams(iconPx, iconPx));

                TextView nTv = new TextView(this);
                nTv.setText(app.label);
                nTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
                nTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                nTv.setTextColor(UiKit.TEXT_PRIMARY);
                nTv.setMaxLines(2);
                nTv.setEllipsize(TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                nLp.leftMargin = UiKit.dp(this, 12);
                row.addView(nTv, nLp);

                final TextView badge = new TextView(this);
                badge.setGravity(Gravity.CENTER);
                int bSize = UiKit.dp(this, 32);
                styleCheckBadge(badge, selectedPkgs.contains(app.packageName));
                row.addView(badge, new LinearLayout.LayoutParams(bSize, bSize));

                row.setOnClickListener(v -> {
                    if (selectedPkgs.contains(app.packageName)) {
                        selectedPkgs.remove(app.packageName);
                    } else {
                        selectedPkgs.add(app.packageName);
                    }
                    styleCheckBadge(badge, selectedPkgs.contains(app.packageName));
                    confirmBtn.setText("保存（" + selectedPkgs.size() + "）");
                });
                itemsBox.addView(row, rLp);
            }
            confirmBtn.setText("保存（" + selectedPkgs.size() + "）");
        };

        searchEt.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                renderAppRows.run();
            }
            @Override
            public void afterTextChanged(Editable s) {}
        });
        renderAppRows.run();

        confirmBtn.setOnClickListener(v -> {
            dialog.dismiss();
            prefs.saveAllowedExtraApps(new ArrayList<>(selectedPkgs));
            refreshExtraAppsList();
            Toast.makeText(this, "已更新桌面附加应用", Toast.LENGTH_SHORT).show();
        });

        LinearLayout footRow = new LinearLayout(this);
        footRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fLp.topMargin = UiKit.dp(this, 14);

        TextView cancelBtn = UiKit.pillButton(this, "取消", 0xFFF1F5F9, UiKit.TEXT_SECONDARY,
                15, 14, 12, 12, v -> dialog.dismiss());
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cLp.rightMargin = UiKit.dp(this, 10);
        LinearLayout.LayoutParams okLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f);

        footRow.addView(cancelBtn, cLp);
        footRow.addView(confirmBtn, okLp);
        sheet.addView(footRow, fLp);

        showPicker(dialog, sheet);
    }

    /**
     * 读取手机系统通讯录全部联系人（自动去重并提取姓名、手机号、通讯录头像 URI）
     */
    private List<SysContactEntry> queryPhonebookContacts() {
        Map<String, SysContactEntry> dedupMap = new LinkedHashMap<>();
        String[] projection = {
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.PHOTO_URI
        };
        try (Cursor c = getContentResolver().query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC")) {
            if (c != null) {
                while (c.moveToNext()) {
                    String name = c.getString(0);
                    String rawNum = c.getString(1);
                    String photoUri = c.getString(2);
                    if (rawNum == null) continue;
                    String norm = normalizePhone(rawNum);
                    if (norm.isEmpty()) continue;
                    if (!dedupMap.containsKey(norm)) {
                        SysContactEntry e = new SysContactEntry();
                        e.name = (name != null && !name.trim().isEmpty()) ? name.trim() : rawNum.trim();
                        e.phone = rawNum.trim();
                        e.normalizedPhone = norm;
                        e.photoUri = photoUri;
                        dedupMap.put(norm, e);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return new ArrayList<>(dedupMap.values());
    }

    private String normalizePhone(String raw) {
        if (raw == null) return "";
        String digits = raw.replaceAll("[^0-9]", "");
        if (digits.startsWith("86") && digits.length() == 13) {
            digits = digits.substring(2);
        }
        return digits;
    }

    /**
     * 模式 A：直接打开手机通讯录列表进行多选勾选，一键生成/同步桌面家人卡片（自动带入通讯录头像和号码）
     */
    private void openBatchContactsChecklistModal() {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, REQ_READ_CONTACTS_MULTI);
            return;
        }
        final List<SysContactEntry> allSys = queryPhonebookContacts();
        if (allSys.isEmpty()) {
            Toast.makeText(this, "手机通讯录中暂无联系人，可点击手动新建卡片", Toast.LENGTH_LONG).show();
            return;
        }

        final List<FamilyContact> existing = prefs.getContacts();
        final Set<String> selectedNorms = new HashSet<>();
        for (FamilyContact fc : existing) {
            String n = normalizePhone(fc.phone);
            if (!n.isEmpty()) selectedNorms.add(n);
        }

        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        int pad = UiKit.dp(this, 14);
        sheet.setPadding(pad, pad, pad, pad);
        sheet.setBackground(UiKit.cardDrawable(this, UiKit.BG_CARD, 24, 0, 0));

        TextView titleTv = new TextView(this);
        titleTv.setText("选择家人");
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleTv.setTextColor(UiKit.TEXT_PRIMARY);
        sheet.addView(titleTv);

        TextView subTv = new TextView(this);
        subTv.setText("可多选，自动带入头像和号码。");
        subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        subTv.setTextColor(UiKit.TEXT_SECONDARY);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = UiKit.dp(this, 4);
        sheet.addView(subTv, subLp);

        final EditText searchEt = UiKit.styledEditText(this, "搜索姓名或号码", "", InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = UiKit.dp(this, 10);
        sLp.bottomMargin = UiKit.dp(this, 10);
        sheet.addView(searchEt, sLp);

        ScrollView listScroll = new ScrollView(this);
        LinearLayout.LayoutParams lsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);

        final LinearLayout itemsBox = new LinearLayout(this);
        itemsBox.setOrientation(LinearLayout.VERTICAL);
        listScroll.addView(itemsBox);
        sheet.addView(listScroll, lsLp);

        final TextView confirmBtn = UiKit.pillButton(this, "完成勾选", UiKit.ACCENT_BLUE, Color.WHITE,
                16, 14, 14, 12, null);

        final Runnable renderFilterList = () -> {
            itemsBox.removeAllViews();
            String kw = searchEt.getText().toString().trim().toLowerCase();
            for (final SysContactEntry entry : allSys) {
                if (!kw.isEmpty() && !entry.name.toLowerCase().contains(kw) && !entry.phone.contains(kw)) {
                    continue;
                }
                final boolean isSel = selectedNorms.contains(entry.normalizedPhone);
                LinearLayout row = buildContactPickerRow(entry, true, isSel);
                row.setOnClickListener(v -> {
                    if (selectedNorms.contains(entry.normalizedPhone)) {
                        selectedNorms.remove(entry.normalizedPhone);
                    } else {
                        selectedNorms.add(entry.normalizedPhone);
                    }
                    confirmBtn.setText("添加（" + selectedNorms.size() + "）");
                    // 立即刷新当前行选中态
                    TextView checkBadge = (TextView) row.getChildAt(2);
                    styleCheckBadge(checkBadge, selectedNorms.contains(entry.normalizedPhone));
                });
                itemsBox.addView(row);
            }
            confirmBtn.setText("添加（" + selectedNorms.size() + "）");
        };

        searchEt.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                renderFilterList.run();
            }
            @Override
            public void afterTextChanged(Editable s) {}
        });

        renderFilterList.run();

        confirmBtn.setOnClickListener(v -> {
            dialog.dismiss();
            applyBatchSelection(allSys, selectedNorms);
        });

        LinearLayout bottomRow = new LinearLayout(this);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brLp.topMargin = UiKit.dp(this, 14);

        TextView cancelBtn = UiKit.pillButton(this, "取消", 0xFFF1F5F9, UiKit.TEXT_SECONDARY,
                15, 14, 12, 12, v -> dialog.dismiss());
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cLp.rightMargin = UiKit.dp(this, 10);
        LinearLayout.LayoutParams okLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f);

        bottomRow.addView(cancelBtn, cLp);
        bottomRow.addView(confirmBtn, okLp);
        sheet.addView(bottomRow, brLp);

        showPicker(dialog, sheet);
    }

    private void applyBatchSelection(List<SysContactEntry> allSys, Set<String> selectedNorms) {
        List<FamilyContact> current = prefs.getContacts();
        List<FamilyContact> updated = new ArrayList<>();
        Set<String> alreadyKept = new HashSet<>();

        // 1. 保留已绑定且仍在勾选集合中的卡片（保留已设好的自定义称呼与照片），移除未填号码的空白占位卡
        for (FamilyContact fc : current) {
            String norm = normalizePhone(fc.phone);
            if (!norm.isEmpty() && selectedNorms.contains(norm)) {
                updated.add(fc);
                alreadyKept.add(norm);
            }
        }

        // 2. 将新勾选的通讯录联系人加入列表，并自动导入通讯录照片（如有）
        for (SysContactEntry entry : allSys) {
            if (selectedNorms.contains(entry.normalizedPhone) && !alreadyKept.contains(entry.normalizedPhone)) {
                String id = UUID.randomUUID().toString();
                String savedPhoto = "";
                if (entry.photoUri != null && !entry.photoUri.isEmpty()) {
                    String p = AvatarRenderer.saveCroppedAvatarFromUri(this, Uri.parse(entry.photoUri), id);
                    if (p != null) savedPhoto = p;
                }
                int idx = updated.size();
                FamilyContact added = new FamilyContact(
                        id,
                        entry.name,
                        entry.phone,
                        RING_PALETTE[idx % RING_PALETTE.length],
                        savedPhoto,
                        true,
                        idx % 4
                );
                updated.add(added);
                alreadyKept.add(entry.normalizedPhone);
            }
        }

        prefs.saveContacts(updated);
        refreshContactsList();
        Toast.makeText(this, "已更新桌面联系人（共 " + updated.size() + " 人）", Toast.LENGTH_SHORT).show();
    }

    /**
     * 模式 B：为某一张指定卡片（如「儿子」）一键从通讯录点选绑定号码，保留原有亲切称呼或直接采用通讯录姓名
     */
    private void openSingleBindContactSheet(final int cardIndex) {
        pendingBindContactIndex = cardIndex;
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, REQ_READ_CONTACTS_SINGLE);
            return;
        }

        final List<FamilyContact> cards = prefs.getContacts();
        if (cardIndex < 0 || cardIndex >= cards.size()) return;
        final FamilyContact targetCard = cards.get(cardIndex);

        final List<SysContactEntry> allSys = queryPhonebookContacts();
        if (allSys.isEmpty()) {
            // 通讯录为空时退回手动编辑框
            showEditContactModal(cardIndex);
            return;
        }

        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        int pad = UiKit.dp(this, 14);
        sheet.setPadding(pad, pad, pad, pad);
        sheet.setBackground(UiKit.cardDrawable(this, UiKit.BG_CARD, 24, 0, 0));

        TextView titleTv = new TextView(this);
        titleTv.setText("为「" + targetCard.name + "」选择号码");
        titleTv.setMaxLines(2);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleTv.setTextColor(UiKit.TEXT_PRIMARY);
        sheet.addView(titleTv);

        TextView subTv = new TextView(this);
        subTv.setText("点选联系人即可绑定号码。");
        subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        subTv.setTextColor(UiKit.TEXT_SECONDARY);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = UiKit.dp(this, 4);
        sheet.addView(subTv, subLp);

        final EditText searchEt = UiKit.styledEditText(this, "搜索姓名或号码", "", InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = UiKit.dp(this, 10);
        sLp.bottomMargin = UiKit.dp(this, 10);
        sheet.addView(searchEt, sLp);

        ScrollView listScroll = new ScrollView(this);
        final LinearLayout itemsBox = new LinearLayout(this);
        itemsBox.setOrientation(LinearLayout.VERTICAL);
        listScroll.addView(itemsBox);
        sheet.addView(listScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final Runnable renderList = () -> {
            itemsBox.removeAllViews();
            String kw = searchEt.getText().toString().trim().toLowerCase();
            for (final SysContactEntry entry : allSys) {
                if (!kw.isEmpty() && !entry.name.toLowerCase().contains(kw) && !entry.phone.contains(kw)) {
                    continue;
                }
                LinearLayout row = buildContactPickerRow(entry, false, false);
                row.setOnClickListener(v -> {
                    dialog.dismiss();
                    targetCard.phone = entry.phone;
                    // 若卡片还是默认的“紧急联系人”或空白名，自动换成通讯录真名；若是“儿子/女儿/老伴”则保留亲切称呼
                    if ("紧急联系人".equals(targetCard.name) || "家人".equals(targetCard.name) || targetCard.name.isEmpty()) {
                        targetCard.name = entry.name;
                    }
                    if ((targetCard.avatarPath == null || targetCard.avatarPath.isEmpty())
                            && entry.photoUri != null && !entry.photoUri.isEmpty()) {
                        String saved = AvatarRenderer.saveCroppedAvatarFromUri(
                                AdminActivity.this, Uri.parse(entry.photoUri), targetCard.id);
                        if (saved != null) targetCard.avatarPath = saved;
                    }
                    prefs.saveContacts(cards);
                    refreshContactsList();
                    Toast.makeText(AdminActivity.this,
                            "已将「" + targetCard.name + "」绑定至 " + entry.name + " (" + entry.phone + ")",
                            Toast.LENGTH_SHORT).show();
                });
                itemsBox.addView(row);
            }
        };

        searchEt.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                renderList.run();
            }
            @Override
            public void afterTextChanged(Editable s) {}
        });
        renderList.run();

        LinearLayout footRow = new LinearLayout(this);
        footRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fLp.topMargin = UiKit.dp(this, 12);

        TextView manualBtn = UiKit.pillButton(this, "手动输入", 0xFFEFF6FF, UiKit.ACCENT_BLUE,
                14, 12, 10, 11, v -> {
                    dialog.dismiss();
                    showEditContactModal(cardIndex);
                });
        TextView closeBtn = UiKit.pillButton(this, "关闭", 0xFFF1F5F9, UiKit.TEXT_SECONDARY,
                14, 12, 10, 11, v -> dialog.dismiss());

        LinearLayout.LayoutParams m1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        m1.rightMargin = UiKit.dp(this, 10);
        LinearLayout.LayoutParams m2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        footRow.addView(manualBtn, m1);
        footRow.addView(closeBtn, m2);
        sheet.addView(footRow, fLp);

        showPicker(dialog, sheet);
    }

    private LinearLayout buildContactPickerRow(SysContactEntry entry, boolean checkMode, boolean checked) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int padH = UiKit.dp(this, 10);
        int padV = UiKit.dp(this, 10);
        row.setPadding(padH, padV, padH, padV);
        row.setBackground(UiKit.clickableCard(this, UiKit.BG_SUBCARD, 14, UiKit.BORDER_LIGHT, 1f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = UiKit.dp(this, 8);
        row.setLayoutParams(lp);

        // 首字圆形头像徽章
        TextView initialCircle = new TextView(this);
        String firstChar = entry.name.isEmpty() ? "#" : entry.name.substring(0, 1);
        initialCircle.setText(firstChar);
        initialCircle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        initialCircle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        initialCircle.setTextColor(UiKit.ACCENT_BLUE);
        initialCircle.setGravity(Gravity.CENTER);
        int cSize = UiKit.dp(this, 40);
        initialCircle.setBackground(UiKit.cardDrawable(this, 0xFFDBEAFE, 20, 0, 0));
        row.addView(initialCircle, new LinearLayout.LayoutParams(cSize, cSize));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        colLp.leftMargin = UiKit.dp(this, 12);
        colLp.rightMargin = UiKit.dp(this, 8);

        TextView nTv = new TextView(this);
        nTv.setText(entry.name);
        nTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        nTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        nTv.setTextColor(UiKit.TEXT_PRIMARY);
        nTv.setMaxLines(2);
        nTv.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(nTv);

        TextView pTv = new TextView(this);
        pTv.setText(entry.phone);
        pTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        pTv.setTextColor(UiKit.TEXT_SECONDARY);
        pTv.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
        col.addView(pTv);

        row.addView(col, colLp);

        if (checkMode) {
            TextView badge = new TextView(this);
            badge.setGravity(Gravity.CENTER);
            int bSize = UiKit.dp(this, 32);
            styleCheckBadge(badge, checked);
            row.addView(badge, new LinearLayout.LayoutParams(bSize, bSize));
        } else {
            TextView bindLabel = new TextView(this);
            bindLabel.setText("选择");
            bindLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            bindLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            bindLabel.setTextColor(UiKit.ACCENT_BLUE);
            bindLabel.setPadding(UiKit.dp(this, 10), UiKit.dp(this, 5), UiKit.dp(this, 10), UiKit.dp(this, 5));
            bindLabel.setBackground(UiKit.cardDrawable(this, 0xFFEFF6FF, 10, 0, 0));
            row.addView(bindLabel);
        }
        return row;
    }

    private void styleCheckBadge(TextView badge, boolean checked) {
        if (checked) {
            badge.setText("✓");
            badge.setIncludeFontPadding(false);
            badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            badge.setTypeface(Typeface.DEFAULT_BOLD);
            badge.setTextColor(Color.WHITE);
            badge.setBackground(UiKit.cardDrawable(this, UiKit.ACCENT_BLUE, 13, 0, 0));
        } else {
            badge.setText("");
            badge.setBackground(UiKit.cardDrawable(this, Color.WHITE, 13, 0xFFCBD5E1, 1.5f));
        }
    }

    private LinearLayout createSectionCard(LinearLayout container, String title, String desc) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = UiKit.dp(this, 13);
        card.setPadding(pad, pad, pad, pad);
        card.setBackground(UiKit.cardDrawable(this, UiKit.BG_CARD, 20, 0xFFE8ECF2, 1f));
        card.setElevation(UiKit.dp(this, 1.5f));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = UiKit.dp(this, 14);

        TextView titleTv = new TextView(this);
        titleTv.setText(title);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleTv.setTextColor(UiKit.TEXT_PRIMARY);
        card.addView(titleTv);

        if (desc != null && !desc.isEmpty()) {
            TextView descTv = new TextView(this);
            descTv.setText(desc);
            descTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            descTv.setTextColor(UiKit.TEXT_SECONDARY);
            descTv.setLineSpacing(UiKit.dp(this, 3), 1f);
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dLp.topMargin = UiKit.dp(this, 4);
            dLp.bottomMargin = UiKit.dp(this, 12);
            card.addView(descTv, dLp);
        } else {
            View sp = new View(this);
            card.addView(sp, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 6)));
        }

        container.addView(card, lp);
        return card;
    }

    private TextView createStatusBannerPill() {
        TextView tv = new TextView(this);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        int padH = UiKit.dp(this, 12);
        int padV = UiKit.dp(this, 9);
        tv.setPadding(padH, padV, padH, padV);
        return tv;
    }

    private void addThinDivider(LinearLayout card) {
        View div = new View(this);
        div.setBackgroundColor(0xFFF1F5F9);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 1));
        lp.topMargin = UiKit.dp(this, 10);
        lp.bottomMargin = UiKit.dp(this, 6);
        card.addView(div, lp);
    }

    private void addToggleSettingRow(LinearLayout card, String title, String subtitle,
                                     boolean initialChecked, UiKit.PillToggleView.OnToggleListener onToggle) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, UiKit.dp(this, 6), 0, UiKit.dp(this, 4));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView tTv = new TextView(this);
        tTv.setText(title);
        tTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tTv.setTextColor(UiKit.TEXT_PRIMARY);
        textCol.addView(tTv);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sTv = new TextView(this);
            sTv.setText(subtitle);
            sTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            sTv.setTextColor(UiKit.TEXT_SECONDARY);
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sLp.topMargin = UiKit.dp(this, 2);
            textCol.addView(sTv, sLp);
        }

        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        colLp.rightMargin = UiKit.dp(this, 14);
        row.addView(textCol, colLp);

        final UiKit.PillToggleView toggle = new UiKit.PillToggleView(this, initialChecked, onToggle);
        row.addView(toggle);

        row.setOnClickListener(v -> toggle.setChecked(!toggle.isChecked(), true));
        card.addView(row);
    }

    private void addNavActionRow(LinearLayout card, String title, String subtitle, View.OnClickListener onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int padV = UiKit.dp(this, 8);
        row.setPadding(UiKit.dp(this, 4), padV, UiKit.dp(this, 4), padV);
        row.setBackground(UiKit.clickableCard(this, Color.TRANSPARENT, 12, 0, 0));
        row.setOnClickListener(onClick);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView tTv = new TextView(this);
        tTv.setText(title);
        tTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tTv.setTextColor(UiKit.TEXT_PRIMARY);
        textCol.addView(tTv);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sTv = new TextView(this);
            sTv.setText(subtitle);
            sTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            sTv.setTextColor(UiKit.TEXT_SECONDARY);
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sLp.topMargin = UiKit.dp(this, 2);
            textCol.addView(sTv, sLp);
        }

        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        colLp.rightMargin = UiKit.dp(this, 10);
        row.addView(textCol, colLp);

        TextView arrow = new TextView(this);
        arrow.setText("›");
        arrow.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        arrow.setTextColor(0xFF94A3B8);
        row.addView(arrow);

        card.addView(row);
    }

    private TextView createSegmentTab(String label, Runnable onSelect) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setMinHeight(UiKit.dp(this, 48));
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(UiKit.dp(this, 6), UiKit.dp(this, 9), UiKit.dp(this, 6), UiKit.dp(this, 9));
        tv.setOnClickListener(v -> onSelect.run());
        return tv;
    }

    private void selectLayoutMode(String mode) {
        prefs.setLayoutMode(mode);
        styleSegment(segGridBtn, "grid".equals(mode));
        styleSegment(segTwoBtn, "two".equals(mode));
        styleSegment(segRingBtn, "ring".equals(mode));
    }

    private void styleSegment(TextView tab, boolean active) {
        if (active) {
            tab.setBackground(UiKit.cardDrawable(this, Color.WHITE, 10, 0xFFE2E8F0, 1f));
            tab.setTextColor(UiKit.ACCENT_BLUE);
            tab.setElevation(UiKit.dp(this, 1.5f));
        } else {
            tab.setBackground(null);
            tab.setTextColor(UiKit.TEXT_SECONDARY);
            tab.setElevation(0f);
        }
    }

    private void refreshContactsList() {
        contactsListBox.removeAllViews();
        List<FamilyContact> list = prefs.getContacts();

        for (int i = 0; i < list.size(); i++) {
            final int idx = i;
            FamilyContact c = list.get(i);

            LinearLayout subCard = new LinearLayout(this);
            subCard.setOrientation(LinearLayout.VERTICAL);
            int pad = UiKit.dp(this, 10);
            subCard.setPadding(pad, pad, pad, pad);
            subCard.setBackground(UiKit.cardDrawable(this, UiKit.BG_SUBCARD, 16, UiKit.BORDER_LIGHT, 1f));
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) cardLp.topMargin = UiKit.dp(this, 10);

            // 上层：头像 + 全宽姓名与号码
            LinearLayout topRow = new LinearLayout(this);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);

            int avPx = UiKit.dp(this, 54);
            Bitmap bmp = AvatarRenderer.createCircularAvatarBitmap(this, c, avPx, 3f);
            ImageView avatarIv = new ImageView(this);
            avatarIv.setImageBitmap(bmp);
            avatarIv.setOnClickListener(v -> launchPhotoPicker(idx));
            topRow.addView(avatarIv, new LinearLayout.LayoutParams(avPx, avPx));

            LinearLayout infoCol = new LinearLayout(this);
            infoCol.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            infoLp.leftMargin = UiKit.dp(this, 12);

            LinearLayout nameLine = new LinearLayout(this);
            nameLine.setOrientation(LinearLayout.HORIZONTAL);
            nameLine.setGravity(Gravity.CENTER_VERTICAL);

            TextView nameTv = new TextView(this);
            nameTv.setText((idx + 1) + ". " + c.name);
            nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
            nameTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            nameTv.setTextColor(UiKit.TEXT_PRIMARY);
            nameTv.setMaxLines(2);
            nameTv.setEllipsize(TextUtils.TruncateAt.END);
            nameLine.addView(nameTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (c.isSos) {
                TextView sosTag = new TextView(this);
                sosTag.setText("SOS");
                sosTag.setContentDescription("紧急求救联系人");
                sosTag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                sosTag.setTypeface(Typeface.DEFAULT_BOLD);
                sosTag.setTextColor(Color.WHITE);
                sosTag.setSingleLine(true);
                sosTag.setPadding(UiKit.dp(this, 6), UiKit.dp(this, 2), UiKit.dp(this, 6), UiKit.dp(this, 2));
                sosTag.setBackground(UiKit.cardDrawable(this, UiKit.ACCENT_RED, 6, 0, 0));
                LinearLayout.LayoutParams tagLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                tagLp.leftMargin = UiKit.dp(this, 8);
                nameLine.addView(sosTag, tagLp);
            }
            infoCol.addView(nameLine);

            boolean emptyPhone = (c.phone == null || c.phone.trim().isEmpty());
            TextView phoneTv = new TextView(this);
            phoneTv.setText(emptyPhone ? "未设置号码" : c.phone);
            phoneTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            phoneTv.setTextColor(emptyPhone ? UiKit.ACCENT_BLUE : UiKit.TEXT_SECONDARY);
            phoneTv.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
            LinearLayout.LayoutParams phLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            phLp.topMargin = UiKit.dp(this, 3);
            infoCol.addView(phoneTv, phLp);

            topRow.addView(infoCol, infoLp);
            subCard.addView(topRow);

            // 下层：三等分胶囊按钮（选通讯录 / 更换照片 / 改名或删除）
            LinearLayout actionBar = new LinearLayout(this);
            actionBar.setOrientation(LinearLayout.HORIZONTAL);
            actionBar.setBaselineAligned(false);
            actionBar.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            actLp.topMargin = UiKit.dp(this, 10);

            TextView btnBind = UiKit.pillButton(this, "选号码", 0xFFEFF6FF, UiKit.ACCENT_BLUE,
                    13, 10, 4, 8, v -> openSingleBindContactSheet(idx));
            TextView btnPhoto = UiKit.pillButton(this, "换照片", 0xFFF0FDF4, UiKit.ACCENT_GREEN,
                    13, 10, 4, 8, v -> launchPhotoPicker(idx));
            TextView btnEdit = UiKit.pillButton(this, "编辑", 0xFFFFFFFF, UiKit.TEXT_PRIMARY,
                    13, 10, 4, 8, v -> showEditContactModal(idx));
            btnEdit.setBackground(UiKit.clickableCard(this, Color.WHITE, 10, UiKit.BORDER_LIGHT, 1f));

            int gap = UiKit.dp(this, 6);
            LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            b1.rightMargin = gap;
            LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            b2.rightMargin = gap;
            LinearLayout.LayoutParams b3 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);

            btnBind.setContentDescription("从通讯录选择号码");
            btnEdit.setContentDescription("编辑或删除家人卡片");
            actionBar.addView(btnBind, b1);
            actionBar.addView(btnPhoto, b2);
            actionBar.addView(btnEdit, b3);
            subCard.addView(actionBar, actLp);

            contactsListBox.addView(subCard, cardLp);
        }
    }

    private void showEditContactModal(final int index) {
        final List<FamilyContact> list = prefs.getContacts();
        final boolean isNew = (index < 0 || index >= list.size());
        final FamilyContact editing = isNew
                ? new FamilyContact(UUID.randomUUID().toString(), "", "",
                RING_PALETTE[list.size() % RING_PALETTE.length], "", true, list.size() % 4)
                : list.get(index);

        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);

        final Dialog[] dlgRef = new Dialog[1];

        if (!isNew) {
            TextView quickPickBtn = UiKit.pillButton(this, "从通讯录选择",
                    0xFFEFF6FF, UiKit.ACCENT_BLUE, 14, 12, 12, 10, v -> {
                        if (dlgRef[0] != null) dlgRef[0].dismiss();
                        openSingleBindContactSheet(index);
                    });
            LinearLayout.LayoutParams qpLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            qpLp.bottomMargin = UiKit.dp(this, 12);
            form.addView(quickPickBtn, qpLp);
        }

        TextView lbl1 = new TextView(this);
        lbl1.setText("桌面显示的称呼");
        lbl1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        lbl1.setTextColor(UiKit.TEXT_SECONDARY);
        form.addView(lbl1);

        final EditText nameEt = UiKit.styledEditText(this, "例如：女儿", editing.name, InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nLp.topMargin = UiKit.dp(this, 6);
        form.addView(nameEt, nLp);

        TextView lbl2 = new TextView(this);
        lbl2.setText("电话号码");
        lbl2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        lbl2.setTextColor(UiKit.TEXT_SECONDARY);
        LinearLayout.LayoutParams l2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        l2Lp.topMargin = UiKit.dp(this, 12);
        form.addView(lbl2, l2Lp);

        final EditText phoneEt = UiKit.styledEditText(this, "手机或固话号码", editing.phone, InputType.TYPE_CLASS_PHONE);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pLp.topMargin = UiKit.dp(this, 6);
        form.addView(phoneEt, pLp);

        LinearLayout sosRow = new LinearLayout(this);
        sosRow.setOrientation(LinearLayout.HORIZONTAL);
        sosRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srLp.topMargin = UiKit.dp(this, 14);

        TextView sosLbl = new TextView(this);
        sosLbl.setText("设为求救联系人");
        sosLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        sosLbl.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        sosLbl.setTextColor(UiKit.TEXT_PRIMARY);
        sosRow.addView(sosLbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final UiKit.PillToggleView sosToggle = new UiKit.PillToggleView(this, editing.isSos, null);
        sosRow.addView(sosToggle);
        sosRow.setOnClickListener(v -> sosToggle.setChecked(!sosToggle.isChecked(), false));
        form.addView(sosRow, srLp);

        if (!isNew) {
            LinearLayout manageRow = new LinearLayout(this);
            manageRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams mrLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mrLp.topMargin = UiKit.dp(this, 14);

            if (index > 0) {
                TextView topBtn = UiKit.pillButton(this, "置顶", 0xFFF1F5F9, UiKit.TEXT_PRIMARY,
                        13, 10, 8, 9, v -> {
                            if (dlgRef[0] != null) dlgRef[0].dismiss();
                            FamilyContact item = list.remove(index);
                            list.add(0, item);
                            prefs.saveContacts(list);
                            refreshContactsList();
                        });
                LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                tLp.rightMargin = UiKit.dp(this, 8);
                manageRow.addView(topBtn, tLp);
            }

            TextView delBtn = UiKit.pillButton(this, "删除卡片", 0xFFFEF2F2, 0xFFDC2626,
                    13, 10, 8, 9, v -> {
                        if (dlgRef[0] != null) dlgRef[0].dismiss();
                        list.remove(index);
                        prefs.saveContacts(list);
                        refreshContactsList();
                    });
            manageRow.addView(delBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            form.addView(manageRow, mrLp);
        }

        dlgRef[0] = UiKit.showCustomDialog(this,
                isNew ? "新建家人卡片" : "编辑「" + editing.name + "」",
                null,
                form,
                "保存", () -> {
                    String n = nameEt.getText().toString().trim();
                    String p = phoneEt.getText().toString().trim();
                    if (n.isEmpty()) n = "家人";
                    editing.name = n;
                    editing.phone = p;
                    editing.isSos = sosToggle.isChecked();
                    if (isNew) {
                        list.add(editing);
                    }
                    prefs.saveContacts(list);
                    refreshContactsList();
                },
                "取消", null);
    }

    private void showChangePinModal() {
        final EditText et = UiKit.styledEditText(this, "输入新密码", prefs.getAdminPin(),
                InputType.TYPE_CLASS_NUMBER);

        UiKit.showCustomDialog(this,
                "修改管理密码",
                "设置新的 4~6 位纯数字密码：",
                et,
                "保存", () -> {
                    String np = et.getText().toString().trim();
                    if (np.length() < 4) {
                        Toast.makeText(this, "密码至少需要 4 位数字", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    prefs.setAdminPin(np);
                    Toast.makeText(this, "管理密码已更新为：" + np, Toast.LENGTH_LONG).show();
                },
                "取消", null);
    }

    private void launchPhotoPicker(int contactIndex) {
        pendingPhotoContactIndex = contactIndex;
        adminSubActivityUntilMs = System.currentTimeMillis() + 60_000L;
        try {
            Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
            pick.setType("image/*");
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(Intent.createChooser(pick, "选择家人的清晰照片"), REQ_PICK_AVATAR);
        } catch (Exception e) {
            Toast.makeText(this, "无法打开相册选择图片", Toast.LENGTH_SHORT).show();
        }
    }

    // Android stores both "package/.Service" and "package/package.Service".
    private Boolean isGuardConfigured() {
        try {
            String enabled = Settings.Secure.getString(getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (enabled == null) return false;
            ComponentName expected = new ComponentName(this, ElderGuardService.class);
            for (String entry : enabled.split(":")) {
                if (expected.equals(ComponentName.unflattenFromString(entry))) return true;
            }
            return false;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private void setStatus(TextView pill, String message, boolean ok) {
        pill.setText("● " + message);
        pill.setTextColor(ok ? 0xFF15803D : 0xFFB45309);
        pill.setBackground(UiKit.cardDrawable(this, ok ? 0xFFDCFCE7 : 0xFFFEF3C7,
                12, ok ? 0xFFBBF7D0 : 0xFFFDE68A, 1f));
    }

    private void refreshLiveStatuses() {
        HomeState home = HomeSetup.read(this);
        setStatus(defaultHomeStatusPill, home.message, home == HomeState.DEFAULT);

        boolean running = ElderGuardService.isServiceRunning();
        Boolean configured = isGuardConfigured();
        String status;
        if (running) status = "守护盾已连接";
        else if (configured == null) status = "守护盾未连接，无法读取授权状态";
        else if (configured) status = "守护盾已授权但未连接，请在无障碍设置中检查开关";
        else status = "守护盾未开启（可选）";
        setStatus(guardStatusPill, status, running);
        HealthLog.record(this, "guard", status);

        long rem = prefs.getInstallAllowedRemainingSec();
        String install = !running ? "服务未连接" : !prefs.isBlockInstallEnabled() ? "已关闭"
                : rem > 0 ? "已暂停，剩余 " + rem + " 秒" : "已开启";
        tempInstallStatusTv.setText("守护盾安装拦截：" + install);
        tempInstallStatusTv.setTextColor(UiKit.TEXT_SECONDARY);
    }

    private void showHealthLog() {
        refreshLiveStatuses();
        TextView log = new TextView(this);
        log.setTextSize(14);
        log.setLineSpacing(UiKit.dp(this, 4), 1);
        log.setTextColor(UiKit.TEXT_PRIMARY);
        log.setText(HealthLog.history(this));
        Dialog dialog = UiKit.showCustomDialog(this, "桌面检查 · 本机记录",
                defaultHomeStatusPill.getText() + "\n" + guardStatusPill.getText(),
                log, "知道了", null, null, null);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            new Thread(() -> {
                String summary = recentFailure();
                runOnUiThread(() -> {
                    if (!isDestroyed() && dialog.isShowing()) {
                        log.setText(summary + "\n\n" + HealthLog.history(this));
                    }
                });
            }, "desktop-diagnostics").start();
        }
    }

    @android.annotation.TargetApi(30)
    private String recentFailure() {
        try {
            ActivityManager am = getSystemService(ActivityManager.class);
            for (ApplicationExitInfo info : am.getHistoricalProcessExitReasons(getPackageName(), 0, 10)) {
                int reason = info.getReason();
                if (reason == ApplicationExitInfo.REASON_ANR || reason == ApplicationExitInfo.REASON_CRASH
                        || reason == ApplicationExitInfo.REASON_CRASH_NATIVE) {
                    String time = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.CHINA)
                            .format(new java.util.Date(info.getTimestamp()));
                    String type = reason == ApplicationExitInfo.REASON_ANR ? "无响应" : "崩溃";
                    return "系统记录（含旧版本）：最近一次" + type + " " + time;
                }
            }
            return "系统最近的退出记录中无崩溃或无响应。";
        } catch (RuntimeException e) {
            return "无法读取系统退出记录。";
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        adminActive = true;
        adminSubActivityUntilMs = 0L;
        refreshLiveStatuses();
    }

    @Override
    protected void onPause() {
        super.onPause();
        adminActive = false;
    }

    @Override
    protected void onDestroy() {
        adminActive = false;
        adminSubActivityUntilMs = 0L;
        super.onDestroy();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;

        if (requestCode == REQ_PICK_AVATAR && data.getData() != null) {
            List<FamilyContact> list = prefs.getContacts();
            if (pendingPhotoContactIndex >= 0 && pendingPhotoContactIndex < list.size()) {
                FamilyContact target = list.get(pendingPhotoContactIndex);
                String savedPath = AvatarRenderer.saveCroppedAvatarFromUri(this, data.getData(), target.id);
                if (savedPath != null) {
                    target.avatarPath = savedPath;
                    prefs.saveContacts(list);
                    refreshContactsList();
                    Toast.makeText(this, "已更新「" + target.name + "」的照片", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, "读取图片失败，请重试", Toast.LENGTH_SHORT).show();
                }
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            if (requestCode == REQ_READ_CONTACTS_MULTI) {
                openBatchContactsChecklistModal();
            } else if (requestCode == REQ_READ_CONTACTS_SINGLE && pendingBindContactIndex >= 0) {
                openSingleBindContactSheet(pendingBindContactIndex);
            }
        } else {
            Toast.makeText(this, "需要允许读取通讯录权限才能直接从通讯录选人", Toast.LENGTH_LONG).show();
        }
    }
}
