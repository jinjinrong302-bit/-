package com.qixi.seagull;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

/**
 * 七夕海鸥 - 主界面
 * 打开应用：黑色开屏动画 → 主界面（主页 / 权限页）
 * 点“开始匹配”：先检查权限，没有任何授权就不能开始；有授权则顶部弹出人脸识别动画
 */
public class MainActivity extends AppCompatActivity {

    private static final String[] TAB_NAMES = {"主页", "权限", "服务器", "设置"};
    private static final int REQ_STORAGE = 101;

    private static final int GREEN = Color.parseColor("#2EA043");
    private static final int RED = Color.parseColor("#C0392B");

    private SharedPreferences sp;
    private LiquidDock dock;
    private View pageHome, pageTools, pageSettings;
    private SnowView snow;
    private NoticeView notice;
    /** 开始匹配是否已执行过。用静态变量：退到后台、重建界面都保留，只有划掉应用（进程被杀）才会重置 */
    private static boolean matchStarted = false;
    private DynamicIsland island;
    private RollWindow rollWin;
    private ToggleView swStreamer, swSnow, swGlass;
    private View glassTabs;
    private boolean silentTab = false;
    private final java.util.ArrayList<View> glassExtras = new java.util.ArrayList<>();   // 当前页上的玻璃开关/按钮
    private final java.util.ArrayList<View> glassOlds = new java.util.ArrayList<>();     // 对应被暂时隐藏的自绘控件
    private TextView tvLog, tvPermSummary;
    private View cardAdb, cardRoot, cardStorage;
    private TextView stateAdb, stateRoot, stateStorage;
    private int currentPage = 0;

    private boolean adbOk, rootOk, storageOk, suExists;
    private boolean rootChecking = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        if (getSupportActionBar() != null) getSupportActionBar().hide();
        sp = getSharedPreferences("qixi_app", MODE_PRIVATE);
        installCrashRecorder();

        // 开屏动画：只在刚打开应用时播放（旋转屏幕重建时不再播放）
        SplashView splash = findViewById(R.id.splash);
        notice = findViewById(R.id.notice);
        snow = findViewById(R.id.snow);
        island = findViewById(R.id.island);
        int sbh = statusBarHeight();
        findViewById(R.id.content).setPadding(0, sbh, 0, 0);
        island.setCameraTop(sbh);
        if (Build.VERSION.SDK_INT >= 28) {
            android.view.WindowManager.LayoutParams wlp = getWindow().getAttributes();
            wlp.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(wlp);
        }
        rollWin = findViewById(R.id.rollWin);
        island.setOnClickListener(v -> { if (rollWin.isVerified()) openFloat(); else rollWin.open(); });
        rollWin.setCallback(new RollWindow.Callback() {
            @Override public void onOpened() { if (glassTabs != null) glassTabs.setVisibility(View.GONE); setGlassWidgetsVisible(false); }
            @Override public void onClosed() { if (glassTabs != null) glassTabs.setVisibility(View.VISIBLE); setGlassWidgetsVisible(true); }
            @Override public void onVerified() {
                addLog("卡密验证成功");
                ((TextView) findViewById(R.id.tvCardState)).setText("已验证，点灵动岛直接打开悬浮窗");
                // 验证成功：稍等一下，收起卡密窗口，打开系统悬浮窗
                rollWin.postDelayed(() -> {
                    rollWin.close();
                    openFloat();
                }, 600);
            }
            @Override public void onFail() { addLog("卡密验证失败"); }
        });
        if (savedInstanceState == null) {
            applyBars(false);
            splash.start(() -> {
                // 开屏结束 → 弹出公益提示页 → 结束后进入主界面
                ViewGroup parent = (ViewGroup) splash.getParent();
                if (parent != null) parent.removeView(splash);
                notice.start(() -> { applyBars(true); setupGlass(); });
            });
        } else {
            applyBars(true);
            splash.setVisibility(View.GONE);
        }

        // 启动次数：每次打开 +1，保存在本机
        int launches = sp.getInt("launches", 0) + 1;
        sp.edit().putInt("launches", launches).apply();
        ((TextView) findViewById(R.id.tvLaunches)).setText(String.valueOf(launches));
        ((TextView) findViewById(R.id.tvErrors)).setText(String.valueOf(sp.getInt("errors", 0)));

        String version = "1.0";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
        }
        ((TextView) findViewById(R.id.tvVersion)).setText("版本：" + version);

        pageHome = findViewById(R.id.pageHome);
        pageTools = findViewById(R.id.pageTools);
        pageSettings = findViewById(R.id.pageSettings);
        swStreamer = findViewById(R.id.swStreamer);
        swSnow = findViewById(R.id.swSnow);
        swGlass = findViewById(R.id.swGlass);
        tvLog = findViewById(R.id.tvLog);
        tvPermSummary = findViewById(R.id.tvPermSummary);
        cardAdb = findViewById(R.id.cardAdb);
        cardRoot = findViewById(R.id.cardRoot);
        cardStorage = findViewById(R.id.cardStorage);
        stateAdb = findViewById(R.id.stateAdb);
        stateRoot = findViewById(R.id.stateRoot);
        stateStorage = findViewById(R.id.stateStorage);

        // 开始匹配：没有任何授权就不能开始
        View start = findViewById(R.id.btnStart);
        start.setOnClickListener(v -> {
            refreshLocal();
            if (!anyGranted()) {
                addLog("开始匹配失败：没有授权");
                Toast.makeText(this, "还没有授权，请先在「权限」页完成授权", Toast.LENGTH_LONG).show();
                selectTab(1);
                showPage(1);
                return;
            }
            if (matchStarted) {                       // 已经开始过：应用进程还活着就一直算“执行中”
                Toast.makeText(this, "正在执行中", Toast.LENGTH_SHORT).show();
                return;
            }
            matchStarted = true;
            start.setEnabled(false);
            addLog("开始匹配");
            FaceScanPopup.show(this, "识别成功", () -> {
                start.setEnabled(true);
                if (isFinishing()) return;
                if (Build.VERSION.SDK_INT >= 23 && android.provider.Settings.canDrawOverlays(this)) {
                    try {
                        startService(new Intent(this, IslandService.class));   // 系统级灵动岛
                        addLog("识别完成，系统灵动岛弹出");
                    } catch (Exception e) {
                        island.show();
                    }
                } else {
                    island.show();                                              // 没有悬浮窗权限：先用应用内的
                    addLog("识别完成，灵动岛弹出（未授权悬浮窗，仅应用内）");
                }
            });
        });

        // 底部 Dock：主页 / 权限 可切换，其余页面还没做
        dock = findViewById(R.id.dock);
        dock.setListener(index -> onDockSelect(index));

        // 权限页
        cardAdb.setOnClickListener(v -> onAdbClick());
        cardRoot.setOnClickListener(v -> onRootClick());
        cardStorage.setOnClickListener(v -> onStorageClick());
        findViewById(R.id.btnAuth).setOnClickListener(v -> oneKeyAuth());

        Touch.press(start, cardAdb, cardRoot, cardStorage, findViewById(R.id.btnAuth),
                findViewById(R.id.btnFix), findViewById(R.id.btnReset), findViewById(R.id.btnClearLog));
        final TextView tvCard = findViewById(R.id.tvCardState);
        tvCard.setText(rollWin.isVerified() ? "已验证，点灵动岛直接打开悬浮窗" : "未验证，点灵动岛输入卡密");
        findViewById(R.id.btnCardAgain).setOnClickListener(v -> {
            rollWin.setVerified(false);
            tvCard.setText("未验证，点灵动岛输入卡密");
            addLog("卡密状态已清除，需要重新验证");
            Toast.makeText(this, "已清除，点灵动岛重新验证", Toast.LENGTH_SHORT).show();
        });
        Touch.press(findViewById(R.id.btnCardAgain));
        setupSettings();
        swGlass.setChecked(sp.getBoolean("glass", true), false);
        swGlass.setOnChange(on -> {
            sp.edit().putBoolean("glass", on).apply();
            addLog("液态玻璃 Dock" + (on ? "已开启" : "已关闭"));
            Toast.makeText(this, "重启应用后生效", Toast.LENGTH_SHORT).show();
        });
        if (savedInstanceState != null) setupGlass();     // 没有开屏动画时直接创建
        addLog("应用启动");
        reportLastCrash();
    }

    /** 打开系统级悬浮窗；没有「显示在其他应用上层」权限时先跳去授权 */
    private void openFloat() {
        if (isFinishing()) return;
        if (Build.VERSION.SDK_INT >= 23 && !android.provider.Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "请先允许「显示在其他应用上层」，回来再点灵动岛", Toast.LENGTH_LONG).show();
            addLog("请求悬浮窗权限");
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                Toast.makeText(this, "打不开授权页，请在系统设置里手动开启", Toast.LENGTH_LONG).show();
            }
            return;
        }
        if (FloatService.isRunning()) {
            FloatService.requestClose();          // 再点一次灵动岛 = 关闭悬浮窗
            addLog("悬浮窗已关闭");
            return;
        }
        try {
            startService(new Intent(this, FloatService.class));
            addLog("悬浮窗已打开");
        } catch (Exception e) {
            Toast.makeText(this, "悬浮窗启动失败", Toast.LENGTH_SHORT).show();
        }
    }

    private void onDockSelect(int index) {
        if (index == 0 || index == 1 || index == 3) {
            showPage(index);
        } else {
            Toast.makeText(this, TAB_NAMES[index] + "页面敬请期待", Toast.LENGTH_SHORT).show();
            selectTab(currentPage);
        }
    }

    /** 选中某个标签（不触发页面切换回调），两套 Dock 都同步 */
    private void selectTab(int i) {
        dock.select(i, false);
        if (glassTabs != null) {
            silentTab = true;
            Glass.call(glassTabs, "setSelectedIndex", i, true);
            silentTab = false;
        }
    }

    // ---------------- 开源液态玻璃（assets/LiquidGlass.dex）----------------

    /** 把 Dock、开关、主按钮换成开源液态玻璃控件；任何一步失败都继续用自绘控件 */
    private void setupGlass() {
        boolean want = sp.getBoolean("glass", true);
        if (glassTabs != null) return;
        if (!want || !Glass.init(this)) {
            if (want) addLog("液态玻璃库加载失败，已使用自绘控件");
            return;
        }
        try { glassDock(); } catch (Throwable t) { glassTabs = null; dock.setVisibility(View.VISIBLE); }
        refreshGlassWidgets();
    }

    /**
     * 开源库的玻璃控件画在窗口最上层、不认父页面的隐藏，所以只在“当前页”创建，
     * 切走时立刻移除并换回自绘控件，这样不会漏到别的页面或开屏动画上面。
     */
    private void refreshGlassWidgets() {
        for (int i = 0; i < glassExtras.size(); i++) {
            View g = glassExtras.get(i), old = glassOlds.get(i);
            ViewGroup p = (ViewGroup) g.getParent();
            if (p != null) p.removeView(g);
            if (old instanceof ToggleView) {
                ToggleView t = (ToggleView) old;
                t.setPeer(null);
                t.setChecked(sp.getBoolean(t == swStreamer ? "streamer" : t == swSnow ? "snow" : "glass", false), false);
            }
            old.setVisibility(View.VISIBLE);
        }
        glassExtras.clear();
        glassOlds.clear();
    }

    private void setGlassWidgetsVisible(boolean v) {
        for (View g : glassExtras) g.setVisibility(v ? View.VISIBLE : View.GONE);
    }

    private void glassDock() {
        View tabs = Glass.create(this, "LiquidBottomTabs");
        if (tabs == null) return;
        float dp = getResources().getDisplayMetrics().density;
        for (int i = 0; i < TAB_NAMES.length; i++) {
            Glass.call(tabs, "addTabBitmap", dock.renderIcon(i, 96), TAB_NAMES[i]);
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                (int) (getResources().getDisplayMetrics().widthPixels * 0.88f), (int) (66 * dp),
                android.view.Gravity.BOTTOM | android.view.Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = (int) (22 * dp);
        ViewGroup parent = (ViewGroup) dock.getParent();
        parent.addView(tabs, parent.indexOfChild(dock) + 1, lp);
        dock.setVisibility(View.GONE);
        Glass.call(tabs, "setSelectedIndex", currentPage, false);
        Object l = Glass.listener("LiquidBottomTabs$OnTabSelectedListener", (m, a) -> {
            if (m.equals("onTabSelected") && !silentTab && a.length > 1 && a[1] instanceof Integer) {
                final int idx = (Integer) a[1];
                runOnUiThread(() -> onDockSelect(idx));
            }
        });
        Glass.call(tabs, "setOnTabSelectedListener", l);
        glassTabs = tabs;
    }

    // ---------------- 异常记录 ----------------

    private static boolean crashRecorderInstalled = false;

    /** 应用万一闪退，把原因记下来；下次打开会写进「操作日志」并让“异常次数”加一，方便排查 */
    private void installCrashRecorder() {
        if (crashRecorderInstalled) return;
        crashRecorderInstalled = true;
        final SharedPreferences prefs = sp;
        final Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                StackTraceElement[] st = e.getStackTrace();
                String where = st.length > 0 ? st[0].getFileName() + ":" + st[0].getLineNumber() : "?";
                prefs.edit().putString("last_crash", e.getClass().getSimpleName() + " @ " + where).commit();
            } catch (Throwable ignored) {
            }
            if (old != null) old.uncaughtException(t, e);
        });
    }

    private void reportLastCrash() {
        String c = sp.getString("last_crash", "");
        if (c.isEmpty()) return;
        sp.edit().remove("last_crash").putInt("errors", sp.getInt("errors", 0) + 1).apply();
        ((TextView) findViewById(R.id.tvErrors)).setText(String.valueOf(sp.getInt("errors", 0)));
        addLog("上次异常退出：" + c);
    }

    // ---------------- 设置页 ----------------

    private void setupSettings() {
        swStreamer.setChecked(sp.getBoolean("streamer", false), false);
        swSnow.setChecked(sp.getBoolean("snow", false), false);
        snow.setRunning(sp.getBoolean("snow", false));

        // 主播模式：目前只保存状态，还没有实际效果
        swStreamer.setOnChange(on -> {
            sp.edit().putBoolean("streamer", on).apply();
            addLog("主播模式" + (on ? "已开启" : "已关闭"));
        });
        swSnow.setOnChange(on -> {
            sp.edit().putBoolean("snow", on).apply();
            snow.setRunning(on);
            addLog("下雪模式" + (on ? "已开启" : "已关闭"));
        });

        findViewById(R.id.btnFix).setOnClickListener(v -> {
            sp.edit().remove("root_granted").apply();
            rootOk = false;
            refreshAll();
            addLog("一键修复：已重新检测权限");
            Toast.makeText(this, "已重新检测权限", Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.btnReset).setOnClickListener(v -> confirm("重置应用数据",
                "将清空本地记录（日志、开关、授权记录），并恢复默认设置。", () -> {
                    sp.edit().clear().putInt("launches", 1).apply();
                    swStreamer.setChecked(false, true);
                    swSnow.setChecked(false, true);
                    snow.setRunning(false);
                    ((TextView) findViewById(R.id.tvLaunches)).setText("1");
                    ((TextView) findViewById(R.id.tvErrors)).setText("0");
                    rootOk = false;
                    rollWin.setVerified(false);
                    ((TextView) findViewById(R.id.tvCardState)).setText("未验证，点灵动岛输入卡密");
                    refreshAll();
                    addLog("应用数据已重置");
                    Toast.makeText(this, "已重置", Toast.LENGTH_SHORT).show();
                }));

        findViewById(R.id.btnClearLog).setOnClickListener(v -> {
            sp.edit().remove("log").apply();
            renderLog();
            Toast.makeText(this, "日志已清空", Toast.LENGTH_SHORT).show();
        });

        String version = "1.0";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
        }
        ((TextView) findViewById(R.id.tvAbout)).setText(
                "七夕海鸥 · 测试阶段\n版本：" + version + "\n开发者：七夕作者");
        renderLog();
    }

    /** 写一条操作日志：最新的在最上面，最多保存 40 条 */
    private void addLog(String msg) {
        String time = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
        String old = sp.getString("log", "");
        String all = "[" + time + "] " + msg + (old.isEmpty() ? "" : "\n" + old);
        String[] lines = all.split("\n");
        if (lines.length > 40) {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 40; i++) b.append(i > 0 ? "\n" : "").append(lines[i]);
            all = b.toString();
        }
        sp.edit().putString("log", all).apply();
        renderLog();
    }

    private void renderLog() {
        if (tvLog == null) return;
        String all = sp.getString("log", "");
        if (all.isEmpty()) {
            tvLog.setText("暂无记录");
            return;
        }
        String[] lines = all.split("\n");
        StringBuilder b = new StringBuilder();
        int n = Math.min(5, lines.length);
        for (int i = 0; i < n; i++) b.append(i > 0 ? "\n" : "").append(lines[i]);
        tvLog.setText(b.toString());
    }

    private void confirm(String title, String msg, Runnable yes) {
        View v = getLayoutInflater().inflate(R.layout.dialog_confirm, null);
        ((TextView) v.findViewById(R.id.tvConfirmTitle)).setText(title);
        ((TextView) v.findViewById(R.id.tvConfirmMsg)).setText(msg);
        final AlertDialog d = new AlertDialog.Builder(this).setView(v).create();
        Touch.press(v.findViewById(R.id.btnConfirmNo), v.findViewById(R.id.btnConfirmYes));
        v.findViewById(R.id.btnConfirmNo).setOnClickListener(x -> d.dismiss());
        v.findViewById(R.id.btnConfirmYes).setOnClickListener(x -> {
            d.dismiss();
            yes.run();
        });
        if (isFinishing() || isDestroyed()) return;
        d.show();
        if (d.getWindow() != null) {
            d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            d.getWindow().setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.86f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    @Override
    public void onBackPressed() {
        if (rollWin != null && rollWin.isOpen()) rollWin.close();
        else super.onBackPressed();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        // 系统灵动岛在未验证卡密时，会把应用拉到前台并要求弹出卡密窗口
        if (intent != null && intent.getBooleanExtra("open_card", false) && rollWin != null && !rollWin.isOpen()) {
            rollWin.postDelayed(() -> rollWin.open(), 250);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshAll();
    }

    private void showPage(int index) {
        currentPage = index;
        pageHome.setVisibility(index == 0 ? View.VISIBLE : View.GONE);
        pageTools.setVisibility(index == 1 ? View.VISIBLE : View.GONE);
        pageSettings.setVisibility(index == 3 ? View.VISIBLE : View.GONE);
        // 设置页是深色的：Dock、雪花、系统栏一起切到深色
        boolean dark = false;   // 设置页现在是纯白，不再切深色
        dock.setDark(dark);
        snow.setDark(dark);
        if (notice.getVisibility() != View.VISIBLE) applyBars(true);
        if (index == 1 || index == 3) refreshAll();
        refreshGlassWidgets();
    }

    // ---------------- 检测 ----------------

    /** 不会弹窗的检测：ADB、存储、su 文件 */
    private void refreshLocal() {
        adbOk = PermissionHelper.adbGranted(this);
        storageOk = PermissionHelper.storageGranted(this);
        suExists = PermissionHelper.hasSuBinary();
        if (!suExists) rootOk = false;
    }

    private boolean anyGranted() {
        return adbOk || rootOk || storageOk;
    }

    /** 回到页面时刷新。root 只有“以前授权过”才会静默复查，避免一打开就弹 root 申请 */
    private void refreshAll() {
        refreshLocal();
        if (suExists && sp.getBoolean("root_granted", false) && !rootChecking) {
            rootChecking = true;
            PermissionHelper.checkRootAsync(ok -> {
                rootChecking = false;
                rootOk = ok;
                sp.edit().putBoolean("root_granted", ok).apply();
                if (isFinishing() || isDestroyed()) return;
                updateUi();
            });
        }
        updateUi();
    }

    private void updateUi() {
        setState(stateAdb, adbOk, "已授权", "未授权");
        if (rootOk) setState(stateRoot, true, "已授权", "");
        else if (suExists) setState(stateRoot, false, "", "未授权（点击申请）");
        else setState(stateRoot, false, "", "未检测到");
        setState(stateStorage, storageOk, "已授权", "未授权");
        if (tvPermSummary != null) {
            tvPermSummary.setText("ADB " + (adbOk ? "✓" : "✗") + "  |  Root " + (rootOk ? "✓" : "✗")
                    + "  |  存储 " + (storageOk ? "✓" : "✗"));
        }

        // 当前在用的方式：按 ADB → Root → 存储 的顺序，第一个已授权的显示灰底
        cardAdb.setBackgroundResource(R.drawable.card_white);
        cardRoot.setBackgroundResource(R.drawable.card_white);
        cardStorage.setBackgroundResource(R.drawable.card_white);
        if (adbOk) cardAdb.setBackgroundResource(R.drawable.card_selected);
        else if (rootOk) cardRoot.setBackgroundResource(R.drawable.card_selected);
        else if (storageOk) cardStorage.setBackgroundResource(R.drawable.card_selected);
    }

    private void setState(TextView tv, boolean ok, String okText, String badText) {
        tv.setText(ok ? okText : badText);
        tv.setTextColor(ok ? GREEN : RED);
    }

    // ---------------- 授权 ----------------

    private void onAdbClick() {
        if (adbOk) {
            Toast.makeText(this, "ADB 权限已授权", Toast.LENGTH_SHORT).show();
            return;
        }
        showAdbDialog();
    }

    private void showAdbDialog() {
        final String cmd = PermissionHelper.adbCommand(this);
        View v = getLayoutInflater().inflate(R.layout.dialog_adb, null);
        ((TextView) v.findViewById(R.id.tvAdbCmd)).setText(cmd);
        final AlertDialog d = new AlertDialog.Builder(this).setView(v).create();

        Touch.press(v.findViewById(R.id.btnAdbCancel), v.findViewById(R.id.btnAdbCopy));
        v.findViewById(R.id.btnAdbCancel).setOnClickListener(x -> d.dismiss());
        v.findViewById(R.id.btnAdbCopy).setOnClickListener(x -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("adb", cmd));
            Toast.makeText(this, "已复制", Toast.LENGTH_SHORT).show();
            d.dismiss();
        });
        TextView shizuku = v.findViewById(R.id.btnAdbShizuku);
        if (PermissionHelper.shizukuInstalled(this)) {
            shizuku.setVisibility(View.VISIBLE);
            shizuku.setOnClickListener(x -> {
                Intent i = getPackageManager().getLaunchIntentForPackage(PermissionHelper.SHIZUKU_PACKAGE);
                if (i != null) startActivity(i);
                d.dismiss();
            });
        }
        if (isFinishing() || isDestroyed()) return;
        d.show();
        if (d.getWindow() != null) {
            // 去掉系统默认的方形白底，宽度占屏幕 86%
            d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            d.getWindow().setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.86f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void onRootClick() {
        if (rootOk) {
            Toast.makeText(this, "Root 权限已授权", Toast.LENGTH_SHORT).show();
        } else if (!suExists) {
            Toast.makeText(this, "没有检测到 root（找不到 su）", Toast.LENGTH_SHORT).show();
        } else {
            requestRoot();
        }
    }

    private void requestRoot() {
        if (rootChecking) return;
        rootChecking = true;
        Toast.makeText(this, "请在弹出的 root 管理器里点「允许」", Toast.LENGTH_LONG).show();
        PermissionHelper.checkRootAsync(ok -> {
            rootChecking = false;
            rootOk = ok;
            sp.edit().putBoolean("root_granted", ok).apply();
            if (isFinishing() || isDestroyed()) return;
            updateUi();
            addLog(ok ? "Root 授权成功" : "Root 授权失败");
            Toast.makeText(this, ok ? "Root 授权成功" : "Root 授权失败或被拒绝", Toast.LENGTH_SHORT).show();
        });
    }

    private void onStorageClick() {
        if (storageOk) {
            Toast.makeText(this, "存储权限已授权", Toast.LENGTH_SHORT).show();
        } else {
            PermissionHelper.requestStorage(this, REQ_STORAGE);
        }
    }

    /** 一键授权：能自动申请的（root、存储）一起申请；ADB 没法自动，没有 root 时弹出说明 */
    private void oneKeyAuth() {
        refreshLocal();
        if (adbOk && storageOk && (rootOk || !suExists)) {
            Toast.makeText(this, "已经全部授权", Toast.LENGTH_SHORT).show();
            return;
        }
        if (suExists && !rootOk) requestRoot();
        if (!storageOk) PermissionHelper.requestStorage(this, REQ_STORAGE);
        if (!adbOk && !suExists) showAdbDialog();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        refreshAll();
        if (requestCode == REQ_STORAGE) {
            boolean ok = grantResults.length > 0 && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED;
            addLog(ok ? "存储权限已授权" : "存储权限被拒绝");
        }
    }

    // ---------------- 系统栏 ----------------

    private int statusBarHeight() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        int h = id > 0 ? getResources().getDimensionPixelSize(id) : 0;
        return h > 0 ? h : (int) (28 * getResources().getDisplayMetrics().density);
    }

    /** light=false：黑色系统栏（开屏时）；light=true：浅色系统栏（主界面）。状态栏透明，内容铺到最顶上（灵动岛要贴着摄像头） */
    private void applyBars(boolean light) {
        int color = light ? (currentPage == 3 ? Color.WHITE : Color.parseColor("#F2F2F7")) : Color.BLACK;
        if (Build.VERSION.SDK_INT >= 21) {
            getWindow().setStatusBarColor(Color.TRANSPARENT);
            getWindow().setNavigationBarColor(color);
        }
        View content = findViewById(R.id.content);
        if (content != null && content.getParent() instanceof View) ((View) content.getParent()).setBackgroundColor(color);
        if (Build.VERSION.SDK_INT >= 23) {
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
            if (light) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            getWindow().getDecorView().setSystemUiVisibility(flags);
        }
    }
}
