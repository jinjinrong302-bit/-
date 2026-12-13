package com.qixi.seagull;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;

/**
 * 液态玻璃 Dock 栏（纯代码绘制，无第三方库）
 * - 半透明玻璃底板、高光描边、柔和阴影
 * - 选中的“水滴镜片”会跟手拖动，松手后带弹性滑到最近的图标，移动时会被拉长
 * - 支持浅色 / 深色两套配色（设置页是深色背景时用深色）
 */
public class LiquidDock extends View {

    public interface Listener {
        void onSelect(int index);
    }

    private static final int COUNT = 4;
    private static final String[] NAMES = {"主页", "权限", "服务器", "设置"};

    private final float dp;
    private final Paint glass = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lens = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lensRim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint icon = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path p = new Path();

    private Listener listener;
    private int selected = 0;
    private float lensCx = -1f;
    private float stretch = 0f;
    private float press = 0f;       // 0 平时，1 按住（镜片鼓起）
    private float fingerX = 0f;
    private ValueAnimator pressAnim;
    private boolean dragging = false;
    private ValueAnimator anim, darkAnim;
    private float dk = 0f;          // 0 = 浅色，1 = 深色
    private boolean dark = false;
    private boolean externalGlass = false;   // true：底板由开源 LiquidGlassView 提供

    private Path pHome, pWrench, pGlobe, pGear;

    public LiquidDock(Context c) { this(c, null); }

    public LiquidDock(Context c, AttributeSet a) {
        super(c, a);
        dp = c.getResources().getDisplayMetrics().density;
        setLayerType(LAYER_TYPE_SOFTWARE, null);   // 软件层才能画柔和阴影

        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(1.2f * dp);
        lensRim.setStyle(Paint.Style.STROKE);
        lensRim.setStrokeWidth(1f * dp);
        icon.setStyle(Paint.Style.STROKE);
        icon.setStrokeCap(Paint.Cap.ROUND);
        icon.setStrokeJoin(Paint.Join.ROUND);
        iconFill.setStyle(Paint.Style.FILL);
        setClickable(true);
    }

    public void setListener(Listener l) { listener = l; }

    /** 开源玻璃接管底板后，本控件只画镜片、图标和文字 */
    public void setExternalGlass(boolean on) {
        externalGlass = on;
        invalidate();
    }

    /** 切换深色 / 浅色配色（带一个短动画） */
    public void setDark(boolean d) {
        if (d == dark) return;
        dark = d;
        if (darkAnim != null) darkAnim.cancel();
        darkAnim = ValueAnimator.ofFloat(dk, d ? 1f : 0f);
        darkAnim.setDuration(260);
        darkAnim.addUpdateListener(a -> { dk = (float) a.getAnimatedValue(); invalidate(); });
        darkAnim.start();
    }

    // ---------- 尺寸 ----------

    private float pad() { return 8 * dp; }

    private float tabW() { return (getWidth() - 2 * pad()) / COUNT; }

    private float centerOf(int i) { return pad() + tabW() * (i + 0.5f); }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        if (lensCx < 0 || !dragging) lensCx = centerOf(selected);
    }

    // ---------- 触摸 ----------

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                dragging = true;
                setPress(true);
                if (anim != null) anim.cancel();
                follow(e.getX());
                return true;
            case MotionEvent.ACTION_MOVE:
                follow(e.getX());
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                setPress(false);
                int idx = Math.max(0, Math.min(COUNT - 1, (int) ((e.getX() - pad()) / tabW())));
                if (e.getAction() == MotionEvent.ACTION_CANCEL) idx = selected;
                select(idx, true);
                return true;
        }
        return super.onTouchEvent(e);
    }

    private void setPress(boolean down) {
        if (pressAnim != null) pressAnim.cancel();
        pressAnim = ValueAnimator.ofFloat(press, down ? 1f : 0f);
        pressAnim.setDuration(down ? 180 : 260);
        pressAnim.addUpdateListener(a -> { press = (float) a.getAnimatedValue(); invalidate(); });
        pressAnim.start();
    }

    private void follow(float x) {
        fingerX = x;
        float min = centerOf(0), max = centerOf(COUNT - 1);
        float target = Math.max(min, Math.min(max, x));
        stretch = Math.min(0.35f, Math.abs(target - lensCx) / tabW() * 0.5f + 0.08f);
        lensCx = target;
        invalidate();
    }

    public void select(int index, boolean notify) {
        boolean changed = index != selected;
        selected = index;
        if (changed) performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
        slideTo(centerOf(index));
        if (notify && changed && listener != null) listener.onSelect(index);
    }

    private void slideTo(float target) {
        if (anim != null) anim.cancel();
        final float from = lensCx;
        final float dist = Math.abs(target - from);
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(460);
        anim.setInterpolator(new OvershootInterpolator(1.3f));
        anim.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            lensCx = from + (target - from) * t;
            float travel = Math.min(1f, dist / tabW());
            stretch = 0.35f * travel * (float) Math.sin(Math.PI * Math.min(1f, a.getAnimatedFraction()));
            invalidate();
        });
        anim.start();
    }

    // ---------- 配色 ----------

    private static int mixA(int a, int b, float t) {
        return Color.argb(
                (int) (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * t),
                (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    private int L(int lightColor, int darkColor) { return mixA(lightColor, darkColor, dk); }

    // ---------- 绘制 ----------

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float mx = 6 * dp, top = 9 * dp, bottom = h - 9.6f * dp;
        float rad = (bottom - top) / 2f;
        r.set(mx, top, w - mx, bottom);

        // 1. 白色玻璃底板：近乎不透明的白 + 柔和阴影 + 细灰边
        if (!externalGlass) {
            glass.setShader(new LinearGradient(0, top, 0, bottom,
                    Color.argb(252, 255, 255, 255), Color.argb(246, 244, 246, 250), Shader.TileMode.CLAMP));
            glass.setShadowLayer(16 * dp, 0, 6 * dp, Color.argb(58, 20, 30, 60));
            c.drawRoundRect(r, rad, rad, glass);
            glass.clearShadowLayer();
        }
        rim.setShader(null);
        rim.setColor(Color.argb(70, 120, 128, 145));
        c.drawRoundRect(r, rad, rad, rim);

        // 2. 选中的“镜片”：平时是浅灰胶囊；按住时鼓起变大，像一块放大镜
        float pr = press;
        float baseH = (bottom - top) - 10 * dp;
        float lh = baseH + 20 * dp * pr;                       // 按住时上下各探出 10dp
        float lw = tabW() * (0.92f + 0.2f * pr) * (1f + stretch);
        float cy = (top + bottom) / 2f;
        RectF lr = new RectF(lensCx - lw / 2, cy - lh / 2, lensCx + lw / 2, cy + lh / 2);
        float lrad = lh / 2f;

        if (pr < 0.999f) {
            lens.setShader(null);
            lens.setColor(Color.argb((int) (235 * (1f - pr)), 228, 231, 236));
            c.drawRoundRect(lr, lrad, lrad, lens);
        }
        if (pr > 0.001f) {
            int a = (int) (255 * pr);
            lens.setShader(new RadialGradient(lensCx, cy, lw * 0.62f,
                    new int[]{Color.argb(a, 255, 255, 255), Color.argb(a, 236, 239, 245), Color.argb(a, 214, 220, 232)},
                    new float[]{0f, 0.65f, 1f}, Shader.TileMode.CLAMP));
            lens.setShadowLayer(10 * dp, 0, 3 * dp, Color.argb((int) (70 * pr), 20, 30, 70));
            c.drawRoundRect(lr, lrad, lrad, lens);
            lens.clearShadowLayer();
            lens.setShader(null);

            // 边缘的彩色折射：青 / 品红 / 黄 三道偏移的细描边
            lensRim.setShader(null);
            lensRim.setStrokeWidth(1.6f * dp);
            int[] fr = {Color.argb((int) (150 * pr), 90, 200, 255), Color.argb((int) (130 * pr), 255, 120, 200),
                    Color.argb((int) (130 * pr), 255, 215, 90)};
            float[][] off = {{-1.3f, 1.2f}, {1.3f, -1.0f}, {0.2f, -1.6f}};
            for (int i = 0; i < 3; i++) {
                lensRim.setColor(fr[i]);
                RectF o = new RectF(lr);
                o.offset(off[i][0] * dp, off[i][1] * dp);
                c.drawRoundRect(o, lrad, lrad, lensRim);
            }
            lensRim.setColor(Color.argb((int) (200 * pr), 255, 255, 255));
            lensRim.setStrokeWidth(1.2f * dp);
            c.drawRoundRect(lr, lrad, lrad, lensRim);

            // 上下两条深色“缝”：镜片折射出背后的暗色
            Paint slit = lensRim;
            slit.setStyle(Paint.Style.FILL);
            slit.setColor(Color.argb((int) (235 * pr), 38, 38, 44));
            float sw = lw * 0.58f, sh = 6 * dp;
            RectF s1 = new RectF(lensCx - sw / 2, lr.top + 5 * dp, lensCx + sw / 2, lr.top + 5 * dp + sh);
            RectF s2 = new RectF(lensCx - sw / 2, lr.bottom - 5 * dp - sh, lensCx + sw / 2, lr.bottom - 5 * dp);
            c.drawRoundRect(s1, sh / 2, sh / 2, slit);
            c.drawRoundRect(s2, sh / 2, sh / 2, slit);
            slit.setStyle(Paint.Style.STROKE);
        }

        // 3. 图标 + 文字（黑色，靠近镜片的变蓝；按住时镜片里的图标放大）
        int inactive = Color.rgb(17, 17, 20);
        int active = Color.rgb(47, 123, 255);
        float size = 27 * dp;
        label.setTextAlign(Paint.Align.CENTER);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setTextSize(11f * getResources().getDisplayMetrics().scaledDensity);
        if (pHome == null) buildPaths();
        for (int i = 0; i < COUNT; i++) {
            float cx = centerOf(i);
            float near = 1f - Math.min(1f, Math.abs(lensCx - cx) / tabW());
            int col = mixA(inactive, active, near);
            icon.setColor(col);
            iconFill.setColor(col);
            label.setColor(col);
            float k = 1f + 0.2f * pr * near;
            c.save();
            c.translate(cx, cy - 9 * dp);
            c.scale(k, k);
            c.translate(-size / 2, -size / 2);
            c.scale(size / 24f, size / 24f);
            drawIcon(c, i);
            c.restore();
            c.save();
            c.scale(k, k, cx, cy + 12 * dp);
            c.drawText(NAMES[i], cx, cy + 19 * dp, label);
            c.restore();
        }

        // 4. 手指按压点：半透明小圆，跟着手指在镜片下方滑动
        if (pr > 0.001f) {
            float fr2 = 13 * dp;
            float fx = Math.max(lr.left + fr2 + 6 * dp, Math.min(lr.right - fr2 - 6 * dp, fingerX));
            float fy = lr.bottom - 11 * dp;
            lens.setColor(Color.argb((int) (95 * pr), 205, 210, 222));
            c.drawCircle(fx, fy, fr2, lens);
            lensRim.setStrokeWidth(1.2f * dp);
            lensRim.setColor(Color.argb((int) (170 * pr), 140, 170, 235));
            c.drawCircle(fx, fy, fr2, lensRim);
        }
    }

    // ---------- 图标（24×24 方框里的实心图形） ----------

    private void buildPaths() {
        Matrix m = new Matrix();

        // 主页：带门洞的实心房身（屋顶的粗线在 drawIcon 里画）
        pHome = new Path();
        pHome.moveTo(12, 6.2f);
        pHome.lineTo(5, 12.3f);
        pHome.lineTo(5, 19.2f);
        pHome.quadTo(5, 20.9f, 6.7f, 20.9f);
        pHome.lineTo(9.7f, 20.9f);
        pHome.lineTo(9.7f, 15.3f);
        pHome.lineTo(14.3f, 15.3f);
        pHome.lineTo(14.3f, 20.9f);
        pHome.lineTo(17.3f, 20.9f);
        pHome.quadTo(19, 20.9f, 19, 19.2f);
        pHome.lineTo(19, 12.3f);
        pHome.close();

        // 扳手：圆头开口朝左上，斜柄朝右下
        pWrench = new Path();
        pWrench.addCircle(8.3f, 8.3f, 5.9f, Path.Direction.CW);
        Path jaw = new Path();
        jaw.moveTo(8.3f, 8.3f);
        jaw.lineTo(-2.5f, 3f);
        jaw.lineTo(3f, -2.5f);
        jaw.close();
        pWrench.op(jaw, Path.Op.DIFFERENCE);
        Path handle = new Path();
        handle.addRoundRect(new RectF(-2.2f, 3.5f, 2.2f, 19f), 2.2f, 2.2f, Path.Direction.CW);
        m.setRotate(-45);
        m.postTranslate(8.3f, 8.3f);
        handle.transform(m);
        pWrench.op(handle, Path.Op.UNION);

        // 地球：实心圆里挖出大陆（美洲、欧非、亚洲边缘、澳洲）
        pGlobe = new Path();
        pGlobe.addCircle(12, 12, 10f, Path.Direction.CW);
        Path na = new Path();   // 北美
        na.moveTo(3.6f, 6.4f); na.cubicTo(5.2f, 4.4f, 8.6f, 3.9f, 10.6f, 4.8f);
        na.cubicTo(11.4f, 5.7f, 10.0f, 6.6f, 10.6f, 7.4f);
        na.cubicTo(9.6f, 8.9f, 8.0f, 8.4f, 7.4f, 9.9f);
        na.cubicTo(6.4f, 11.0f, 4.8f, 10.0f, 4.4f, 8.6f);
        na.cubicTo(3.9f, 7.8f, 3.4f, 7.1f, 3.6f, 6.4f); na.close();
        Path sa = new Path();   // 南美
        sa.moveTo(8.6f, 12.9f); sa.cubicTo(10.0f, 12.2f, 11.6f, 13.0f, 11.7f, 14.3f);
        sa.cubicTo(11.4f, 15.8f, 10.5f, 16.6f, 10.2f, 18.3f);
        sa.cubicTo(9.6f, 19.6f, 8.6f, 19.2f, 8.4f, 17.9f);
        sa.cubicTo(8.0f, 16.2f, 7.2f, 14.7f, 7.7f, 13.7f); sa.close();
        Path ea = new Path();   // 欧洲 + 非洲
        ea.moveTo(13.3f, 6.0f); ea.cubicTo(14.8f, 5.1f, 16.8f, 5.8f, 17.0f, 7.1f);
        ea.cubicTo(18.1f, 8.0f, 17.4f, 9.3f, 16.3f, 9.7f);
        ea.cubicTo(16.7f, 11.0f, 18.2f, 11.7f, 17.8f, 13.4f);
        ea.cubicTo(16.9f, 15.1f, 15.6f, 15.3f, 15.0f, 17.0f);
        ea.cubicTo(14.4f, 17.9f, 13.3f, 17.3f, 13.2f, 16.0f);
        ea.cubicTo(13.1f, 14.0f, 12.2f, 12.7f, 12.6f, 11.0f);
        ea.cubicTo(12.2f, 9.3f, 12.9f, 7.2f, 13.3f, 6.0f); ea.close();
        Path as = new Path();   // 亚洲边缘
        as.moveTo(18.4f, 6.4f); as.cubicTo(20.0f, 7.0f, 20.8f, 8.5f, 20.3f, 9.8f);
        as.cubicTo(19.2f, 9.4f, 18.2f, 8.2f, 18.4f, 6.4f); as.close();
        Path au = new Path();   // 澳洲
        au.addOval(new RectF(17.0f, 15.2f, 20.4f, 17.8f), Path.Direction.CW);
        for (Path land : new Path[]{na, sa, ea, as, au}) pGlobe.op(land, Path.Op.DIFFERENCE);

        // 齿轮：圆身 + 8 个梯形齿 + 中心孔
        pGear = new Path();
        pGear.addCircle(12, 12, 7.5f, Path.Direction.CW);
        for (int k = 0; k < 8; k++) {
            Path tooth = new Path();
            tooth.moveTo(-2.5f, -7f); tooth.lineTo(-1.75f, -10.7f);
            tooth.lineTo(1.75f, -10.7f); tooth.lineTo(2.5f, -7f); tooth.close();
            m.setRotate(k * 45f);
            m.postTranslate(12, 12);
            tooth.transform(m);
            pGear.op(tooth, Path.Op.UNION);
        }
        Path hole = new Path();
        hole.addCircle(12, 12, 3.4f, Path.Direction.CW);
        pGear.op(hole, Path.Op.DIFFERENCE);
    }

    /** 把第 i 个图标画成白色透明底位图，交给开源玻璃标签栏（它会自己按颜色着色） */
    public android.graphics.Bitmap renderIcon(int i, int px) {
        if (pHome == null) buildPaths();
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.scale(px / 24f, px / 24f);
        icon.setColor(Color.WHITE);
        iconFill.setColor(Color.WHITE);
        drawIcon(c, i);
        return b;
    }

    private void drawIcon(Canvas c, int i) {
        switch (i) {
            case 0:
                icon.setStrokeWidth(2.9f);
                p.reset();
                p.moveTo(2.4f, 12.3f); p.lineTo(12, 3.8f); p.lineTo(21.6f, 12.3f);
                c.drawPath(p, icon);
                c.drawPath(pHome, iconFill);
                break;
            case 1:
                c.drawPath(pWrench, iconFill);
                break;
            case 2:
                c.drawPath(pGlobe, iconFill);
                break;
            default:
                c.drawPath(pGear, iconFill);
                break;
        }
    }
}
