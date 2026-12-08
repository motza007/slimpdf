package com.pmdeveloper.slimpdf;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

public final class SlimPdfViews {

    private SlimPdfViews() {}

    public static final class AuroraBackdropView extends View {
        private final SatinTheme theme;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        public AuroraBackdropView(Context ctx, SatinTheme theme) {
            super(ctx);
            this.theme = theme;
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            c.drawColor(theme.surfaceBg);
            paint.setShader(new RadialGradient(w * 0.16f, h * 0.12f, Math.max(1f, w * 0.72f), theme.orb1, 0, Shader.TileMode.CLAMP));
            c.drawCircle(w * 0.16f, h * 0.12f, w * 0.72f, paint);
            paint.setShader(new RadialGradient(w * 0.88f, h * 0.34f, Math.max(1f, w * 0.65f), theme.orb2, 0, Shader.TileMode.CLAMP));
            c.drawCircle(w * 0.88f, h * 0.34f, w * 0.65f, paint);
            paint.setShader(new RadialGradient(w * 0.45f, h * 0.88f, Math.max(1f, w * 0.72f), theme.orb3, 0, Shader.TileMode.CLAMP));
            c.drawCircle(w * 0.45f, h * 0.88f, w * 0.72f, paint);
            paint.setShader(null);
        }
    }

    public static final class CompressionArcView extends View {
        private final SatinTheme theme;
        private int savedPct = 64;
        private String topLabel = "8.4 MB -> 3.0 MB";
        private String bottomLabel = "READY";
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bigText = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint subText = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF oval = new RectF();

        public CompressionArcView(Context ctx, SatinTheme theme) {
            super(ctx);
            this.theme = theme;
            trackPaint.setStyle(Paint.Style.STROKE);
            trackPaint.setStrokeWidth(SatinTheme.dp(ctx, 10f));
            trackPaint.setStrokeCap(Paint.Cap.ROUND);
            trackPaint.setColor(theme.dark ? 0x33FFFFFF : 0x22000000);

            arcPaint.setStyle(Paint.Style.STROKE);
            arcPaint.setStrokeWidth(SatinTheme.dp(ctx, 10f));
            arcPaint.setStrokeCap(Paint.Cap.ROUND);
            arcPaint.setColor(theme.accentStart);

            bigText.setColor(theme.ink);
            bigText.setTextAlign(Paint.Align.CENTER);
            bigText.setTextSize(SatinTheme.dp(ctx, 22f));
            bigText.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD));

            subText.setColor(theme.muted);
            subText.setTextAlign(Paint.Align.CENTER);
            subText.setTextSize(SatinTheme.dp(ctx, 11.5f));
        }

        public void updateStats(int pct, String top, String bottom) {
            this.savedPct = Math.max(0, Math.min(99, pct));
            this.topLabel = top != null ? top : "";
            this.bottomLabel = bottom != null ? bottom : "";
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float r = Math.min(w * 0.34f, h * 0.48f);
            float cx = w * 0.5f, cy = h * 0.54f;
            oval.set(cx - r, cy - r, cx + r, cy + r);
            c.drawArc(oval, 150f, 240f, false, trackPaint);
            c.drawArc(oval, 150f, 240f * (savedPct / 100f), false, arcPaint);
            c.drawText("-" + savedPct + "%", cx, cy + SatinTheme.dp(getContext(), 2f), bigText);
            c.drawText(topLabel, cx, cy + SatinTheme.dp(getContext(), 20f), subText);
            c.drawText(bottomLabel, cx, cy + SatinTheme.dp(getContext(), 36f), subText);
        }
    }
}
