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

/** 系统级灵动岛：悬浮在所有应用最上面，对准前置摄像头。点一下开/关悬浮窗；没验证卡密就回应用输入卡密；向上滑收起。 */
public class IslandService extends Service {

    private WindowManager wm;
    private DynamicIsland island;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (island == null) show();
        return START_NOT_STICKY;
    }

    private void show() {
        try {
            wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
            DisplayMetrics dm = getResources().getDisplayMetrics();
            float dp = dm.density;
            int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
            int sb = id > 0 ? getResources().getDimensionPixelSize(id) : (int) (28 * dp);

            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    (int) (124 * dp), (int) (28 * dp),
                    Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                            : WindowManager.LayoutParams.TYPE_PHONE,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            lp.y = sb + (int) (4 * dp);       // 上下位置：状态栏（摄像头）下面 4dp，想再往下就加大 4
            if (Build.VERSION.SDK_INT >= 28) {
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            }

            island = new DynamicIsland(this);
            island.setOnDismissed(this::stopSelf);
            island.setOnClickListener(v -> onClick());
            wm.addView(island, lp);
            island.show();
        } catch (Throwable t) {
            island = null;
            stopSelf();
        }
    }

    private void onClick() {
        boolean ok = getSharedPreferences("qixi_app", MODE_PRIVATE).getBoolean("card_ok", false);
        try {
            if (ok) {
                if (FloatService.isRunning()) FloatService.requestClose();
                else startService(new Intent(this, FloatService.class));
            } else {
                Intent i = new Intent(this, MainActivity.class);
                i.putExtra("open_card", true);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP
                        | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
                startActivity(i);
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onDestroy() {
        if (wm != null && island != null) {
            try {
                wm.removeView(island);
            } catch (Exception ignored) {
            }
        }
        island = null;
        super.onDestroy();
    }
}
