package com.noor.adhkar;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

/**
 * Draws the Naseem widget artwork natively: a charcoal glass card with an emerald glow, a tick-ring dial
 * and a rounded progress bar. RemoteViews cannot blur or draw gradients, so these are rendered as small
 * bitmaps (capped in size to stay far below the RemoteViews memory limit).
 */
final class WidgetArt {
    private static final float MAX_CARD_PIXELS = 300000f;

    private WidgetArt() {}

    static final int K_PRAYER = 0, K_COUNTDOWN = 1, K_TASBEEH = 2, K_HIJRI = 3, K_QUOTE = 4, K_MEAL = 5, K_CUSTOM = 6;
    static final int ART_GLOW = 0, ART_WAVE = 1, ART_ROUTE = 2, ART_QUOTE = 3, ART_CHART = 4;
    /** Base hue of each widget when the accent is "auto" (every widget gets its own colour, like the reference cards). */
    private static final int[] HUES = {0xFFE8960F, 0xFF2F7BE0, 0xFF8FA81C, 0xFF7A4FD8, 0xFF12A196, 0xFFE0583A, 0xFF1F9D6B};

    /** Colours resolved from the saved widget theme, accent and widget kind. */
    static final class Style {
        boolean light;
        int glow;
        int bright;
        int fg;
        int muted;
    }

    static Style style(Context c) {
        return style(c, K_CUSTOM);
    }

    static Style style(Context c, int kind) {
        SharedPreferences p = NoorWidgetStore.prefs(c);
        String theme = p.getString(NoorWidgetStore.WIDGET_THEME, "dark");
        String accent = p.getString(NoorWidgetStore.WIDGET_ACCENT, "auto");
        Style s = new Style();
        s.light = "light".equals(theme);
        if ("blue".equals(accent)) {
            s.glow = 0xFF2F6FD0;
        } else if ("silver".equals(accent)) {
            s.glow = 0xFF8B98A3;
        } else if ("emerald".equals(accent)) {
            s.glow = 0xFF1F9D6B;
        } else {
            s.glow = HUES[Math.max(0, Math.min(HUES.length - 1, kind))];
        }
        s.bright = s.light ? mix(s.glow, 0xFF000000, 0.35f) : mix(s.glow, 0xFFFFFFFF, 0.55f);
        s.fg = s.light ? 0xFF111A15 : 0xFFFFFFFF;
        s.muted = s.light ? 0xFF26322C : 0xF0FFFFFF;
        return s;
    }

    /** Blend {@code a} toward {@code b} by {@code t} (0..1), opaque. */
    static int mix(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((Math.max(0, Math.min(255, alpha))) << 24);
    }

    private static void glow(Canvas cv, float x, float y, float radius, int color, Paint p) {
        p.setShader(new RadialGradient(x, y, radius, color, withAlpha(color, 0), Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, cv.getWidth(), cv.getHeight(), p);
        p.setShader(null);
    }

    /** Backwards-compatible: glow card. */
    static Bitmap card(Context c, int wDp, int hDp, Style s, boolean cornerGlow) {
        return card(c, wDp, hDp, s, ART_GLOW, 0f);
    }

    /** Corner radius: about 22% of the shorter side: clearly rounded, but it never cuts into the text. */
    private static float radius(float w, float h) {
        return Math.min(w, h) * 0.22f;
    }

    /** Rounded gradient card with a hue bloom, plus optional art (wave, route, quote mark, chart) drawn behind the text. */
    static Bitmap card(Context c, int wDp, int hDp, Style s, int art, float progress) {
        float d = c.getResources().getDisplayMetrics().density;
        float w = Math.max(80, wDp) * d;
        float h = Math.max(60, hDp) * d;
        float scale = (float) Math.min(1.0, Math.sqrt(MAX_CARD_PIXELS / (w * h)));
        int bw = Math.max(1, Math.round(w * scale));
        int bh = Math.max(1, Math.round(h * scale));
        float r = radius(bw, bh);
        float u = d * scale;
        Bitmap bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Path clip = new Path();
        clip.addRoundRect(new RectF(0, 0, bw, bh), r, r, Path.Direction.CW);
        cv.save();
        cv.clipPath(clip);
        int top = s.light ? mix(s.glow, 0xFFFFFFFF, 0.80f) : mix(s.glow, 0xFF000000, 0.74f);
        int bottom = s.light ? mix(s.glow, 0xFFFFFFFF, 0.90f) : mix(s.glow, 0xFF000000, 0.88f);
        p.setShader(new LinearGradient(0, 0, bw * 0.3f, bh, top, bottom, Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, bw, bh, p);
        p.setShader(null);
        // Colour theory: the glow uses the hue darkened to a mid-low luminance, so white text on top of it keeps a
        // contrast of at least ~4.5:1; the bright tint is reserved for thin lines, handles and large numerals.
        int gc = s.light ? s.glow : mix(s.glow, 0xFF000000, 0.32f);
        int strong = s.light ? 0x70 : 0xCC;
        if (art == ART_ROUTE || art == ART_QUOTE) {
            glow(cv, bw * 0.95f, bh * 0.05f, Math.max(bw, bh) * 0.80f, withAlpha(gc, strong), p);
        } else {
            glow(cv, bw * 0.80f, bh * 1.10f, Math.max(bw * 0.75f, bh * 0.95f), withAlpha(gc, strong), p);
        }
        if (bw > bh * 1.6f && art != ART_QUOTE) {
            // Wide cards: a frosted panel behind the time/countdown block gives the rectangle structure.
            Paint panel = new Paint(Paint.ANTI_ALIAS_FLAG);
            panel.setColor(withAlpha(s.light ? 0xFF000000 : 0xFFFFFFFF, s.light ? 0x10 : 0x1C));
            RectF pr = new RectF(bw - 160f * u, 12f * u, bw - 12f * u, 80f * u);
            cv.drawRoundRect(pr, 16f * u, 16f * u, panel);
            Paint pl = line(Math.max(1f, 1f * u), withAlpha(s.light ? 0xFF000000 : 0xFFFFFFFF, 0x26));
            cv.drawRoundRect(pr, 16f * u, 16f * u, pl);
        }
        if (art == ART_QUOTE) {
            Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
            bar.setColor(s.bright);
            cv.drawRoundRect(new RectF(14f * u, 26f * u, 18.5f * u, bh - 26f * u), 3f * u, 3f * u, bar);
        }
        if (art == ART_WAVE) wave(cv, bw, bh, u, progress, s);
        else if (art == ART_ROUTE) route(cv, bw, bh, u, progress, s);
        else if (art == ART_QUOTE) quoteMark(cv, bw, bh, u, s);
        else if (art == ART_CHART) chart(cv, bw, bh, u, progress, s);
        cv.restore();

        Paint st = new Paint(Paint.ANTI_ALIAS_FLAG);
        st.setStyle(Paint.Style.STROKE);
        float sw = Math.max(1f, 1.2f * u);
        st.setStrokeWidth(sw);
        st.setShader(new LinearGradient(0, 0, 0, bh,
            s.light ? 0xA0FFFFFF : 0x40FFFFFF, withAlpha(s.glow, s.light ? 0x60 : 0x70), Shader.TileMode.CLAMP));
        cv.drawRoundRect(new RectF(sw / 2, sw / 2, bw - sw / 2, bh - sw / 2), r - sw / 2, r - sw / 2, st);
        return bmp;
    }

    private static Paint line(float width, int color) {
        Paint l = new Paint(Paint.ANTI_ALIAS_FLAG);
        l.setStyle(Paint.Style.STROKE);
        l.setStrokeCap(Paint.Cap.ROUND);
        l.setStrokeJoin(Paint.Join.ROUND);
        l.setStrokeWidth(width);
        l.setColor(color);
        return l;
    }

    private static void handle(Canvas cv, float x, float y, float rad, Style s) {
        Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
        g.setShader(new RadialGradient(x, y, rad * 3.2f, withAlpha(s.bright, 0xB0), withAlpha(s.bright, 0), Shader.TileMode.CLAMP));
        cv.drawCircle(x, y, rad * 3.2f, g);
        Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        dot.setColor(0xFFFFFFFF);
        cv.drawCircle(x, y, rad, dot);
    }

    /** Humidity-style wave fill with a vertical marker and handle; the level rises with {@code progress}. */
    private static void wave(Canvas cv, int bw, int bh, float u, float progress, Style s) {
        float pr = Math.max(0f, Math.min(1f, progress));
        float base = bh * (0.90f - 0.20f * pr);
        float amp = bh * 0.045f;
        Path fill = new Path();
        Path edge = new Path();
        for (int x = 0; x <= bw; x += 3) {
            float y = base + amp * (float) Math.sin(x / (float) bw * 6.2832f * 1.5f + 0.6f);
            if (x == 0) { fill.moveTo(0, y); edge.moveTo(0, y); } else { fill.lineTo(x, y); edge.lineTo(x, y); }
        }
        fill.lineTo(bw, bh);
        fill.lineTo(0, bh);
        fill.close();
        Paint f = new Paint(Paint.ANTI_ALIAS_FLAG);
        f.setShader(new LinearGradient(0, base - amp, 0, bh, withAlpha(s.bright, 0x66), withAlpha(s.glow, 0x22), Shader.TileMode.CLAMP));
        cv.drawPath(fill, f);
        cv.drawPath(edge, line(2f * u, withAlpha(s.bright, 0xE0)));
        float mx = bw * 0.5f;
        float my = base + amp * (float) Math.sin(0.5f * 6.2832f * 1.5f + 0.6f);
        Paint m = line(1.4f * u, withAlpha(0xFFFFFFFF, 0x70));
        cv.drawLine(mx, my, mx, bh, m);
        handle(cv, mx, my, 4.5f * u, s);
    }

    /** Steps-style smooth chart in the lower part of the card, with a handle at {@code progress}. */
    private static void chart(Canvas cv, int bw, int bh, float u, float progress, Style s) {
        float pr = Math.max(0f, Math.min(1f, progress));
        float x0 = bw * 0.08f;
        float x1 = bw * 0.92f;
        float mid = bh * 0.87f;
        float amp = bh * 0.07f;
        Path line = new Path();
        Path area = new Path();
        float hx = x0 + (x1 - x0) * pr;
        float hy = mid;
        boolean first = true;
        for (float x = x0; x <= x1; x += 3f) {
            float t = (x - x0) / (x1 - x0);
            float y = mid - amp * (float) (Math.sin(t * 9.0 + 0.4) * 0.7 + Math.sin(t * 21.0) * 0.25) - amp * 0.8f * t;
            if (first) { line.moveTo(x, y); area.moveTo(x, bh); area.lineTo(x, y); first = false; }
            else { line.lineTo(x, y); area.lineTo(x, y); }
            if (x <= hx) hy = y;
        }
        area.lineTo(x1, bh);
        area.close();
        Paint f = new Paint(Paint.ANTI_ALIAS_FLAG);
        f.setShader(new LinearGradient(0, mid - amp * 2, 0, bh, withAlpha(s.bright, 0x50), withAlpha(s.glow, 0x00), Shader.TileMode.CLAMP));
        cv.drawPath(area, f);
        cv.drawPath(line, line(2.4f * u, withAlpha(s.bright, 0xF0)));
        handle(cv, hx, hy, 4f * u, s);
    }

    /** Flight-style dotted route along the bottom with a crescent travelling from one end to the other. */
    private static void route(Canvas cv, int bw, int bh, float u, float progress, Style s) {
        float pr = Math.max(0f, Math.min(1f, progress));
        float x0 = bw * 0.11f;
        float x1 = bw * 0.89f;
        float y = bh - 17f * u;
        Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        float gap = 7f * u;
        float hx = x0 + (x1 - x0) * pr;
        for (float x = x0; x <= x1; x += gap) {
            dot.setColor(x <= hx ? withAlpha(s.bright, 0xF0) : withAlpha(0xFFFFFFFF, 0x55));
            cv.drawCircle(x, y, 1.3f * u, dot);
        }
        Paint end = new Paint(Paint.ANTI_ALIAS_FLAG);
        end.setColor(withAlpha(0xFFFFFFFF, 0xCC));
        cv.drawCircle(x0, y, 3.2f * u, end);
        Paint ring = line(1.4f * u, withAlpha(0xFFFFFFFF, 0xCC));
        cv.drawCircle(x1, y, 3.2f * u, ring);
        // crescent = disc minus an offset disc
        float cr = 8.5f * u;
        Path disc = new Path();
        disc.addCircle(hx, y, cr, Path.Direction.CW);
        Path cut = new Path();
        cut.addCircle(hx + cr * 0.45f, y - cr * 0.1f, cr * 0.85f, Path.Direction.CW);
        Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
        halo.setShader(new RadialGradient(hx, y, cr * 2.6f, withAlpha(s.bright, 0xA0), withAlpha(s.bright, 0), Shader.TileMode.CLAMP));
        cv.drawCircle(hx, y, cr * 2.6f, halo);
        if (disc.op(cut, Path.Op.DIFFERENCE)) {
            Paint moon = new Paint(Paint.ANTI_ALIAS_FLAG);
            moon.setColor(0xFFFFFFFF);
            cv.drawPath(disc, moon);
        } else {
            Paint moon = new Paint(Paint.ANTI_ALIAS_FLAG);
            moon.setColor(0xFFFFFFFF);
            cv.drawCircle(hx, y, cr * 0.7f, moon);
        }
    }

    /** Large translucent opening quotation mark behind a quote. */
    private static void quoteMark(Canvas cv, int bw, int bh, float u, Style s) {
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setTextSize(Math.min(bh * 1.1f, 120f * u));
        t.setTypeface(Typeface.SERIF);
        t.setColor(withAlpha(s.light ? s.glow : 0xFFFFFFFF, s.light ? 0x30 : 0x22));
        cv.drawText("\u201C", bw * 0.58f, bh * 0.72f, t);
    }

    /** Golden-hour style arc slider: a glowing arc from left to right with a white handle at {@code progress}. */
    static Bitmap arc(Context c, int wDp, int hDp, float progress, Style s) {
        float d = c.getResources().getDisplayMetrics().density;
        int bw = Math.min(900, Math.max(60, Math.round(wDp * d)));
        int bh = Math.min(300, Math.max(30, Math.round(hDp * d)));
        Bitmap bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        float pad = 10f * d;
        float rx = (bw - 2 * pad) / 2f;
        float ry = Math.max(8f * d, bh - 2 * pad);
        float cx = bw / 2f;
        float cy = bh - pad;
        RectF oval = new RectF(cx - rx, cy - ry, cx + rx, cy + ry);
        float pr = Math.max(0f, Math.min(1f, progress));
        Paint track = line(4f * d, withAlpha(s.light ? 0xFF000000 : 0xFFFFFFFF, 0x2E));
        cv.drawArc(oval, 180f, 180f, false, track);
        if (pr > 0.004f) {
            Paint glowP = line(10f * d, withAlpha(s.bright, 0x55));
            cv.drawArc(oval, 180f, 180f * pr, false, glowP);
            Paint main = line(4f * d, s.bright);
            cv.drawArc(oval, 180f, 180f * pr, false, main);
        }
        double a = Math.toRadians(180.0 + 180.0 * pr);
        handle(cv, cx + (float) Math.cos(a) * rx, cy + (float) Math.sin(a) * ry, 5.5f * d, s);
        return bmp;
    }

    /** Tick-ring dial: ticks up to {@code progress} (0..1) are lit and a needle marks the position. */
    static Bitmap dial(Context c, int sizeDp, float progress, Style s) {
        float d = c.getResources().getDisplayMetrics().density;
        int px = Math.min(420, Math.max(120, Math.round(sizeDp * d)));
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        float cx = px / 2f;
        float cy = px / 2f;
        float r = px / 2f;
        float pr = Math.max(0f, Math.min(1f, progress));
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setStrokeCap(Paint.Cap.ROUND);
        final int n = 72;
        for (int i = 0; i <= n; i++) {
            float frac = i / (float) n;
            double a = Math.toRadians(135.0 + 270.0 * frac);
            boolean major = i % 6 == 0;
            float inner = r * (major ? 0.82f : 0.88f);
            float outer = r * 0.96f;
            t.setStrokeWidth(px * (major ? 0.014f : 0.009f));
            t.setColor(frac <= pr ? s.bright : withAlpha(s.fg, s.light ? 0x40 : 0x3A));
            cv.drawLine(cx + (float) Math.cos(a) * inner, cy + (float) Math.sin(a) * inner,
                cx + (float) Math.cos(a) * outer, cy + (float) Math.sin(a) * outer, t);
        }
        double na = Math.toRadians(135.0 + 270.0 * pr);
        t.setStrokeWidth(px * 0.008f);
        t.setColor(withAlpha(s.fg, 0xE6));
        cv.drawLine(cx + (float) Math.cos(na) * r * 0.70f, cy + (float) Math.sin(na) * r * 0.70f,
            cx + (float) Math.cos(na) * r * 0.99f, cy + (float) Math.sin(na) * r * 0.99f, t);
        return bmp;
    }

    /** Rounded progress bar with an accent gradient fill. */
    static Bitmap bar(Context c, int wDp, float progress, Style s) {
        float d = c.getResources().getDisplayMetrics().density;
        int bw = Math.min(600, Math.max(40, Math.round(wDp * d)));
        int bh = Math.max(6, Math.round(6 * d));
        Bitmap bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float rad = bh / 2f;
        p.setColor(withAlpha(s.fg, s.light ? 0x26 : 0x24));
        cv.drawRoundRect(new RectF(0, 0, bw, bh), rad, rad, p);
        float pr = Math.max(0f, Math.min(1f, progress));
        if (pr > 0f) {
            float fw = Math.max(bh, bw * pr);
            p.setShader(new LinearGradient(0, 0, fw, 0, s.glow, s.bright, Shader.TileMode.CLAMP));
            cv.drawRoundRect(new RectF(0, 0, fw, bh), rad, rad, p);
            p.setShader(null);
        }
        return bmp;
    }
}
