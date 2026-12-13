package com.qixi.seagull;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;

/**
 * 液态玻璃风格开关：窄胶囊轨道 + 宽胶囊玻璃滑块。
 * 按住时滑块变宽、变透明（像一滴水被按扁），松手弹到另一侧；关=灰，开=绿。
 */
public class ToggleView extends View {

    public interface OnChange {
        void onChange(boolean on);
    }

    private final float dp;
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumb = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private boolean on = false;
    private float p = 0f;        // 0 关 .. 1 开
    private float press = 0f;    // 0 .. 1 按下程度
    private OnChange listener;
    private ValueAnimator anim, pressAnim;

    public ToggleView(Context c) { this(c, null); }

    public ToggleView(Context c, AttributeSet a) {
        super(c, a);
        dp = c.getResources().getDisplayMetrics().density;
        setClickable(true);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(1f * dp);
    }

    private View peer;               // 开源玻璃开关接管后，保持同步
    private boolean peerMute = false;

    public void setOnChange(OnChange l) { listener = l; }

    public OnChange getOnChange() { return listener; }

    public void setPeer(View v) { peer = v; }

    public boolean isPeerMuted() { return peerMute; }

    public boolean isChecked() { return on; }

    public void setChecked(boolean checked, boolean animate) {
        on = checked;
        if (peer != null) {
            peerMute = true;
            Glass.call(peer, "setSelected", checked, animate);
            peerMute = false;
        }
        if (anim != null) anim.cancel();
        if (!animate) { p = checked ? 1f : 0f; invalidate(); return; }
        anim = ValueAnimator.ofFloat(p, checked ? 1f : 0f);
        anim.setDuration(320);
        anim.setInterpolator(new OvershootInterpolator(1.2f));
        anim.addUpdateListener(a -> { p = (float) a.getAnimatedValue(); invalidate(); });
        anim.start();
    }

    private void setPress(boolean down) {
        if (pressAnim != null) pressAnim.cancel();
        pressAnim = ValueAnimator.ofFloat(press, down ? 1f : 0f);
        pressAnim.setDuration(160);
        pressAnim.addUpdateListener(a -> { press = (float) a.getAnimatedValue(); invalidate(); });
        pressAnim.start();
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension((int) (64 * dp), (int) (40 * dp));
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                setPress(true);
                return true;
            case MotionEvent.ACTION_UP:
                setPress(false);
                performClick();
                setChecked(!on, true);
                if (listener != null) listener.onChange(on);
                return true;
            case MotionEvent.ACTION_CANCEL:
                setPress(false);
                return true;
        }
        return true;
    }

    private static int mix(int a, int b, float t) {
        return Color.rgb(
                (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float th = 30 * dp;                       // 轨道高度
        float ty = (h - th) / 2f;
        r.set(2 * dp, ty, w - 2 * dp, ty + th);

        float pc = Math.max(0f, Math.min(1f, p));
        track.setColor(mix(Color.rgb(228, 229, 234), Color.rgb(52, 199, 89), pc));
        c.drawRoundRect(r, th / 2, th / 2, track);

        // 玻璃滑块：平时 40x26，按住时 48x30 并变透明
        float tw = (40 + 8 * press) * dp;
        float tH = (26 + 4 * press) * dp;
        float margin = 2 * dp;
        float minC = r.left + margin + tw / 2f;
        float maxC = r.right - margin - tw / 2f;
        float cx = minC + (maxC - minC) * p;
        float cy = h / 2f;
        RectF t = new RectF(cx - tw / 2, cy - tH / 2, cx + tw / 2, cy + tH / 2);

        thumb.setShadowLayer(5 * dp, 0, 2 * dp, Color.argb(70, 0, 0, 0));
        thumb.setShader(new LinearGradient(0, t.top, 0, t.bottom,
                Color.argb((int) (255 - 70 * press), 255, 255, 255),
                Color.argb((int) (240 - 70 * press), 244, 246, 250), Shader.TileMode.CLAMP));
        c.drawRoundRect(t, tH / 2, tH / 2, thumb);
        thumb.clearShadowLayer();
        thumb.setShader(null);

        // 描边高光
        line.setShader(new LinearGradient(0, t.top, 0, t.bottom,
                Color.argb(255, 255, 255, 255), Color.argb(70, 150, 160, 180), Shader.TileMode.CLAMP));
        c.drawRoundRect(t, tH / 2, tH / 2, line);
    }
}
