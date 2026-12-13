package com.qixi.seagull;

import android.content.Context;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

/** 设置页的深色背景：几条柔和模糊的灰色粗圆环叠在黑底上（自己画的，不是图片）。 */
public class RingsView extends View {

    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shade = new Paint();

    public RingsView(Context c) { this(c, null); }

    public RingsView(Context c, AttributeSet a) {
        super(c, a);
        setLayerType(LAYER_TYPE_SOFTWARE, null);   // 模糊效果需要软件层
        ring.setStyle(Paint.Style.STROKE);
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        c.drawColor(Color.rgb(5, 5, 8));
        float[][] rings = {{.06f, .16f, .46f}, {1.0f, .36f, .52f}, {.42f, .60f, .42f}, {.96f, .88f, .42f}, {-.02f, .98f, .36f}};
        for (float[] g : rings) {
            float cx = g[0] * w, cy = g[1] * h, rad = g[2] * w;
            ring.setStrokeWidth(.17f * w);
            ring.setMaskFilter(new BlurMaskFilter(.035f * w, BlurMaskFilter.Blur.NORMAL));
            ring.setShader(new LinearGradient(cx - rad, cy - rad, cx + rad, cy + rad,
                    Color.rgb(176, 182, 194), Color.rgb(16, 16, 20), Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, rad, ring);
        }
        // 上下压暗一点，保证白字清楚
        shade.setShader(new LinearGradient(0, 0, 0, h, Color.argb(110, 0, 0, 0), Color.argb(40, 0, 0, 0), Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, shade);
    }
}
