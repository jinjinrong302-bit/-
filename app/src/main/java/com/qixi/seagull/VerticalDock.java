package com.qixi.seagull;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;

/**
 * 竖排液态玻璃 Dock（悬浮窗最左边）：主页 / 功能 / 准星 / 设置。
 * 白色玻璃胶囊 + 灰色“镜片”，按住拖动时镜片鼓起，松手弹到最近的图标。
 */
public class VerticalDock extends View {

    public interface Listener {
        void onSelect(int index);
    }

    private static final int COUNT = 4;
    private static final String[] NAMES = {"主页", "功能", "准星", "设置"};

    private final float dp;
    private final Paint glass = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lens = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ip = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF cap = new RectF();
    private final RectF tmp = new RectF();

    private Bitmap[] icons;
    private Listener listener;
    private int selected = 0;
    private float lensCy = -1f;
    private float press = 0f;
    private boolean dragging = false;
    private ValueAnimator anim, pressAnim;

    public VerticalDock(Context c) { this(c, null); }

    public VerticalDock(Context c, AttributeSet a) {
        super(c, a);
        dp = c.getResources().getDisplayMetrics().density;
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(1f * dp);
        label.setTextAlign(Paint.Align.CENTER);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setTextSize(10f * c.getResources().getDisplayMetrics().scaledDensity);
        setClickable(true);
    }

    public void setListener(Listener l) { listener = l; }

    // ---------- 图标 ----------

    private void ensureIcons() {
        if (icons != null) return;
        int px = (int) (24 * dp);
        LiquidDock helper = new LiquidDock(getContext());
        icons = new Bitmap[]{helper.renderIcon(0, px), grid(px), crosshair(px), helper.renderIcon(3, px)};
    }

    /** 四个白色图标（主页/功能/准星/设置），给开源液态玻璃库的 Tab 用 */
    public static Bitmap[] iconSet(Context c, int px) {
        VerticalDock d = new VerticalDock(c);
        LiquidDock h = new LiquidDock(c);
        return new Bitmap[]{h.renderIcon(0, px), d.grid(px), d.crosshair(px), h.renderIcon(3, px)};
    }

    private Bitmap grid(int px) {
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.scale(px / 24f, px / 24f);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        float[][] r = {{3, 3}, {13.5f, 3}, {3, 13.5f}, {13.5f, 13.5f}};
        for (float[] q : r) c.drawRoundRect(new RectF(q[0], q[1], q[0] + 7.5f, q[1] + 7.5f), 2.4f, 2.4f, p);
        return b;
    }

    private Bitmap crosshair(int px) {
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.scale(px / 24f, px / 24f);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.2f);
        p.setStrokeCap(Paint.Cap.ROUND);
        c.drawCircle(12, 12, 6.6f, p);
        c.drawLine(12, 1.8f, 12, 6.2f, p);
        c.drawLine(12, 17.8f, 12, 22.2f, p);
        c.drawLine(1.8f, 12, 6.2f, 12, p);
        c.drawLine(17.8f, 12, 22.2f, 12, p);
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(12, 12, 1.5f, p);
        return b;
    }

    // ---------- 几何 ----------

    private float innerTop() { return cap.top + 6 * dp; }

    private float slotH() { return (cap.height() - 12 * dp) / COUNT; }

    private float centerOf(int i) { return innerTop() + slotH() * (i + 0.5f); }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        cap.set(5 * dp, 5 * dp, w - 5 * dp, h - 5 * dp);
        if (!dragging) lensCy = centerOf(selected);
    }

    // ---------- 触摸 ----------

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                dragging = true;
                if (anim != null) anim.cancel();
                setPress(true);
                follow(e.getY());
                return true;
            case MotionEvent.ACTION_MOVE:
                follow(e.getY());
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                setPress(false);
                int idx = (int) ((e.getY() - innerTop()) / slotH());
                idx = Math.max(0, Math.min(COUNT - 1, idx));
                if (e.getAction() == MotionEvent.ACTION_CANCEL) idx = selected;
                select(idx, true);
                return true;
        }
        return super.onTouchEvent(e);
    }

    private void follow(float y) {
        lensCy = Math.max(centerOf(0), Math.min(centerOf(COUNT - 1), y));
        invalidate();
    }

    public void select(int index, boolean notify) {
        boolean changed = index != selected;
        selected = index;
        if (changed) performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
        if (anim != null) anim.cancel();
        final float from = lensCy, to = centerOf(index);
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(420);
        anim.setInterpolator(new OvershootInterpolator(1.3f));
        anim.addUpdateListener(a -> {
            lensCy = from + (to - from) * (float) a.getAnimatedValue();
            invalidate();
        });
        anim.start();
        if (notify && changed && listener != null) listener.onSelect(index);
    }

    private void setPress(boolean down) {
        if (pressAnim != null) pressAnim.cancel();
        pressAnim = ValueAnimator.ofFloat(press, down ? 1f : 0f);
        pressAnim.setDuration(down ? 170 : 240);
        pressAnim.addUpdateListener(a -> { press = (float) a.getAnimatedValue(); invalidate(); });
        pressAnim.start();
    }

    // ---------- 绘制 ----------

    private static int mix(int a, int b, float t) {
        return Color.rgb(
                (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    @Override
    protected void onDraw(Canvas c) {
        ensureIcons();
        float w = getWidth();
        float rad = cap.width() / 2f;

        // 玻璃胶囊
        glass.setShader(new LinearGradient(cap.left, 0, cap.right, 0,
                Color.argb(252, 255, 255, 255), Color.argb(246, 244, 246, 250), Shader.TileMode.CLAMP));
        glass.setShadowLayer(8 * dp, 0, 3 * dp, Color.argb(50, 20, 30, 60));
        c.drawRoundRect(cap, rad, rad, glass);
        glass.clearShadowLayer();
        rim.setColor(Color.argb(70, 120, 128, 145));
        c.drawRoundRect(cap, rad, rad, rim);

        // 镜片：平时灰色圆角块；按住时鼓起并变成亮玻璃
        float lw = cap.width() - 9 * dp;
        float lh = (slotH() - 4 * dp);
        lw *= 1f + 0.08f * press;
        lh *= 1f + 0.12f * press;
        tmp.set(w / 2f - lw / 2f, lensCy - lh / 2f, w / 2f + lw / 2f, lensCy + lh / 2f);
        float lr = Math.min(lw, lh) * 0.42f;
        if (press < 0.999f) {
            lens.setShader(null);
            lens.setColor(Color.argb((int) (235 * (1f - press)), 228, 231, 236));
            c.drawRoundRect(tmp, lr, lr, lens);
        }
        if (press > 0.001f) {
            int a = (int) (255 * press);
            lens.setShader(new RadialGradient(w / 2f, lensCy, lw * 0.9f,
                    new int[]{Color.argb(a, 255, 255, 255), Color.argb(a, 232, 236, 244), Color.argb(a, 208, 215, 230)},
                    new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
            lens.setShadowLayer(8 * dp, 0, 2 * dp, Color.argb((int) (70 * press), 20, 30, 70));
            c.drawRoundRect(tmp, lr, lr, lens);
            lens.clearShadowLayer();
            lens.setShader(null);
            rim.setColor(Color.argb((int) (200 * press), 255, 255, 255));
            c.drawRoundRect(tmp, lr, lr, rim);
            rim.setColor(Color.argb((int) (120 * press), 90, 170, 255));
            tmp.offset(-1f * dp, 1f * dp);
            c.drawRoundRect(tmp, lr, lr, rim);
        }

        // 图标 + 文字
        int inactive = Color.rgb(17, 17, 20), active = Color.rgb(47, 123, 255);
        float is = 22 * dp;
        for (int i = 0; i < COUNT; i++) {
            float cy = centerOf(i);
            float near = 1f - Math.min(1f, Math.abs(lensCy - cy) / slotH());
            int col = mix(inactive, active, near);
            ip.setColorFilter(new PorterDuffColorFilter(col, PorterDuff.Mode.SRC_IN));
            float k = 1f + 0.15f * press * near;
            tmp.set(w / 2f - is * k / 2f, cy - 9 * dp - is * k / 2f, w / 2f + is * k / 2f, cy - 9 * dp + is * k / 2f);
            c.drawBitmap(icons[i], null, tmp, ip);
            label.setColor(col);
            c.drawText(NAMES[i], w / 2f, cy + 15 * dp, label);
        }
    }
}
