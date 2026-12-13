package com.qixi.seagull;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * 真实的权限检测：ADB（Shizuku）、Root、存储。
 *
 * - ADB：检查 WRITE_SECURE_SETTINGS 是否已被 adb 授予（只有 adb / Shizuku / root 才能授予这个权限）
 * - Root：先找 su 文件（不会弹窗），再真正执行 su -c id，返回 uid=0 才算已授权
 * - 存储：安卓 11+ 看“所有文件访问权限”，更低版本看读写存储的运行时权限
 */
public final class PermissionHelper {

    public static final String ADB_PERMISSION = "android.permission.WRITE_SECURE_SETTINGS";
    public static final String SHIZUKU_PACKAGE = "moe.shizuku.privileged.api";

    private static final String[] SU_PATHS = {
            "/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su", "/vendor/bin/su",
            "/system/sbin/su", "/system/sd/xbin/su", "/system/bin/failsafe/su", "/data/local/xbin/su",
            "/data/local/bin/su", "/data/local/su", "/apex/com.android.runtime/bin/su"
    };

    public interface RootCallback {
        void onResult(boolean granted);
    }

    private PermissionHelper() {
    }

    // ---------------- ADB ----------------

    public static boolean adbGranted(Context c) {
        return c.checkSelfPermission(ADB_PERMISSION) == PackageManager.PERMISSION_GRANTED;
    }

    public static String adbCommand(Context c) {
        return "adb shell pm grant " + c.getPackageName() + " " + ADB_PERMISSION;
    }

    public static boolean shizukuInstalled(Context c) {
        try {
            c.getPackageManager().getPackageInfo(SHIZUKU_PACKAGE, 0);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ---------------- Root ----------------

    /** 只看有没有 su 文件，不会触发 root 管理器弹窗 */
    public static boolean hasSuBinary() {
        for (String p : SU_PATHS) {
            if (new File(p).exists()) return true;
        }
        String path = System.getenv("PATH");
        if (path != null) {
            for (String dir : path.split(":")) {
                if (new File(dir, "su").exists()) return true;
            }
        }
        return false;
    }

    /**
     * 真正向 root 管理器申请：执行 su 再运行 id，输出里有 uid=0 才算成功。
     * 在后台线程运行，结果回到主线程。最多等 20 秒（给用户点“允许”的时间）。
     */
    public static void checkRootAsync(RootCallback cb) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            boolean ok = runSuId();
            main.post(() -> {
                try {
                    cb.onResult(ok);
                } catch (Exception ignored) {
                    // 回调时页面可能已关闭，忽略即可
                }
            });
        }, "root-check").start();
    }

    private static boolean runSuId() {
        final Process[] holder = new Process[1];
        ExecutorService ex = Executors.newSingleThreadExecutor();
        Future<Boolean> f = ex.submit((Callable<Boolean>) () -> {
            Process p = Runtime.getRuntime().exec("su");
            holder[0] = p;
            OutputStream os = p.getOutputStream();
            os.write("id\nexit\n".getBytes("UTF-8"));
            os.flush();
            BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            boolean root = false;
            while ((line = br.readLine()) != null) {
                if (line.contains("uid=0")) root = true;
            }
            p.waitFor();
            return root;
        });
        try {
            return f.get(20, TimeUnit.SECONDS);
        } catch (Exception e) {
            if (holder[0] != null) holder[0].destroy();
            return false;
        } finally {
            ex.shutdownNow();
        }
    }

    // ---------------- 存储 ----------------

    public static boolean storageGranted(Context c) {
        if (Build.VERSION.SDK_INT >= 30) {
            return Environment.isExternalStorageManager();
        }
        return c.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
                && c.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    public static void requestStorage(Activity a, int requestCode) {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + a.getPackageName()));
                a.startActivity(i);
            } catch (Exception e) {
                try {
                    a.startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                } catch (Exception e2) {
                    // 部分手机系统找不到这个设置页：退到应用详情页，不让应用闪退
                    try {
                        a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + a.getPackageName())));
                    } catch (Exception ignored) {
                    }
                }
            }
        } else {
            a.requestPermissions(new String[]{
                    android.Manifest.permission.READ_EXTERNAL_STORAGE,
                    android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, requestCode);
        }
    }
}
