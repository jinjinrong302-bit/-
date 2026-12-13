package com.qixi.seagull;

import android.annotation.SuppressLint;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

/** iOS 风格的按压反馈：按下时缩小一点，松手时弹回（不影响原来的点击事件） */
public final class Touch {

    private Touch() {
    }

    @SuppressLint("ClickableViewAccessibility")
    public static void press(View v) {
        if (v == null) return;
        v.setOnTouchListener((view, e) -> {
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    view.animate().scaleX(0.95f).scaleY(0.95f).alpha(0.86f).setDuration(110)
                            .setInterpolator(new DecelerateInterpolator()).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(340)
                            .setInterpolator(new OvershootInterpolator(2.2f)).start();
                    break;
            }
            return false;     // 返回 false：点击照常触发
        });
    }

    public static void press(View... vs) {
        for (View v : vs) press(v);
    }
}
