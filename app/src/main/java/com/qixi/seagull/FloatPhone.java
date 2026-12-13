package com.qixi.seagull;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 系统级悬浮窗里的内容：细边框全面屏手机造型。
 * 粉紫渐变底 + 半透明磨砂玻璃卡片；最左边是竖排液态玻璃 Dock（优先用你给的 LiquidGlass 库，失败就换自绘）。
 * 抓住顶部横条或边框拖动，右上角红点关闭。打开时从中线向上下展开。
 */
public class FloatPhone extends FrameLayout {

    public interface Host {
        void move(int dx, int dy);

        void closed();
    }

    private static final String[] NAMES = {"主页", "功能", "准星", "设置"};

    private final float dp;
    private final int winW, winH;
    private final Host host;
    private final View[] pages = new View[4];
    private int current = 0;
    private float lastX, lastY;
    private ValueAnimator reveal;
    private View glassTabs;
    private VerticalDock ownDock;

    public FloatPhone(Context c, int w, int h, Host host) {
        super(c);
        this.host = host;
        this.winW = w;
        this.winH = h;
        dp = c.getResources().getDisplayMetrics().density;

        // 细边框：外壳只有 2dp 黑边
        GradientDrawable body = new GradientDrawable();
        body.setColor(Color.WHITE);
        body.setCornerRadius(28 * dp);
        body.setStroke((int) Math.max(1, dp), Color.rgb(209, 209, 214));
        setBackground(body);
        int bz = (int) Math.max(1, dp);
        setPadding(bz, bz, bz, bz);
        setClipBounds(new Rect(0, h / 2, w, h / 2));      // 先收成一条线，等 open() 展开

        // 屏幕：优先用开源库的 LiquidGlassBackdropLayout（它给玻璃控件提供背景采样），否则普通 FrameLayout
        boolean useLib = c.getSharedPreferences("qixi_app", Context.MODE_PRIVATE).getBoolean("float_lib_dock", false) && Glass.ok();
        View libLayout = useLib ? Glass.create(c, "LiquidGlassBackdropLayout") : null;
        final FrameLayout screen = libLayout instanceof FrameLayout ? (FrameLayout) libLayout : new FrameLayout(c);
        final boolean lib = libLayout instanceof FrameLayout;
        screen.setClipToOutline(true);
        final float rad = 28 * dp;
        screen.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), rad);
            }
        });
        addView(screen, new LayoutParams(-1, -1));

        // 背景：粉 → 淡紫 → 淡蓝，再叠两团柔光
        FrameLayout bg = new FrameLayout(c);
        bg.setBackgroundColor(Color.WHITE);                  // 纯白背景
        addBackdrop(screen, lib, bg, new LayoutParams(-1, -1));

        // 页面区：Dock 右边
        FrameLayout area = new FrameLayout(c);
        pages[0] = homePage(c);
        pages[1] = placeholder(c, "功能");
        pages[2] = placeholder(c, "准星");
        pages[3] = placeholder(c, "设置");
        for (int i = 0; i < 4; i++) {
            area.addView(pages[i], new LayoutParams(-1, -1));
            pages[i].setVisibility(i == 0 ? VISIBLE : GONE);
        }
        LayoutParams alp = new LayoutParams(-1, -1);
        alp.leftMargin = (int) (70 * dp);
        alp.topMargin = (int) (22 * dp);
        addOverlay(screen, lib, area, alp);

        // 顶部拖动条 + 关闭点
        FrameLayout bar = new FrameLayout(c);
        View grip = new View(c);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.rgb(199, 199, 204));
        gd.setCornerRadius(3 * dp);
        grip.setBackground(gd);
        bar.addView(grip, new LayoutParams((int) (44 * dp), (int) (4 * dp), Gravity.CENTER));
        TextView close = new TextView(c);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(Color.rgb(255, 95, 87));
        close.setBackground(dot);
        close.setClickable(true);
        close.setOnClickListener(v -> close());
        LayoutParams clp = new LayoutParams((int) (11 * dp), (int) (11 * dp), Gravity.END | Gravity.CENTER_VERTICAL);
        clp.rightMargin = (int) (16 * dp);
        bar.addView(close, clp);
        bar.setOnTouchListener((v, e) -> drag(e));
        LayoutParams blp = new LayoutParams(-1, (int) (22 * dp), Gravity.TOP);
        blp.leftMargin = (int) (70 * dp);
        addOverlay(screen, lib, bar, blp);

        // 最左边：竖排液态玻璃 Dock
        View dockView = null;
        if (lib) {
            try {
                dockView = glassDock(c);
            } catch (Throwable t) {
                dockView = null;
            }
        }
        if (dockView == null) {
            ownDock = new VerticalDock(c);
            ownDock.setListener(this::showPage);
            dockView = ownDock;
            LayoutParams dlp = new LayoutParams((int) (58 * dp), -1);
            dlp.leftMargin = (int) (6 * dp);
            addOverlay(screen, lib, dockView, dlp);
        } else {
            // 库里的 Dock 本来是横的：做成 236×58dp，转 90° 竖起来
            int dw = (int) (236 * dp), dh = (int) (58 * dp);
            LayoutParams dlp = new LayoutParams(dw, dh, Gravity.START | Gravity.CENTER_VERTICAL);
            // 转 90° 之后视觉宽 58dp，让它贴着左边 6dp
            dlp.leftMargin = (int) (6 * dp + dh / 2f - dw / 2f);
            addOverlay(screen, lib, dockView, dlp);
            dockView.setRotation(90f);
        }
    }

    // ---------------- 液态玻璃库 Dock ----------------

    private View glassDock(Context c) {
        View tabs = Glass.create(c, "LiquidBottomTabs");
        if (tabs == null) return null;
        android.graphics.Bitmap[] ic = VerticalDock.iconSet(c, (int) (24 * dp * 2));
        for (int i = 0; i < 4; i++) Glass.call(tabs, "addTabBitmap", ic[i], NAMES[i]);
        Glass.call(tabs, "setSelectedIndex", 0, false);
        Object l = Glass.listener("LiquidBottomTabs$OnTabSelectedListener", (m, a) -> {
            if (m.equals("onTabSelected") && a.length > 1 && a[1] instanceof Integer) {
                final int idx = (Integer) a[1];
                post(() -> showPage(idx));
            }
        });
        Glass.call(tabs, "setOnTabSelectedListener", l);
        glassTabs = tabs;
        // 转 90° 后，每个 Tab 里的图标和文字反向转回来，保持正立
        tabs.addOnLayoutChangeListener((v, a, b, cc, d, e, f, g, h) -> upright());
        post(this::upright);
        return tabs;
    }

    private void upright() {
        try {
            Object row = Glass.call(glassTabs, "getTabsRow");
            if (row instanceof ViewGroup) {
                ViewGroup r = (ViewGroup) row;
                for (int i = 0; i < r.getChildCount(); i++) r.getChildAt(i).setRotation(-90f);
            }
        } catch (Throwable ignored) {
        }
    }

    private void addBackdrop(FrameLayout screen, boolean lib, View v, LayoutParams lp) {
        if (lib) {
            Object r = Glass.call(screen, "addBackdropView", v, lp);
            if (v.getParent() == null) screen.addView(v, lp);     // 方法没找到时的退路
        } else {
            screen.addView(v, lp);
        }
    }

    private void addOverlay(FrameLayout screen, boolean lib, View v, LayoutParams lp) {
        if (lib) {
            Glass.call(screen, "addOverlayView", v, lp);
            if (v.getParent() == null) screen.addView(v, lp);
        } else {
            screen.addView(v, lp);
        }
    }

    // ---------------- 装饰 ----------------

    private View blob(Context c, int color, int sizeDp) {
        View v = new View(c);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{color, color & 0x00FFFFFF});
        g.setShape(GradientDrawable.OVAL);
        v.setBackground(g);
        return v;
    }

    private LayoutParams blobLp(int sizeDp, int x, int y, int gravity) {
        LayoutParams lp = new LayoutParams((int) (sizeDp * dp), (int) (sizeDp * dp), gravity);
        lp.leftMargin = (int) (x * dp);
        lp.topMargin = (int) (y * dp);
        lp.rightMargin = (int) (-x * dp);
        lp.bottomMargin = (int) (-y * dp);
        return lp;
    }

    // ---------------- 页面 ----------------

    private void showPage(int i) {
        if (i == current || i < 0 || i > 3) return;
        final View out = pages[current], in = pages[i];
        current = i;
        in.setAlpha(0f);
        in.setVisibility(VISIBLE);
        in.animate().alpha(1f).setDuration(180).start();
        out.setVisibility(GONE);
    }

    private TextView text(Context c, String s, int sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLineSpacing(2 * dp, 1f);
        return t;
    }

    private View placeholder(Context c, String title) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        l.addView(text(c, title, 18, Color.rgb(17, 17, 17), true));
        TextView sub = text(c, "正在开发…", 13, Color.rgb(142, 142, 147), false);
        sub.setPadding(0, (int) (8 * dp), 0, 0);
        l.addView(sub);
        return l;
    }

    private View homePage(Context c) {
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(OVER_SCROLL_NEVER);
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        int pd = (int) (10 * dp);
        col.setPadding(pd, 0, pd + (int) (2 * dp), pd);
        sv.addView(col, new LayoutParams(-1, -2));

        col.addView(text(c, "公告与声明", 19, Color.rgb(17, 17, 17), true));
        TextView sub = text(c, "七夕海鸥 · 测试阶段", 12, Color.rgb(142, 142, 147), false);
        sub.setPadding(0, (int) (2 * dp), 0, (int) (2 * dp));
        col.addView(sub);

        col.addView(card(c, "公告", "欢迎使用七夕海鸥。应用目前处于测试阶段，界面和功能会持续更新，遇到问题欢迎反馈。"));
        col.addView(card(c, "更新内容", "· 新增悬浮窗与竖排液态玻璃导航\n· 新增卡密验证，验证后会记住状态\n· 新增设置页：下雪模式、操作日志\n· 优化稳定性，异常退出会写入日志"));
        col.addView(card(c, "使用声明", "请在遵守法律法规及相关平台规则的前提下使用本应用，不得用于任何违法违规用途。使用过程中产生的一切后果由使用者自行承担。"));
        col.addView(card(c, "隐私说明", "应用不会上传你的个人信息。设置、日志和卡密验证状态只保存在本机，可在设置页重置。"));
        col.addView(card(c, "关于", "开发者：七夕作者\n当前版本：1.0（测试）"));
        return sv;
    }

    /** 磨砂玻璃卡片：半透明白 + 细白边 */
    private View card(Context c, String title, String body) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = (int) (12 * dp);
        l.setPadding(p, p, p, p);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.rgb(242, 242, 247));
        g.setCornerRadius(18 * dp);
        g.setStroke((int) Math.max(1, dp), Color.rgb(229, 229, 234));
        l.setBackground(g);
        l.addView(text(c, title, 14, Color.rgb(17, 17, 17), true));
        TextView b = text(c, body, 12, Color.rgb(72, 72, 78), false);
        b.setPadding(0, (int) (4 * dp), 0, 0);
        l.addView(b);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = (int) (9 * dp);
        l.setLayoutParams(lp);
        return l;
    }

    // ---------------- 拖动 ----------------

    private boolean drag(MotionEvent e) {
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                lastX = e.getRawX();
                lastY = e.getRawY();
                return true;
            case MotionEvent.ACTION_MOVE:
                host.move((int) (e.getRawX() - lastX), (int) (e.getRawY() - lastY));
                lastX = e.getRawX();
                lastY = e.getRawY();
                return true;
        }
        return true;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {      // 抓边框也能拖
        return drag(e);
    }

    // ---------------- 展开 / 收起 ----------------

    public void open() {
        animate(0f, 1f, 640, null);
    }

    public void close() {
        animate(1f, 0f, 380, () -> host.closed());
    }

    private void animate(float from, float to, long ms, final Runnable end) {
        if (reveal != null) reveal.cancel();
        reveal = ValueAnimator.ofFloat(from, to);
        reveal.setDuration(ms);
        reveal.setInterpolator(new DecelerateInterpolator(1.7f));
        reveal.addUpdateListener(a -> {
            float r = (float) a.getAnimatedValue();
            int half = (int) (winH / 2f * r);
            setClipBounds(r >= 0.999f ? null : new Rect(0, winH / 2 - half, winW, winH / 2 + half));
        });
        reveal.addListener(new AnimatorListenerAdapter() {
            boolean cancelled = false;

            @Override
            public void onAnimationCancel(Animator animation) { cancelled = true; }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (!cancelled && end != null) end.run();
            }
        });
        reveal.start();
    }
}
