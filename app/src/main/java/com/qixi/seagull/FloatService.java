package com.qixi.seagull;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.WindowManager;

/** 系统级悬浮窗服务：需要「显示在其他应用上层」权限。窗口内容见 FloatPhone。 */
public class FloatService extends Service {

    private static boolean running = false;
    private static FloatService inst;

    /** 带收起动画地关闭悬浮窗（灵动岛再点一次时调用） */
    public static void requestClose() {
        FloatService s = inst;
        if (s != null && s.view != null) s.view.close();
    }

    private WindowManager wm;
    private FloatPhone view;
    private WindowManager.LayoutParams lp;
    private int screenW, screenH;

    public static boolean isRunning() {
        return running;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (view == null) show();
        return START_NOT_STICKY;
    }

    private void show() {
        try {
            Glass.init(getApplicationContext());
            wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
            DisplayMetrics dm = getResources().getDisplayMetrics();
            screenW = dm.widthPixels;
            screenH = dm.heightPixels;
            float dp = dm.density;
            int w = (int) Math.min(380 * dp, screenW - 12 * dp);
            int h = (int) (276 * dp);

            lp = new WindowManager.LayoutParams(w, h,
                    Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                            : WindowManager.LayoutParams.TYPE_PHONE,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.x = (screenW - w) / 2;
            lp.y = (int) (140 * dp);

            view = new FloatPhone(this, w, h, new FloatPhone.Host() {
                @Override
                public void move(int dx, int dy) {
                    lp.x = Math.max(0, Math.min(screenW - lp.width, lp.x + dx));
                    lp.y = Math.max(0, Math.min(screenH - lp.height, lp.y + dy));
                    try {
                        wm.updateViewLayout(view, lp);
                    } catch (Exception ignored) {
                    }
                }

                @Override
                public void closed() {
                    stopSelf();
                }
            });
            wm.addView(view, lp);
            running = true;
            inst = this;
            view.open();
        } catch (Throwable t) {
            // 没有悬浮窗权限或系统拒绝：直接结束，不让应用闪退
            view = null;
            running = false;
            stopSelf();
        }
    }

    @Override
    public void onDestroy() {
        running = false;
        inst = null;
        if (wm != null && view != null) {
            try {
                wm.removeView(view);
            } catch (Exception ignored) {
            }
        }
        view = null;
        super.onDestroy();
    }
}
