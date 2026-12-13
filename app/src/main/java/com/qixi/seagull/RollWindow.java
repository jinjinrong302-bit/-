package com.qixi.seagull;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 悬浮窗（应用内）：白色圆角卡片，从中线像卷轴一样向上下展开。
 * 第 1 页：卡密验证（卡密 1234）；验证成功 → 第 2 页：正在开发…
 */
public class RollWindow extends FrameLayout {

    public interface Callback {
        void onVerified();
        void onFail();
        default void onOpened() { }
        default void onClosed() { }
    }

    private static final String CARD = "1234";

    private final float dp;
    private final LinearLayout panel;
    private final LinearLayout page1;
    private final LinearLayout page2;
    private final EditText input;
    private final TextView devText;
    private final Paint rod = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rr = new RectF();

    private float reveal = 0f;
    private ValueAnimator anim, dotAnim;
    private boolean open = false;
    private boolean verified = false;
    private Callback callback;

    public RollWindow(Context c) { this(c, null); }

    public RollWindow(Context c, android.util.AttributeSet a) {
        super(c, a);
        dp = c.getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        setClickable(true);
        setVisibility(GONE);
        verified = prefs().getBoolean("card_ok", false);      // 卡密验证过就记住，下次不用再输

        // ---- 白色卡片 ----
        panel = new LinearLayout(c);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pd = (int) (22 * dp);
        panel.setPadding(pd, pd, pd, (int) (20 * dp));
        GradientDrawable pbg = new GradientDrawable();
        pbg.setColor(Color.WHITE);
        pbg.setCornerRadius(26 * dp);
        panel.setBackground(pbg);
        addView(panel, new LayoutParams((int) (292 * dp), LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        // 右上角关闭 ×
        TextView x = new TextView(c);
        x.setText("×");
        x.setTextSize(24);
        x.setTextColor(Color.rgb(160, 162, 170));
        x.setGravity(Gravity.CENTER);
        x.setClickable(true);
        x.setOnClickListener(v -> close());
        // 内容区固定高度，两页切换时窗口不会变形
        FrameLayout content = new FrameLayout(c);
        panel.addView(content, new LinearLayout.LayoutParams(-1, (int) (196 * dp)));

        // ---- 第 1 页：卡密验证 ----
        page1 = new LinearLayout(c);
        page1.setOrientation(LinearLayout.VERTICAL);
        page1.addView(text(c, "卡密验证", 19, true, Color.rgb(17, 17, 17)), new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, -2);
        slp.topMargin = (int) (4 * dp);
        page1.addView(text(c, "请输入卡密以继续使用", 13, false, Color.rgb(125, 128, 138)), slp);

        input = new EditText(c);
        input.setHint("请输入卡密");
        input.setHintTextColor(Color.rgb(165, 168, 176));
        input.setTextColor(Color.rgb(17, 17, 17));
        input.setTextSize(15);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setPadding((int) (16 * dp), 0, (int) (16 * dp), 0);
        GradientDrawable ibg = new GradientDrawable();
        ibg.setColor(Color.rgb(243, 244, 247));
        ibg.setCornerRadius(15 * dp);
        input.setBackground(ibg);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-1, (int) (50 * dp));
        ilp.topMargin = (int) (22 * dp);
        page1.addView(input, ilp);

        TextView btn = text(c, "验证卡密", 16, true, Color.WHITE);
        btn.setGravity(Gravity.CENTER);
        btn.setBackgroundResource(R.drawable.btn_black);
        btn.setClickable(true);
        btn.setOnClickListener(v -> verify());
        Touch.press(btn);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, (int) (50 * dp));
        blp.topMargin = (int) (14 * dp);
        page1.addView(btn, blp);
        content.addView(page1, new FrameLayout.LayoutParams(-1, -1));

        // ---- 第 2 页：正在开发 ----
        page2 = new LinearLayout(c);
        page2.setOrientation(LinearLayout.VERTICAL);
        page2.setGravity(Gravity.CENTER);
        ImageView logo = new ImageView(c);
        logo.setBackgroundResource(R.drawable.avatar_bg);
        logo.setImageResource(R.drawable.ic_seagull);
        int lp8 = (int) (13 * dp);
        logo.setPadding(lp8, lp8, lp8, lp8);
        page2.addView(logo, new LinearLayout.LayoutParams((int) (60 * dp), (int) (60 * dp)));
        devText = text(c, "正在开发…", 19, true, Color.rgb(17, 17, 17));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
        dlp.topMargin = (int) (18 * dp);
        page2.addView(devText, dlp);
        LinearLayout.LayoutParams d2 = new LinearLayout.LayoutParams(-2, -2);
        d2.topMargin = (int) (6 * dp);
        page2.addView(text(c, "新功能正在路上，敬请期待", 13, false, Color.rgb(125, 128, 138)), d2);
        page2.setVisibility(GONE);
        content.addView(page2, new FrameLayout.LayoutParams(-1, -1));

        // × 放最后，盖在最上面
        FrameLayout.LayoutParams xlp = new FrameLayout.LayoutParams((int) (36 * dp), (int) (36 * dp),
                Gravity.TOP | Gravity.END);
        xlp.topMargin = (int) (-12 * dp);
        xlp.rightMargin = (int) (-12 * dp);
        content.addView(x, xlp);
    }

    private TextView text(Context c, String s, int sp, boolean bold, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private android.content.SharedPreferences prefs() {
        return getContext().getSharedPreferences("qixi_app", Context.MODE_PRIVATE);
    }

    /** 重置应用数据时调用：清掉“已验证”状态，下次要重新输入卡密 */
    public void setVerified(boolean v) {
        verified = v;
        prefs().edit().putBoolean("card_ok", v).apply();
        showPage();
    }

    public void setCallback(Callback cb) { callback = cb; }

    public boolean isOpen() { return open; }

    public boolean isVerified() { return verified; }

    // ---------------- 打开 / 关闭 ----------------

    public void open() {
        if (open) return;
        open = true;
        showPage();
        input.setText("");
        setVisibility(VISIBLE);
        if (callback != null) callback.onOpened();
        run(reveal, 1f, 640);
    }

    public void close() {
        if (!open) return;
        open = false;
        hideKeyboard();
        stopDots();
        run(reveal, 0f, 420);
    }

    private void run(float from, float to, long ms) {
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(from, to);
        anim.setDuration(ms);
        anim.setInterpolator(new DecelerateInterpolator(1.8f));
        anim.addUpdateListener(a -> { reveal = (float) a.getAnimatedValue(); invalidate(); });
        anim.addListener(new android.animation.AnimatorListenerAdapter() {
            boolean cancelled = false;
            @Override public void onAnimationCancel(android.animation.Animator animation) { cancelled = true; }
            @Override public void onAnimationEnd(android.animation.Animator animation) {
                if (!cancelled && !open) {
                    setVisibility(GONE);
                    if (callback != null) callback.onClosed();
                }
            }
        });
        anim.start();
    }

    private void showPage() {
        page1.setVisibility(verified ? GONE : VISIBLE);
        page2.setVisibility(verified ? VISIBLE : GONE);
        if (verified) startDots();
    }

    /** “正在开发” 后面的省略号轻轻跳动 */
    private void startDots() {
        stopDots();
        dotAnim = ValueAnimator.ofInt(0, 3);
        dotAnim.setDuration(1500);
        dotAnim.setRepeatCount(ValueAnimator.INFINITE);
        dotAnim.addUpdateListener(a -> {
            int n = (int) a.getAnimatedValue();
            String d = n == 0 ? "" : n == 1 ? "." : n == 2 ? ".." : "...";
            devText.setText("正在开发" + d);
        });
        dotAnim.start();
    }

    private void stopDots() {
        if (dotAnim != null) dotAnim.cancel();
        devText.setText("正在开发…");
    }

    private void hideKeyboard() {
        InputMethodManager im = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (im != null) im.hideSoftInputFromWindow(getWindowToken(), 0);
    }

    private void verify() {
        String s = input.getText().toString().trim();
        if (CARD.equals(s)) {
            verified = true;
            prefs().edit().putBoolean("card_ok", true).apply();
            hideKeyboard();
            page1.animate().alpha(0f).setDuration(160).withEndAction(() -> {
                page1.setVisibility(GONE);
                page1.setAlpha(1f);
                page2.setAlpha(0f);
                page2.setVisibility(VISIBLE);
                page2.animate().alpha(1f).setDuration(260).start();
                startDots();
            }).start();
            if (callback != null) callback.onVerified();
        } else {
            Toast.makeText(getContext(), s.isEmpty() ? "请输入卡密" : "卡密错误", Toast.LENGTH_SHORT).show();
            panel.animate().translationX(10 * dp).setDuration(50).withEndAction(() ->
                    panel.animate().translationX(-8 * dp).setDuration(60).withEndAction(() ->
                            panel.animate().translationX(0).setDuration(80).start()).start()).start();
            if (callback != null) callback.onFail();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (anim != null) anim.cancel();
        if (dotAnim != null) dotAnim.cancel();
    }

    // ---------------- 卷轴绘制 ----------------

    @Override
    protected void dispatchDraw(Canvas c) {
        c.drawColor(Color.argb((int) (100 * reveal), 0, 0, 0));      // 背景压暗
        float top = panel.getTop(), bottom = panel.getBottom();
        float cy = (top + bottom) / 2f;
        float half = (bottom - top) / 2f * reveal;
        int save = c.save();
        c.clipRect(panel.getLeft() - 20 * dp, cy - half, panel.getRight() + 20 * dp, cy + half);
        super.dispatchDraw(c);
        c.restoreToCount(save);

        // 上下两根细卷轴杆，随展开向外移动，快展开完时淡出
        float fade = reveal > 0.85f ? Math.max(0f, 1f - (reveal - 0.85f) / 0.15f) : 1f;
        if (reveal > 0f && fade > 0f) {
            float l = panel.getLeft() + 10 * dp, rgt = panel.getRight() - 10 * dp;
            float th = 6 * dp;
            for (int i = 0; i < 2; i++) {
                float y = i == 0 ? cy - half : cy + half;
                rr.set(l, y - th / 2, rgt, y + th / 2);
                rod.setShader(new LinearGradient(0, rr.top, 0, rr.bottom,
                        Color.argb((int) (255 * fade), 255, 255, 255),
                        Color.argb((int) (255 * fade), 205, 208, 216), Shader.TileMode.CLAMP));
                rod.setShadowLayer(3 * dp, 0, 1 * dp, Color.argb((int) (70 * fade), 0, 0, 0));
                c.drawRoundRect(rr, th / 2, th / 2, rod);
            }
            rod.setShader(null);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_UP && open && reveal > 0.95f) {
            if (e.getX() < panel.getLeft() || e.getX() > panel.getRight()
                    || e.getY() < panel.getTop() || e.getY() > panel.getBottom()) {
                close();
            }
        }
        return true;
    }
}
