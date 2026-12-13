package com.qixi.seagull;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;

/**
 * 七夕海鸥 - 顶部人脸识别弹出动画（原创绘制，无需任何第三方库）
 *
 * 时间线（毫秒）：
 *   0    – 450   黑色胶囊从顶部展开
 *   450  – 1750  扫描：面容轻轻转动，金色扫描线上下移动
 *   1750 – 2450  识别成功：面容消失，绿色圆环画出，打勾
 *   2450 – 2900  停留，显示“注册成功”
 *   2900 – 3300  收回并消失
 *
 * 用法：FaceScanPopup.show(activity, () -> { 动画结束后要做的事 });
 */
public class FaceScanPopup extends View {

    private static final float TOTAL = 3300f;

    /** 整体大小：1 = 原尺寸，0.7 = 缩小到七成。想再大或再小，只改这个数字 */
    private static final float SCALE = 0.7f;

    private static final int GOLD = Color.parseColor("#F5C96B");
    private static final int GREEN = Color.parseColor("#30D158");
    private static final int WHITE = Color.parseColor("#FFFFFF");
    private static final int MUTED = Color.parseColor("#9A9AA0");

    private final float dp;
    private final Paint pill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint scan = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();
    private final Path seg = new Path();

    private float t = 0f;
    private boolean buzzed = false;
    private String doneText = "识别成功";

    /** 在当前页面顶部播放动画，结束后自动移除并执行 onDone */
    public static void show(Activity activity, Runnable onDone) {
        show(activity, "识别成功", onDone);
    }

    /** successText：识别成功后胶囊里显示的文字 */
    public static void show(Activity activity, String successText, Runnable onDone) {
        ViewGroup root = activity.findViewById(android.R.id.content);
        FaceScanPopup v = new FaceScanPopup(activity);
        v.doneText = successText;
        float dp = activity.getResources().getDisplayMetrics().density * SCALE;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) (230 * dp), Gravity.TOP);
        root.addView(v, lp);
        v.start(() -> {
            root.removeView(v);
            if (onDone != null) onDone.run();
        });
    }

    public FaceScanPopup(Context context) {
        super(context);
        dp = context.getResources().getDisplayMetrics().density * SCALE;

        pill.setColor(Color.BLACK);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        fill.setStyle(Paint.Style.FILL);
        scan.setStrokeWidth(2.5f * dp);
        scan.setStrokeCap(Paint.Cap.ROUND);
        text.setTextAlign(Paint.Align.CENTER);
        // 文字不跟着缩太多，保证看得清
        text.setTextSize(Math.max(12f, 15f * SCALE) * context.getResources().getDisplayMetrics().scaledDensity);
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    private void start(Runnable onEnd) {
        ValueAnimator anim = ValueAnimator.ofFloat(0f, TOTAL);
        anim.setDuration((long) TOTAL);
        anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(a -> {
            t = (float) a.getAnimatedValue();
            invalidate();
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                onEnd.run();
            }
        });
        anim.start();
    }

    // ---------------- 缓动工具 ----------------

    private static float clamp(float x) {
        return Math.max(0f, Math.min(1f, x));
    }

    private static float lerp(float a, float b, float p) {
        return a + (b - a) * p;
    }

    private static float easeOutBack(float x) {
        float c1 = 1.4f, c3 = c1 + 1f;
        return 1f + c3 * (float) Math.pow(x - 1, 3) + c1 * (float) Math.pow(x - 1, 2);
    }

    private static float easeInOut(float x) {
        return x < 0.5f ? 2 * x * x : 1 - (float) Math.pow(-2 * x + 2, 2) / 2;
    }

    private static int mix(int c1, int c2, float p) {
        int r = (int) lerp(Color.red(c1), Color.red(c2), p);
        int g = (int) lerp(Color.green(c1), Color.green(c2), p);
        int b = (int) lerp(Color.blue(c1), Color.blue(c2), p);
        return Color.rgb(r, g, b);
    }

    private static int alpha(int color, float a) {
        return (color & 0x00FFFFFF) | ((int) (255 * clamp(a)) << 24);
    }

    // ---------------- 绘制 ----------------

    @Override
    protected void onDraw(Canvas c) {
        float cx = getWidth() / 2f;
        float top = 8 * dp;

        // 1. 黑色胶囊：展开 → 停留 → 收回
        float open;
        if (t < 450) open = easeOutBack(clamp(t / 450f));
        else if (t < 2900) open = 1f;
        else open = 1f - easeInOut(clamp((t - 2900) / 400f));

        float w = lerp(110 * dp, 210 * dp, open);
        float h = lerp(34 * dp, 196 * dp, open);
        float r = lerp(17 * dp, 46 * dp, Math.min(open, 1f));
        float pillAlpha = clamp(1f - (t - 3150) / 150f);
        pill.setAlpha((int) (255 * pillAlpha));
        rect.set(cx - w / 2, top, cx + w / 2, top + Math.max(h, 1));
        c.drawRoundRect(rect, r, r, pill);

        // 内容整体透明度
        float ca = clamp((t - 250) / 200f) * clamp(1f - (t - 2750) / 200f);
        if (ca <= 0f) return;

        float gx = cx;
        float gy = top + 80 * dp;

        float success = clamp((t - 1750) / 450f);       // 扫描框 → 圆环
        float faceA = ca * (1f - clamp((t - 1700) / 250f));

        // 2. 四角取景框（白 → 绿，并向内收、淡出）
        float hs = lerp(36 * dp, 28 * dp, easeInOut(success));
        float bracketA = ca * (1f - success);
        if (bracketA > 0f) {
            // 扫描时取景框轻轻“呼吸”
            float pulse = t < 1750 ? (float) Math.sin(t / 210f) * 1.2f * dp : 0f;
            stroke.setStrokeWidth(3.4f * dp);
            stroke.setColor(alpha(mix(WHITE, GREEN, success), bracketA));
            drawBrackets(c, gx, gy, hs + pulse, 17 * dp, 15 * dp);
        }

        // 3. Face ID 面容图形：双眼（竖线）、鼻子（带钩）、微笑；左右转头时有透视感
        if (faceA > 0f) {
            float yaw = t > 450 ? (float) Math.sin((t - 450) / 380f) * 0.5f : 0f;   // 转头角度（弧度）
            float sx = (float) Math.cos(yaw);
            c.save();
            c.translate(gx + (float) Math.sin(yaw) * 7 * dp, gy);
            c.scale(sx, 1f);
            stroke.setColor(alpha(WHITE, faceA));
            stroke.setStrokeWidth(3.4f * dp);
            // 双眼
            c.drawLine(-11 * dp, -13 * dp, -11 * dp, -7 * dp, stroke);
            c.drawLine(11 * dp, -13 * dp, 11 * dp, -7 * dp, stroke);
            // 鼻子：竖线 + 往左下的小钩
            path.reset();
            path.moveTo(1.5f * dp, -9 * dp);
            path.lineTo(1.5f * dp, 4 * dp);
            path.quadTo(1.5f * dp, 7.5f * dp, -2.5f * dp, 7.5f * dp);
            c.drawPath(path, stroke);
            // 微笑
            rect.set(-12 * dp, -1 * dp, 12 * dp, 19 * dp);
            c.drawArc(rect, 28, 124, false, stroke);
            c.restore();
        }

        // 5. 绿色圆环 + 打勾
        float ring = clamp((t - 1800) / 450f);
        if (ring > 0f) {
            stroke.setStrokeWidth(4 * dp);
            stroke.setColor(alpha(GREEN, ca));
            rect.set(gx - 32 * dp, gy - 32 * dp, gx + 32 * dp, gy + 32 * dp);
            c.drawArc(rect, -90, 360 * easeInOut(ring), false, stroke);
        }
        float check = clamp((t - 2050) / 350f);
        if (check > 0f) {
            if (!buzzed) {
                buzzed = true;
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            }
            path.reset();
            path.moveTo(gx - 14 * dp, gy + 1 * dp);
            path.lineTo(gx - 4 * dp, gy + 11 * dp);
            path.lineTo(gx + 15 * dp, gy - 9 * dp);
            PathMeasure pm = new PathMeasure(path, false);
            seg.reset();
            pm.getSegment(0, pm.getLength() * easeInOut(check), seg, true);
            stroke.setStrokeWidth(4.5f * dp);
            stroke.setColor(alpha(GREEN, ca));
            c.drawPath(seg, stroke);
        }

        // 6. 文字
        boolean done = t >= 1750;
        text.setColor(alpha(done ? WHITE : MUTED, ca));
        text.setTypeface(done ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        c.drawText(done ? doneText : "Face ID", gx, top + 162 * dp, text);
    }

    /** 画四个圆角的 L 形边角 */
    private void drawBrackets(Canvas c, float x, float y, float half, float len, float rc) {
        float l = x - half, rt = x + half, tp = y - half, b = y + half;
        path.reset();
        // 左上
        path.moveTo(l, tp + len);
        path.lineTo(l, tp + rc);
        path.quadTo(l, tp, l + rc, tp);
        path.lineTo(l + len, tp);
        // 右上
        path.moveTo(rt - len, tp);
        path.lineTo(rt - rc, tp);
        path.quadTo(rt, tp, rt, tp + rc);
        path.lineTo(rt, tp + len);
        // 右下
        path.moveTo(rt, b - len);
        path.lineTo(rt, b - rc);
        path.quadTo(rt, b, rt - rc, b);
        path.lineTo(rt - len, b);
        // 左下
        path.moveTo(l + len, b);
        path.lineTo(l + rc, b);
        path.quadTo(l, b, l, b - rc);
        path.lineTo(l, b - len);
        c.drawPath(path, stroke);
    }
}
