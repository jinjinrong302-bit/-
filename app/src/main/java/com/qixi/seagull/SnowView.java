package com.qixi.seagull;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

/**
 * 下雪模式：小圆点缓慢飘落，左右轻轻摇摆。盖在整个应用上面，不挡点击。
 * 开关：setRunning(true/false)；深色页面用白色雪花，浅色页面带一圈淡蓝描边，两边都看得见。
 */
public class SnowView extends View {

    private static final int COUNT = 70;

    private final float dp;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] x = new float[COUNT], y = new float[COUNT], r = new float[COUNT];
    private final float[] speed = new float[COUNT], phase = new float[COUNT], amp = new float[COUNT], freq = new float[COUNT];
    private final java.util.Random rnd = new java.util.Random(7);

    private boolean running = false;
    private boolean dark = false;
    private boolean inited = false;
    private long last = 0;
    private float time = 0f;

    public SnowView(Context c) { this(c, null); }

    public SnowView(Context c, AttributeSet a) {
        super(c, a);
        dp = c.getResources().getDisplayMetrics().density;
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(1f * dp);
        setClickable(false);
        setVisibility(GONE);
    }

    public void setRunning(boolean on) {
        running = on;
        last = 0;
        setVisibility(on ? VISIBLE : GONE);
        if (on) invalidate();
    }

    public void setDark(boolean d) {
        dark = d;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        if (w <= 0 || h <= 0) return;
        for (int i = 0; i < COUNT; i++) spawn(i, w, h, true);
        inited = true;
    }

    private void spawn(int i, int w, int h, boolean anywhere) {
        x[i] = rnd.nextFloat() * w;
        y[i] = anywhere ? rnd.nextFloat() * h : -rnd.nextFloat() * 40 * dp;
        r[i] = (1.3f + rnd.nextFloat() * 2.3f) * dp;
        speed[i] = (20f + rnd.nextFloat() * 32f) * dp;      // 每秒下落 20~52dp：很慢
        phase[i] = rnd.nextFloat() * 6.28f;
        amp[i] = (6f + rnd.nextFloat() * 14f) * dp;
        freq[i] = 0.4f + rnd.nextFloat() * 0.8f;
    }

    @Override
    protected void onDraw(Canvas c) {
        if (!running || !inited) return;
        long now = System.nanoTime();
        float dt = last == 0 ? 0f : Math.min(0.05f, (now - last) / 1e9f);
        last = now;
        time += dt;
        int w = getWidth(), h = getHeight();

        fill.setColor(Color.argb(dark ? 225 : 240, 255, 255, 255));
        edge.setColor(dark ? Color.TRANSPARENT : Color.argb(170, 140, 175, 225));
        for (int i = 0; i < COUNT; i++) {
            y[i] += speed[i] * dt;
            if (y[i] > h + 8 * dp) spawn(i, w, h, false);
            float px = x[i] + (float) Math.sin(time * freq[i] + phase[i]) * amp[i];
            c.drawCircle(px, y[i], r[i], fill);
            if (!dark) c.drawCircle(px, y[i], r[i], edge);
        }
        postInvalidateOnAnimation();
    }
}
