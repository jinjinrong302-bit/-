package com.qixi.seagull;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

/**
 * 灵动岛：顶部的小黑胶囊，写着“hello 海鸥”。
 * - show()：从小变大弹出
 * - 按住有压扁反馈，松手弹回并触发点击
 * - 向上滑可以收起
 */
public class DynamicIsland extends View {

    private final float dp;
    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tx = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private float downY;
    private boolean showing = false;
    private int camTop = 0;
    private Runnable onDismissed;

    public void setOnDismissed(Runnable r) { onDismissed = r; }

    /** 状态栏高度：灵动岛纵向对齐到前置摄像头（状态栏正中） */
    public void setCameraTop(int statusBarPx) { camTop = statusBarPx; }

    public DynamicIsland(Context c) { this(c, null); }

    public DynamicIsland(Context c, AttributeSet a) {
        super(c, a);
        dp = c.getResources().getDisplayMetrics().density;
        bg.setColor(Color.BLACK);
        tx.setColor(Color.WHITE);
        tx.setTextAlign(Paint.Align.CENTER);
        tx.setTypeface(Typeface.DEFAULT_BOLD);
        tx.setTextSize(11 * c.getResources().getDisplayMetrics().scaledDensity);
        dot.setColor(Color.rgb(52, 199, 89));
        setClickable(true);
        setVisibility(GONE);
    }

    /** 把自己放到状态栏下面一点点（只在第一次显示时调用也可以） */
    private void place() {
        // 应用内容本来就在状态栏下面，所以只留一点点间距，贴着顶部
        ViewGroup.LayoutParams lp = getLayoutParams();
        if (lp instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams f = (FrameLayout.LayoutParams) lp;
            f.width = (int) (124 * dp);
            f.height = (int) (28 * dp);
            f.gravity = android.view.Gravity.TOP | android.view.Gravity.CENTER_HORIZONTAL;
            f.topMargin = camTop + (int) (4 * dp);
            setLayoutParams(f);
        }
    }

    public boolean isShowing() { return showing; }

    public void show() {
        if (showing) return;
        showing = true;
        place();
        setVisibility(VISIBLE);
        setPivotX(62 * dp);
        setPivotY(0);
        setScaleX(0.3f);
        setScaleY(0.5f);
        setAlpha(0f);
        setTranslationY(-14 * dp);
        animate().scaleX(1f).scaleY(1f).alpha(1f).translationY(0f)
                .setDuration(520).setInterpolator(new OvershootInterpolator(1.4f)).start();
    }

    public void dismiss() {
        if (!showing) return;
        showing = false;
        animate().scaleX(0.4f).scaleY(0.6f).alpha(0f).translationY(-14 * dp)
                .setDuration(260).setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> { setVisibility(GONE); if (onDismissed != null) onDismissed.run(); }).start();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                downY = e.getRawY();
                animate().scaleX(0.92f).scaleY(0.86f).setDuration(110)
                        .setInterpolator(new DecelerateInterpolator()).start();
                performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                animate().scaleX(1f).scaleY(1f).setDuration(380)
                        .setInterpolator(new OvershootInterpolator(2.4f)).start();
                if (e.getAction() == MotionEvent.ACTION_UP) {
                    if (downY - e.getRawY() > 28 * dp) dismiss();
                    else performClick();
                }
                return true;
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        r.set(0, 0, w, h);
        c.drawRoundRect(r, h / 2, h / 2, bg);
        // 摄像头在正中：hello 画在左边，海鸥画在右边，中间空出两个字的距离
        float gap = 12 * dp;
        float by = h / 2 + tx.getTextSize() * 0.35f;
        tx.setTextAlign(Paint.Align.RIGHT);
        c.drawText("hello", w / 2 - gap, by, tx);
        tx.setTextAlign(Paint.Align.LEFT);
        c.drawText("海鸥", w / 2 + gap, by, tx);
    }
}
