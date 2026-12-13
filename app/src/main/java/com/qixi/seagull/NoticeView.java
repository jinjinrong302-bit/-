package com.qixi.seagull;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/**
 * 开屏后的公益提示页（全民反诈）：深蓝背景 + 发光盾牌 + 一家人剪影 + 摔碎的手机，
 * 文字一行一行浮现，右上角“跳过 Ns”倒计时。画面全部是自己画的原创图形。
 */
public class NoticeView extends View {

    private static final long TOTAL = 6400;
    private static final long FADE = 350;

    // 每一行文字出现的时间（毫秒）
    private static final long[] AT = {500, 1500, 2100, 3000, 3900, 4300};

    private final float dp, sp;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF skipRect = new RectF();
    private final RectF tmp = new RectF();

    private Bitmap bg;
    private ValueAnimator anim;
    private long t = 0;
    private float outAlpha = 1f;
    private boolean ended = false;
    private Runnable onEnd;

    public NoticeView(Context c) { this(c, null); }

    public NoticeView(Context c, AttributeSet a) {
        super(c, a);
        dp = c.getResources().getDisplayMetrics().density;
        sp = c.getResources().getDisplayMetrics().scaledDensity;
        setClickable(true);                 // 盖在上面时，不让点击穿到下面的页面
        setVisibility(GONE);
    }

    public void start(Runnable end) {
        onEnd = end;
        ended = false;
        t = 0;
        outAlpha = 1f;
        setVisibility(VISIBLE);
        anim = ValueAnimator.ofInt(0, (int) TOTAL);
        anim.setDuration(TOTAL);
        anim.setInterpolator(null);
        anim.addUpdateListener(a -> {
            t = (int) a.getAnimatedValue();
            long left = TOTAL - t;
            outAlpha = left < FADE ? Math.max(0f, left / (float) FADE) : 1f;
            invalidate();
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) { finish(); }
        });
        anim.start();
    }

    private void finish() {
        if (ended) return;
        ended = true;
        setVisibility(GONE);
        if (onEnd != null) onEnd.run();
    }

    private void skip() {
        if (anim != null && anim.isRunning()) {
            anim.setCurrentPlayTime(TOTAL - FADE);   // 直接跳到淡出
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_UP && skipRect.contains(e.getX(), e.getY())) skip();
        return true;
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (anim != null) anim.cancel();
    }

    // ---------------------------------------------------------------- 背景

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        if (w <= 0 || h <= 0) return;
        if (bg != null) bg.recycle();
        bg = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bg);        // 位图画布是软件绘制，模糊/发光才有效
        drawBackground(c, w, h);
    }

    private void drawBackground(Canvas c, float w, float h) {
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);

        // 深蓝渐变
        q.setShader(new LinearGradient(0, 0, w * 0.4f, h, new int[]{
                Color.rgb(6, 20, 56), Color.rgb(10, 46, 110), Color.rgb(8, 30, 82)},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, q);
        q.setShader(null);

        // 散景光斑
        float[][] bokeh = {{.12f, .10f, .07f, 60}, {.82f, .08f, .05f, 50}, {.30f, .20f, .04f, 45},
                {.70f, .46f, .08f, 40}, {.08f, .44f, .05f, 50}, {.90f, .30f, .04f, 55},
                {.50f, .05f, .03f, 60}, {.20f, .70f, .06f, 30}, {.85f, .66f, .07f, 30}};
        q.setMaskFilter(new BlurMaskFilter(6 * dp, BlurMaskFilter.Blur.NORMAL));
        for (float[] b : bokeh) {
            q.setColor(Color.argb((int) b[3], 120, 180, 255));
            c.drawCircle(b[0] * w, b[1] * h, b[2] * w, q);
        }
        q.setMaskFilter(null);

        // 盾牌光晕
        float sx = w * 0.5f, sy = h * 0.27f, sr = w * 0.20f;
        q.setShader(new RadialGradient(sx, sy, sr * 2.6f, Color.argb(150, 70, 160, 255),
                Color.argb(0, 70, 160, 255), Shader.TileMode.CLAMP));
        c.drawCircle(sx, sy, sr * 2.6f, q);
        q.setShader(null);

        // 盾牌
        Path shield = new Path();
        shield.moveTo(sx, sy - sr * 1.1f);
        shield.cubicTo(sx + sr * 0.5f, sy - sr * 0.8f, sx + sr * 0.85f, sy - sr * 0.8f, sx + sr * 0.95f, sy - sr * 0.75f);
        shield.cubicTo(sx + sr * 1.0f, sy + sr * 0.5f, sx + sr * 0.6f, sy + sr * 0.95f, sx, sy + sr * 1.25f);
        shield.cubicTo(sx - sr * 0.6f, sy + sr * 0.95f, sx - sr * 1.0f, sy + sr * 0.5f, sx - sr * 0.95f, sy - sr * 0.75f);
        shield.cubicTo(sx - sr * 0.85f, sy - sr * 0.8f, sx - sr * 0.5f, sy - sr * 0.8f, sx, sy - sr * 1.1f);
        shield.close();
        q.setStyle(Paint.Style.FILL);
        q.setShader(new LinearGradient(sx, sy - sr, sx, sy + sr * 1.2f,
                Color.rgb(96, 190, 255), Color.rgb(20, 86, 200), Shader.TileMode.CLAMP));
        q.setMaskFilter(new BlurMaskFilter(10 * dp, BlurMaskFilter.Blur.OUTER));
        c.drawPath(shield, q);
        q.setMaskFilter(null);
        c.drawPath(shield, q);
        q.setShader(null);
        q.setStyle(Paint.Style.STROKE);
        q.setStrokeWidth(2.5f * dp);
        q.setColor(Color.argb(230, 210, 240, 255));
        c.drawPath(shield, q);
        // 内圈
        c.save();
        c.scale(0.8f, 0.8f, sx, sy + sr * 0.1f);
        q.setStrokeWidth(1.5f * dp);
        q.setColor(Color.argb(120, 220, 245, 255));
        c.drawPath(shield, q);
        c.restore();
        // 对勾
        q.setStrokeWidth(5 * dp);
        q.setStrokeCap(Paint.Cap.ROUND);
        q.setStrokeJoin(Paint.Join.ROUND);
        q.setColor(Color.WHITE);
        Path ck = new Path();
        ck.moveTo(sx - sr * 0.42f, sy + sr * 0.02f);
        ck.lineTo(sx - sr * 0.1f, sy + sr * 0.36f);
        ck.lineTo(sx + sr * 0.46f, sy - sr * 0.32f);
        c.drawPath(ck, q);
        q.setStrokeCap(Paint.Cap.BUTT);

        // 一家人剪影（左下）：两大一小，牵着手
        q.setStyle(Paint.Style.FILL);
        q.setColor(Color.argb(235, 5, 16, 44));
        float base = h * 0.43f;
        person(c, q, w * 0.10f, base, w * 0.055f, w * 0.20f);     // 大人
        person(c, q, w * 0.26f, base, w * 0.052f, w * 0.19f);     // 大人
        person(c, q, w * 0.18f, base, w * 0.034f, w * 0.12f);     // 孩子
        // 脚下的淡淡光
        q.setShader(new RadialGradient(w * 0.18f, base, w * 0.22f, Color.argb(70, 120, 190, 255),
                Color.argb(0, 120, 190, 255), Shader.TileMode.CLAMP));
        tmp.set(w * 0.0f, base - 4 * dp, w * 0.36f, base + 10 * dp);
        c.drawOval(tmp, q);
        q.setShader(null);

        // 摔碎的手机（右侧）
        drawBrokenPhone(c, q, w * 0.80f, h * 0.285f, w * 0.15f);
    }

    /** 一个人：圆头 + 圆角身体 */
    private void person(Canvas c, Paint q, float cx, float baseY, float headR, float bodyH) {
        c.drawCircle(cx, baseY - bodyH - headR * 0.6f, headR, q);
        tmp.set(cx - headR * 1.25f, baseY - bodyH, cx + headR * 1.25f, baseY);
        c.drawRoundRect(tmp, headR, headR, q);
    }

    private void drawBrokenPhone(Canvas c, Paint q, float cx, float cy, float pw) {
        float ph = pw * 1.9f;
        c.save();
        c.rotate(14, cx, cy);
        // 辉光
        q.setStyle(Paint.Style.FILL);
        q.setColor(Color.argb(90, 90, 170, 255));
        q.setMaskFilter(new BlurMaskFilter(14 * dp, BlurMaskFilter.Blur.NORMAL));
        tmp.set(cx - pw, cy - ph / 2, cx + pw, cy + ph / 2);
        c.drawRoundRect(tmp, 14 * dp, 14 * dp, q);
        q.setMaskFilter(null);
        // 机身
        q.setColor(Color.rgb(14, 22, 44));
        c.drawRoundRect(tmp, 12 * dp, 12 * dp, q);
        // 屏幕
        tmp.inset(5 * dp, 5 * dp);
        q.setShader(new LinearGradient(tmp.left, tmp.top, tmp.right, tmp.bottom,
                Color.rgb(36, 96, 190), Color.rgb(12, 30, 80), Shader.TileMode.CLAMP));
        c.drawRoundRect(tmp, 8 * dp, 8 * dp, q);
        q.setShader(null);
        // 裂纹：从撞击点放射
        float ix = cx + pw * 0.25f, iy = cy - ph * 0.12f;
        q.setStyle(Paint.Style.STROKE);
        q.setStrokeCap(Paint.Cap.ROUND);
        q.setColor(Color.argb(235, 220, 240, 255));
        int[] ang = {-170, -120, -75, -20, 25, 70, 115, 160};
        float[] len = {.9f, .6f, 1.0f, .7f, .95f, .6f, .85f, 1.0f};
        for (int i = 0; i < ang.length; i++) {
            double a = Math.toRadians(ang[i]);
            float L = pw * len[i];
            float mx = ix + (float) Math.cos(a) * L * 0.55f;
            float my = iy + (float) Math.sin(a) * L * 0.55f;
            float ex = mx + (float) Math.cos(a + 0.35) * L * 0.5f;
            float ey = my + (float) Math.sin(a + 0.35) * L * 0.5f;
            q.setStrokeWidth(1.6f * dp);
            Path cr = new Path();
            cr.moveTo(ix, iy);
            cr.lineTo(mx, my);
            cr.lineTo(ex, ey);
            c.drawPath(cr, q);
        }
        // 两圈碎裂环
        q.setStrokeWidth(1f * dp);
        q.setColor(Color.argb(150, 220, 240, 255));
        c.drawCircle(ix, iy, pw * 0.28f, q);
        c.drawCircle(ix, iy, pw * 0.55f, q);
        c.restore();

        // 飞出的碎片（不随手机旋转）
        q.setStyle(Paint.Style.FILL);
        float[][] sh = {{-1.25f, .15f, 11, 20}, {-1.1f, .75f, 8, -30}, {1.3f, .55f, 12, 40}, {1.15f, -.2f, 8, 10},
                {-.5f, 1.35f, 10, 55}, {.6f, 1.25f, 7, -20}, {1.0f, 1.1f, 9, 70}, {-1.35f, -.45f, 7, 35}};
        for (float[] s : sh) {
            float sx = cx + s[0] * pw, sy = cy + s[1] * pw;
            float r = s[2] * dp;
            c.save();
            c.rotate(s[3], sx, sy);
            Path tri = new Path();
            tri.moveTo(sx - r, sy + r * .7f);
            tri.lineTo(sx + r * .2f, sy - r);
            tri.lineTo(sx + r, sy + r * .5f);
            tri.close();
            q.setColor(Color.argb(210, 150, 205, 255));
            c.drawPath(tri, q);
            c.restore();
        }
    }

    // ---------------------------------------------------------------- 绘制

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (bg != null) {
            p.setAlpha(255);
            c.drawBitmap(bg, 0, 0, p);
        }
        int save = c.saveLayerAlpha(0, 0, w, h, (int) (outAlpha * 255));

        // 顶部右上角“跳过”
        long left = Math.max(0, TOTAL - t);
        int sec = (int) Math.ceil(left / 1000.0);
        String skip = "跳过 " + sec + "s";
        tp.setTypeface(Typeface.DEFAULT);
        tp.setTextSize(13 * sp);
        float tw = tp.measureText(skip);
        float bw = tw + 28 * dp, bh = 32 * dp;
        float top = 18 * dp + statusPad();
        skipRect.set(w - 18 * dp - bw, top, w - 18 * dp, top + bh);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb(70, 255, 255, 255));
        c.drawRoundRect(skipRect, bh / 2, bh / 2, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1f * dp);
        p.setColor(Color.argb(110, 255, 255, 255));
        c.drawRoundRect(skipRect, bh / 2, bh / 2, p);
        tp.setColor(Color.WHITE);
        tp.setTextAlign(Paint.Align.CENTER);
        c.drawText(skip, skipRect.centerX(), skipRect.centerY() + tp.getTextSize() * 0.35f, tp);

        float cx = w / 2f;

        // 0 标题
        line(c, 0, "别让血汗钱，流进骗子的口袋", cx, h * 0.535f, 26, true, Color.WHITE, w * 0.88f);
        // 1、2 副标题
        line(c, 1, "他叫你“家人”，却盯着你的钱包。", cx, h * 0.595f, 15, false, Color.argb(235, 214, 232, 255), w * 0.88f);
        line(c, 2, "你多想一秒，骗子就少一次机会。", cx, h * 0.635f, 15, false, Color.argb(235, 214, 232, 255), w * 0.88f);

        // 3 标语胶囊
        float a3 = prog(3), dy3 = (1 - a3) * 14 * dp;
        if (a3 > 0) {
            tp.setTypeface(Typeface.DEFAULT_BOLD);
            tp.setTextSize(16 * sp);
            String s = "不轻信  ·  不透露  ·  不转账";
            float pw = tp.measureText(s) + 44 * dp, ph = 44 * dp;
            float py = h * 0.715f + dy3;
            tmp.set(cx - pw / 2, py - ph / 2, cx + pw / 2, py + ph / 2);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.argb((int) (60 * a3), 120, 190, 255));
            c.drawRoundRect(tmp, ph / 2, ph / 2, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.5f * dp);
            p.setColor(Color.argb((int) (200 * a3), 150, 210, 255));
            c.drawRoundRect(tmp, ph / 2, ph / 2, p);
            tp.setColor(Color.argb((int) (255 * a3), 255, 255, 255));
            tp.setTextAlign(Paint.Align.CENTER);
            c.drawText(s, cx, py + tp.getTextSize() * 0.35f, tp);
        }

        // 4、5 底部落款
        line(c, 4, "全民反诈 · 你我同行", cx, h * 0.865f, 17, true, Color.argb(240, 190, 220, 255), w * 0.88f);
        line(c, 5, "———  公益广告 · 传递温暖  ———", cx, h * 0.905f, 12, false, Color.argb(170, 190, 215, 250), w * 0.88f);

        c.restoreToCount(save);
    }

    private float statusPad() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : 24 * dp;
    }

    /** 第 i 行文字的出现进度 0..1（带缓出） */
    private float prog(int i) {
        float x = (t - AT[i]) / 650f;
        if (x <= 0) return 0f;
        if (x >= 1) return 1f;
        return 1f - (1f - x) * (1f - x) * (1f - x);
    }

    private void line(Canvas c, int i, String text, float cx, float y, float size, boolean bold, int color, float maxW) {
        float a = prog(i);
        if (a <= 0) return;
        tp.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        tp.setTextSize(size * sp);
        float wd = tp.measureText(text);
        if (wd > maxW) tp.setTextSize(size * sp * maxW / wd);    // 太宽就自动缩小，保证一行放得下
        tp.setTextAlign(Paint.Align.CENTER);
        tp.setShadowLayer(0, 0, 0, 0);
        int alpha = (int) (Color.alpha(color) * a);
        tp.setColor(Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color)));
        c.drawText(text, cx, y + (1 - a) * 14 * dp, tp);
    }
}
