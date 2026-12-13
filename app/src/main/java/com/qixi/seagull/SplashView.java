package com.qixi.seagull;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * 开屏动画（仿“蓝图 + 玻璃水滴”风格，全部代码绘制，无第三方库）
 *
 * 时间线（毫秒）：
 *   0    – 1250  图标弹出，弧线画出，然后淡去
 *   1200 – 3600  网格出现，两行大标题逐字打出，末尾跟一个青色圆点
 *   3100 – 3900  手机线框一笔一笔描出来
 *   3900 – 7260  玻璃水滴依次扫过 6 个区域：线框亮起、填色，左边出现编号标注
 *   7260 – 8000  界面溶解
 *   7400 – 9000  网格像鱼眼一样鼓起，图标回到屏幕中央
 *   9000 – 9400  整体淡出
 * 右上角“跳过”按钮可随时跳到淡出。
 */
public class SplashView extends View {

    private static final float FADE_START = 9000f;
    private static final float TOTAL = 9400f;
    private static final float SW0 = 3900f;     // 水滴开始扫的时刻
    private static final float ST = 560f;       // 每个区域停留时间

    private static final String L1 = "欢迎使用";
    private static final String L2 = "七夕海鸥自动注入";
    private static final String[] NUM = {"01", "02", "03", "04", "05", "06"};
    private static final String[] LABEL = {"应用标题", "状态与统计", "连接信息", "开始匹配", "关于说明", "玻璃导航栏"};
    /** 水滴在手机上的停靠点（占手机宽高的比例） */
    private static final float[][] LENS = {{.5f, .075f}, {.3f, .23f}, {.5f, .45f}, {.5f, .605f}, {.5f, .71f}, {.5f, .865f}};
    /** 左侧标注的竖直位置（占手机高度的比例） */
    private static final float[] CALLY = {.075f, .23f, .45f, .605f, .71f, .865f};

    private static final int CYAN = Color.rgb(32, 196, 232);
    private static final int DIM = Color.rgb(78, 112, 165);

    private final float dp, sp;
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final RectF skipR = new RectF();
    private final RectF skipHit = new RectF();
    private final Path path = new Path();
    private final Path seg = new Path();
    private final Path outline = new Path();
    private final float[] tmp = new float[2];
    private ValueAnimator anim;
    private float t = 0f;

    public SplashView(Context c) { this(c, null); }

    public SplashView(Context c, AttributeSet a) {
        super(c, a);
        dp = c.getResources().getDisplayMetrics().density;
        sp = c.getResources().getDisplayMetrics().scaledDensity;
        grid.setStyle(Paint.Style.STROKE);
        grid.setStrokeWidth(1f * dp);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setStrokeWidth(1.4f * dp);
        fillP.setStyle(Paint.Style.FILL);
        setClickable(true);
    }

    public void start(Runnable onEnd) {
        anim = ValueAnimator.ofFloat(0f, TOTAL);
        anim.setDuration((long) TOTAL);
        anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(a -> {
            t = (float) a.getAnimatedValue();
            setAlpha(t > FADE_START ? 1f - (t - FADE_START) / (TOTAL - FADE_START) : 1f);
            invalidate();
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) { onEnd.run(); }
        });
        anim.start();
    }

    private void skip() {
        if (anim != null && t < FADE_START) anim.setCurrentPlayTime((long) FADE_START);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_UP && t > 900 && skipHit.contains(e.getX(), e.getY())) skip();
        return true; // 播放期间吃掉所有点击
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        skipR.set(w - 16 * dp - 60 * dp, 52 * dp, w - 16 * dp, 52 * dp + 30 * dp);
        skipHit.set(skipR);
        skipHit.inset(-14 * dp, -14 * dp);
    }

    // ---------------- 小工具 ----------------

    private static float clamp(float x) { return Math.max(0f, Math.min(1f, x)); }
    private static float ease(float x) { return 1f - (1f - x) * (1f - x) * (1f - x); }
    private static float easeInOut(float x) { return x < 0.5f ? 4 * x * x * x : 1 - (float) Math.pow(-2 * x + 2, 3) / 2; }
    private static float easeOutBack(float x) {
        float c1 = 1.5f, c3 = c1 + 1f;
        return 1f + c3 * (float) Math.pow(x - 1, 3) + c1 * (float) Math.pow(x - 1, 2);
    }
    private static int ca(int color, int alpha) { return (color & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24); }
    private static int mixI(int a, int b, float p) {
        return Color.rgb((int) (Color.red(a) + (Color.red(b) - Color.red(a)) * p),
                (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * p),
                (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * p));
    }

    private void text(Canvas c, String s, float x, float y, float size, int color, int alpha, boolean bold, Paint.Align al) {
        txt.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        txt.setTextSize(size);
        txt.setTextAlign(al);
        txt.setColor(color);
        txt.setAlpha(Math.max(0, Math.min(255, alpha)));
        c.drawText(s, x, y, txt);
    }

    private void rr(Canvas c, float l, float tp, float rt, float b, float rad, int fill, int strokeC) {
        r.set(l, tp, rt, b);
        if (Color.alpha(fill) > 0) { fillP.setShader(null); fillP.setColor(fill); c.drawRoundRect(r, rad, rad, fillP); }
        if (Color.alpha(strokeC) > 0) { line.setColor(strokeC); c.drawRoundRect(r, rad, rad, line); }
    }

    // ---------------- 主绘制 ----------------

    @Override
    protected void onDraw(Canvas c) {
        c.drawColor(Color.BLACK);
        float w = getWidth(), h = getHeight();
        float cx = w / 2f, cy = h * 0.5f;

        // 背景网格
        float ga = ease(clamp((t - 1200) / 600f));
        float kw;
        if (t < 7400) kw = 0f;
        else if (t < 8100) kw = 0.30f * easeInOut(clamp((t - 7400) / 700f));
        else kw = 0.30f - 0.18f * ease(clamp((t - 8100) / 900f));
        drawGrid(c, w, h, ga, kw);

        // 1. 开头的图标
        if (t < 1300) {
            float p = clamp(t / 800f);
            float fade = 1f - clamp((t - 900) / 350f);
            drawAppIcon(c, cx, cy, 100 * dp * (0.8f + 0.2f * easeOutBack(p)), (int) (255 * ease(p) * fade), clamp((t - 250) / 600f));
        }

        // 2. 逐字打出的标题
        drawHeadline(c, w, h);

        // 3. 手机线框 + 玻璃水滴
        if (t > 3000 && t < 8100) drawScene(c, w, h);

        // 4. 结尾的图标
        if (t > 7800) {
            float p = clamp((t - 7800) / 700f);
            drawAppIcon(c, cx, cy, 100 * dp * (0.8f + 0.2f * easeOutBack(p)), (int) (255 * ease(p)), 1f);
        }

        // 5. 跳过按钮
        if (t > 900 && t < FADE_START) {
            float a = clamp((t - 900) / 300f);
            fillP.setShader(null);
            fillP.setColor(Color.argb((int) (46 * a), 255, 255, 255));
            c.drawRoundRect(skipR, 15 * dp, 15 * dp, fillP);
            text(c, "跳过", skipR.centerX(), skipR.centerY() + 4.5f * dp, 13 * sp, Color.rgb(200, 204, 214), (int) (255 * a), false, Paint.Align.CENTER);
        }
    }

    // ---------------- 网格（可做鱼眼变形） ----------------

    private void warp(float x, float y, float w, float h, float k) {
        float gx = w / 2f, gy = h * 0.5f;
        float d = (float) Math.hypot(w / 2f, h / 2f);
        float nx = (x - gx) / d, ny = (y - gy) / d;
        float s = 1f + k * (nx * nx + ny * ny) * 2f;
        tmp[0] = gx + (x - gx) * s;
        tmp[1] = gy + (y - gy) * s;
    }

    private void drawGrid(Canvas c, float w, float h, float ga, float k) {
        if (ga <= 0f) return;
        grid.setColor(Color.argb((int) (34 * ga), 110, 150, 210));
        float step = 34 * dp;
        int n = 18;
        for (float x = 0; x <= w + step; x += step) {
            path.reset();
            for (int j = 0; j <= n; j++) {
                warp(x, -step + (h + 2 * step) * j / n, w, h, k);
                if (j == 0) path.moveTo(tmp[0], tmp[1]); else path.lineTo(tmp[0], tmp[1]);
            }
            c.drawPath(path, grid);
        }
        for (float y = 0; y <= h + step; y += step) {
            path.reset();
            for (int j = 0; j <= n; j++) {
                warp(-step + (w + 2 * step) * j / n, y, w, h, k);
                if (j == 0) path.moveTo(tmp[0], tmp[1]); else path.lineTo(tmp[0], tmp[1]);
            }
            c.drawPath(path, grid);
        }
        // 四角的小圆圈标记
        if (k < 0.01f) {
            line.setStrokeWidth(1f * dp);
            line.setColor(Color.argb((int) (90 * ga), 120, 150, 200));
            float[][] pts = {{0.05f, 0.24f}, {0.95f, 0.24f}, {0.05f, 0.88f}, {0.95f, 0.88f}};
            for (float[] q : pts) c.drawCircle(w * q[0], h * q[1], 3 * dp, line);
            line.setStrokeWidth(1.4f * dp);
        }
    }

    // ---------------- 应用图标 ----------------

    private void drawAppIcon(Canvas c, float cx, float cy, float size, int alpha, float arcP) {
        if (alpha <= 0) return;
        float half = size / 2f;
        r.set(cx - half, cy - half, cx + half, cy + half);
        float rad = size * 0.26f;
        fillP.setShader(new LinearGradient(0, r.top, 0, r.bottom, Color.rgb(24, 50, 110), Color.rgb(8, 22, 64), Shader.TileMode.CLAMP));
        fillP.setAlpha(alpha);
        c.drawRoundRect(r, rad, rad, fillP);
        fillP.setShader(null);
        line.setStrokeWidth(1.6f * dp);
        line.setColor(Color.argb(alpha * 90 / 255, 140, 170, 230));
        c.drawRoundRect(r, rad, rad, line);

        // 海鸥
        float s = size * 0.58f / 74f;
        c.save();
        c.translate(cx - 37 * s, cy - 14 * s);
        c.scale(s, s);
        gullPath(path);
        fillP.setColor(Color.argb(alpha, 238, 241, 255));
        c.drawPath(path, fillP);
        c.restore();
        // 月亮
        fillP.setColor(Color.argb(alpha, 245, 201, 107));
        c.drawCircle(cx + size * 0.2f, cy - size * 0.24f, size * 0.055f, fillP);
        // 右侧弧线
        if (arcP > 0f) {
            line.setStrokeWidth(size * 0.034f);
            line.setColor(Color.argb(alpha, 32, 196, 232));
            float ar = size * 0.38f;
            r.set(cx - ar, cy - ar, cx + ar, cy + ar);
            c.drawArc(r, -52, 104 * arcP, false, line);
        }
        line.setStrokeWidth(1.4f * dp);
    }

    private static void gullPath(Path p) {
        p.reset();
        p.moveTo(2, 20);
        p.cubicTo(14, 8, 26, 8, 37, 22);
        p.cubicTo(48, 8, 60, 8, 72, 20);
        p.cubicTo(60, 15, 48, 17, 37, 30);
        p.cubicTo(26, 17, 14, 15, 2, 20);
        p.close();
    }

    // ---------------- 逐字标题 ----------------

    private void drawHeadline(Canvas c, float w, float h) {
        if (t < 1200 || t > 3600) return;
        float size = 0.078f * w;
        float x0 = 0.12f * w, y1 = h * 0.47f, y2 = y1 + size * 1.5f;
        float groupA = 1f - clamp((t - 2900) / 400f);
        typed(c, L1, 0, x0, y1, size, groupA);
        typed(c, L2, L1.length(), x0, y2, size, groupA);

        // 青色圆点：跟在最后一个字后面
        int total = L1.length() + L2.length();
        float count = Math.max(0f, Math.min(total, (t - 1200) / 80f));
        float dx, dy;
        txt.setTypeface(Typeface.DEFAULT_BOLD);
        txt.setTextSize(size);
        if (count <= L1.length()) {
            dx = x0 + txt.measureText(L1.substring(0, (int) count));
            dy = y1;
        } else {
            dx = x0 + txt.measureText(L2.substring(0, (int) (count - L1.length())));
            dy = y2;
        }
        float ca1 = clamp((t - 1200) / 200f) * groupA;
        fillP.setShader(null);
        fillP.setColor(Color.argb((int) (60 * ca1), 32, 196, 232));
        c.drawCircle(dx + size * 0.12f, dy - size * 0.33f, size * 0.12f, fillP);
        fillP.setColor(Color.argb((int) (255 * ca1), 32, 196, 232));
        c.drawCircle(dx + size * 0.12f, dy - size * 0.33f, size * 0.055f, fillP);
    }

    private void typed(Canvas c, String s, int idx0, float x0, float y, float size, float groupA) {
        txt.setTypeface(Typeface.DEFAULT_BOLD);
        txt.setTextSize(size);
        for (int i = 0; i < s.length(); i++) {
            float start = 1200 + (idx0 + i) * 80f;
            float a = clamp((t - start) / 260f);
            if (a <= 0f) break;
            float x = x0 + txt.measureText(s.substring(0, i));
            int col = mixI(Color.rgb(110, 120, 140), Color.WHITE, ease(a));
            text(c, s.substring(i, i + 1), x, y + (1f - ease(a)) * 8 * dp, size, col, (int) (255 * ease(a) * groupA), true, Paint.Align.LEFT);
        }
    }

    // ---------------- 手机线框 + 水滴 ----------------

    private void drawScene(Canvas c, float w, float h) {
        float dis = clamp((t - 7260) / 740f);
        float groupA = 1f - dis;
        if (groupA <= 0f) return;

        float ph = Math.min(w * 0.55f / 0.46f, h * 0.62f);
        float pw = ph * 0.46f;
        float px = w - 0.08f * w - pw;
        float py = h * 0.56f - ph / 2f;

        float wireP = easeInOut(clamp((t - 3100) / 700f));
        float innerA = clamp((t - 3500) / 400f);
        float fillA = ease(clamp((t - (SW0 + 100f)) / 450f));
        float[] a = new float[6];
        for (int k = 0; k < 6; k++) a[k] = ease(clamp((t - (SW0 + k * ST + 200f)) / 320f));

        c.saveLayerAlpha(0, 0, w, h, (int) (255 * groupA));
        float sc = 1f + 0.08f * dis;
        c.scale(sc, sc, w / 2f, h * 0.56f);

        drawPhone(c, px, py, pw, ph, a, wireP, innerA, fillA);
        drawCallouts(c, px, py, pw, ph, a);
        drawLens(c, px, py, pw, ph);

        c.restore();
    }

    private static final int WIRE = Color.rgb(110, 135, 180);
    private static final int DARK = Color.rgb(17, 17, 17);
    private static final int GRAY = Color.rgb(119, 119, 119);

    private int lc(float s) { return mixI(WIRE, Color.rgb(214, 217, 224), s); }
    private int tcol(float s, int active) { return mixI(WIRE, active, s); }
    private int tal(float s, float inner) { return (int) (inner * (130 + 125 * s)); }

    /** 画一个卡片：未激活时只有蓝图线框，激活后填上真实的颜色 */
    private void card(Canvas c, float l, float tp, float rt, float b, float rad, int fill, float s, float inner) {
        r.set(l, tp, rt, b);
        if (s > 0f) {
            fillP.setShader(null);
            fillP.setColor(ca(fill, (int) (Color.alpha(fill) * s * inner)));
            c.drawRoundRect(r, rad, rad, fillP);
        }
        line.setStrokeWidth(1.2f * dp);
        line.setColor(ca(lc(s), (int) (inner * (190 - 70 * s))));
        c.drawRoundRect(r, rad, rad, line);
    }

    private void gullAt(Canvas c, float cx, float cy, float size, int color) {
        float s = size / 74f;
        c.save();
        c.translate(cx - 37 * s, cy - 15 * s);
        c.scale(s, s);
        gullPath(path);
        fillP.setShader(null);
        fillP.setColor(color);
        c.drawPath(path, fillP);
        c.restore();
    }

    /** 手机里的画面 = 真实的主界面：标题、状态卡片、统计、信息卡、按钮、说明、玻璃 Dock */
    private void drawPhone(Canvas c, float px, float py, float pw, float ph, float[] a, float wireP, float inner, float screenA) {
        float rad = pw * 0.115f;
        outline.reset();
        r.set(px, py, px + pw, py + ph);
        outline.addRoundRect(r, rad, rad, Path.Direction.CW);

        // 屏幕亮起：和主界面一样的浅灰底
        if (screenA > 0f) {
            c.save();
            c.clipPath(outline);
            fillP.setShader(null);
            fillP.setColor(Color.argb((int) (255 * screenA), 247, 247, 247));
            c.drawRect(px, py, px + pw, py + ph, fillP);
            c.restore();
        }
        line.setStrokeWidth(1.4f * dp);
        line.setColor(Color.argb(200, 86, 130, 190));
        PathMeasure pm = new PathMeasure(outline, false);
        seg.reset();
        pm.getSegment(0, pm.getLength() * wireP, seg, true);
        c.drawPath(seg, line);
        if (inner <= 0f) return;

        // —— 01 状态栏 + 标题“七夕海鸥”
        float s = a[0];
        text(c, "09:41", px + pw * .08f, py + ph * .048f, ph * .0175f, tcol(s, DARK), tal(s, inner), true, Paint.Align.LEFT);
        card(c, px + pw * .76f, py + ph * .033f, px + pw * .91f, py + ph * .05f, pw * .02f, 0, 0f, inner);
        fillP.setShader(null);
        fillP.setColor(Color.argb((int) (255 * s * inner), 60, 190, 100));
        c.drawRoundRect(new RectF(px + pw * .775f, py + ph * .0375f, px + pw * .88f, py + ph * .0455f), pw * .01f, pw * .01f, fillP);
        text(c, "七夕海鸥", px + pw * .07f, py + ph * .105f, ph * .036f, tcol(s, DARK), tal(s, inner), true, Paint.Align.LEFT);

        // —— 02 左：绿色状态卡片；右：两个数字卡片
        s = a[1];
        card(c, px + pw * .06f, py + ph * .13f, px + pw * .5f, py + ph * .33f, pw * .07f, Color.rgb(201, 230, 204), s, inner);
        text(c, "运行中 <七夕>", px + pw * .09f, py + ph * .168f, ph * .0145f, tcol(s, DARK), tal(s, inner), true, Paint.Align.LEFT);
        text(c, "版本：1.0", px + pw * .09f, py + ph * .195f, ph * .0115f, tcol(s, Color.rgb(50, 50, 50)), tal(s, inner), false, Paint.Align.LEFT);
        float ar = pw * .075f;
        float acx = px + pw * .41f, acy = py + ph * .285f;
        fillP.setShader(new LinearGradient(0, acy - ar, 0, acy + ar, Color.rgb(38, 53, 122), Color.rgb(11, 18, 48), Shader.TileMode.CLAMP));
        fillP.setAlpha((int) (255 * s * inner));
        c.drawCircle(acx, acy, ar, fillP);
        fillP.setShader(null);
        gullAt(c, acx, acy, ar * 1.2f, Color.argb((int) (255 * s * inner), 238, 241, 255));
        float[] sy = {.13f, .235f};
        String[] sl = {"启动次数", "异常次数"};
        String[] sv = {"1", "0"};
        for (int i = 0; i < 2; i++) {
            card(c, px + pw * .53f, py + ph * sy[i], px + pw * .94f, py + ph * (sy[i] + .095f), pw * .06f, Color.WHITE, s, inner);
            text(c, sl[i], px + pw * .565f, py + ph * (sy[i] + .036f), ph * .011f, tcol(s, GRAY), tal(s, inner), false, Paint.Align.LEFT);
            text(c, sv[i], px + pw * .565f, py + ph * (sy[i] + .078f), ph * .03f, tcol(s, DARK), tal(s, inner), true, Paint.Align.LEFT);
        }

        // —— 03 信息卡片
        s = a[2];
        card(c, px + pw * .06f, py + ph * .35f, px + pw * .94f, py + ph * .55f, pw * .06f, Color.WHITE, s, inner);
        String[] it = {"服务器", "匹配模式", "数据状态"};
        String[] iv = {"国内服务器", "七夕模式", "校验完成"};
        for (int i = 0; i < 3; i++) {
            float y = py + ph * (.38f + .062f * i);
            text(c, it[i], px + pw * .1f, y, ph * .0145f, tcol(s, DARK), tal(s, inner), true, Paint.Align.LEFT);
            text(c, iv[i], px + pw * .1f, y + ph * .022f, ph * .0125f, tcol(s, i == 2 ? Color.rgb(46, 160, 67) : GRAY), tal(s, inner), false, Paint.Align.LEFT);
        }

        // —— 04 黑色“开始匹配”按钮
        s = a[3];
        card(c, px + pw * .06f, py + ph * .57f, px + pw * .94f, py + ph * .64f, ph * .035f, Color.BLACK, s, inner);
        text(c, "开始匹配", px + pw * .5f, py + ph * .6125f, ph * .0165f, tcol(s, Color.WHITE), tal(s, inner), true, Paint.Align.CENTER);

        // —— 05 关于卡片
        s = a[4];
        card(c, px + pw * .06f, py + ph * .66f, px + pw * .94f, py + ph * .76f, pw * .06f, Color.WHITE, s, inner);
        text(c, "关于七夕海鸥", px + pw * .1f, py + ph * .698f, ph * .0145f, tcol(s, DARK), tal(s, inner), true, Paint.Align.LEFT);
        text(c, "越过大海与银河，飞向值得相遇的人。", px + pw * .1f, py + ph * .732f, ph * .011f, tcol(s, GRAY), tal(s, inner), false, Paint.Align.LEFT);

        // —— 06 液态玻璃 Dock
        s = a[5];
        float dl = px + pw * .07f, dr = px + pw * .93f, dt = py + ph * .805f, db = py + ph * .925f;
        float drad = (db - dt) / 2f;
        if (s > 0f) {
            fillP.setShader(null);
            fillP.setColor(Color.argb((int) (26 * s * inner), 40, 60, 120));
            r.set(dl, dt + 3 * dp, dr, db + 3 * dp);
            c.drawRoundRect(r, drad, drad, fillP);
        }
        card(c, dl, dt, dr, db, drad, Color.argb(235, 255, 255, 255), s, inner);
        float tw = (dr - dl) / 4f;
        if (s > 0f) {
            r.set(dl + 4 * dp, dt + 4 * dp, dl + tw - 4 * dp, db - 4 * dp);
            fillP.setColor(Color.argb((int) (170 * s * inner), 210, 226, 250));
            c.drawRoundRect(r, drad, drad, fillP);
        }
        String[] dn = {"主页", "权限", "服务器", "设置"};
        for (int i = 0; i < 4; i++) {
            float ix = dl + tw * (i + .5f), iy = py + ph * .852f, q = pw * .042f;
            int base = i == 0 ? Color.rgb(26, 115, 232) : Color.rgb(43, 43, 48);
            int col = tcol(s, base);
            int al = tal(s, inner);
            fillP.setShader(null);
            fillP.setColor(ca(col, al));
            line.setColor(ca(col, al));
            line.setStrokeWidth(2f * dp);
            if (i == 0) {
                path.reset();
                path.moveTo(ix, iy - q); path.lineTo(ix + q, iy - q * .05f); path.lineTo(ix + q * .75f, iy - q * .05f);
                path.lineTo(ix + q * .75f, iy + q); path.lineTo(ix - q * .75f, iy + q); path.lineTo(ix - q * .75f, iy - q * .05f);
                path.lineTo(ix - q, iy - q * .05f); path.close();
                c.drawPath(path, fillP);
            } else if (i == 1) {
                c.drawLine(ix - q * .6f, iy + q * .8f, ix + q * .5f, iy - q * .5f, line);
                c.drawCircle(ix + q * .55f, iy - q * .55f, q * .5f, fillP);
            } else if (i == 2) {
                c.drawCircle(ix, iy, q, fillP);
            } else {
                c.drawCircle(ix, iy, q * .62f, line);
                for (int k = 0; k < 8; k++) {
                    double an = Math.PI / 4 * k;
                    c.drawLine(ix + (float) Math.cos(an) * q * .62f, iy + (float) Math.sin(an) * q * .62f,
                            ix + (float) Math.cos(an) * q * 1.05f, iy + (float) Math.sin(an) * q * 1.05f, line);
                }
            }
            line.setStrokeWidth(1.4f * dp);
            text(c, dn[i], ix, py + ph * .9f, ph * .0092f, col, al, true, Paint.Align.CENTER);
        }
        // 底部横条
        card(c, px + pw * .38f, py + ph * .962f, px + pw * .62f, py + ph * .966f, ph * .002f, Color.argb(150, 40, 40, 50), s, inner);
    }

    private void drawCallouts(Canvas c, float px, float py, float pw, float ph, float[] a) {
        float size = ph * .031f;
        for (int k = 0; k < 6; k++) {
            float al = a[k];
            if (al <= 0f) continue;
            float y = py + ph * CALLY[k];
            int alpha = (int) (255 * al);
            // 圆点 + 光晕
            fillP.setShader(null);
            fillP.setColor(Color.argb((int) (70 * al), 32, 196, 232));
            c.drawCircle(px, y, 6.5f * dp, fillP);
            fillP.setColor(Color.argb(alpha, 32, 196, 232));
            c.drawCircle(px, y, 3.4f * dp, fillP);
            float tx = px - 16 * dp;
            text(c, NUM[k], tx, y - size * .95f, size * .45f, Color.rgb(150, 160, 185), alpha, false, Paint.Align.RIGHT);
            text(c, LABEL[k], tx, y + size * .32f, size, Color.WHITE, alpha, false, Paint.Align.RIGHT);
        }
    }

    private void drawLens(Canvas c, float px, float py, float pw, float ph) {
        if (t < SW0 - 150f) return;
        int k = (int) Math.max(0, Math.min(5, (t - SW0) / ST));
        float local = Math.max(0f, t - SW0 - k * ST);
        float m = easeInOut(clamp(local / 260f));
        float fx0, fy0;
        if (k == 0) { fx0 = LENS[0][0] + .28f; fy0 = LENS[0][1] - .1f; }
        else { fx0 = LENS[k - 1][0]; fy0 = LENS[k - 1][1]; }
        float fx = fx0 + (LENS[k][0] - fx0) * m;
        float fy = fy0 + (LENS[k][1] - fy0) * m;
        float x = px + pw * fx, y = py + ph * fy;
        float rad = pw * 0.18f;
        float alpha = clamp((t - (SW0 - 150f)) / 250f);
        if (alpha <= 0f) return;

        c.saveLayerAlpha(x - rad - 6 * dp, y - rad - 6 * dp, x + rad + 6 * dp, y + rad + 6 * dp, (int) (255 * alpha));
        // 玻璃体
        fillP.setShader(new RadialGradient(x - rad * .2f, y - rad * .25f, rad * 1.15f,
                new int[]{Color.argb(14, 255, 255, 255), Color.argb(70, 160, 215, 255)}, null, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, rad, fillP);
        fillP.setShader(null);
        // 外沿：左上亮、右下带青色
        line.setStrokeWidth(1.6f * dp);
        line.setShader(new LinearGradient(x - rad, y - rad, x + rad, y + rad,
                new int[]{Color.argb(230, 255, 255, 255), Color.argb(60, 160, 200, 255), Color.argb(190, 32, 196, 232)},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, rad, line);
        line.setShader(null);
        // 高光弧
        line.setStrokeWidth(2.4f * dp);
        line.setColor(Color.argb(210, 255, 255, 255));
        r.set(x - rad * .8f, y - rad * .8f, x + rad * .8f, y + rad * .8f);
        c.drawArc(r, 200, 55, false, line);
        line.setColor(Color.argb(150, 255, 170, 90));
        c.drawArc(r, 25, 38, false, line);
        line.setStrokeWidth(1.4f * dp);
        c.restore();
    }
}
