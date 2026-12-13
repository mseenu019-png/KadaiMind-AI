package com.kadaimind.next;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.SparseArray;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Design {
    static final int IVORY = 0xfff7f6ef;
    static final int PAPER = 0xfffffff9;
    static final int WHITE = 0xffffffff;
    static final int FOREST = 0xff0d3b30;
    static final int INK = 0xff122e25;
    static final int MINT = 0xffd9efe4;
    static final int MUTED = 0xff485b50;
    static final int LINE = 0xffd8dfd6;
    static final int AMBER = 0xfff6d99e;
    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    private final Context context;
    private final SparseArray<Typeface> fonts = new SparseArray<>();

    Design(Context context) { this.context = context; }

    int dp(float dp) { return Math.round(dp * context.getResources().getDisplayMetrics().density); }

    TextView text(CharSequence content, float sp, int color, int weight) {
        TextView view = new TextView(context);
        view.setText(content);
        view.setTextSize(sp);
        view.setTextColor(color);
        Typeface face = fonts.get(weight);
        if (face == null) {
            face = new Typeface.Builder(context.getAssets(), "Manrope.ttf")
                    .setFallback("sans-serif").setWeight(weight)
                    .setFontVariationSettings("'wght' " + weight).build();
            if (face == null) face = Typeface.create(Typeface.DEFAULT, weight >= 650 ? Typeface.BOLD : Typeface.NORMAL);
            fonts.put(weight, face);
        }
        view.setTypeface(face);
        view.setIncludeFontPadding(false);
        view.setLineSpacing(dp(2), 1);
        return view;
    }

    LinearLayout column() {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    LinearLayout row() {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    void pad(View view, int left, int top, int right, int bottom) {
        view.setPadding(dp(left), dp(top), dp(right), dp(bottom));
    }

    void gap(LinearLayout view, int dp) {
        view.addView(new View(context), new LinearLayout.LayoutParams(1, dp(dp)));
    }

    void space(LinearLayout view, int dp) {
        view.addView(new View(context), new LinearLayout.LayoutParams(dp(dp), 1));
    }

    void fill(LinearLayout parent, View child) { parent.addView(child, new LinearLayout.LayoutParams(MATCH, WRAP)); }

    void stretch(LinearLayout row, View item) { row.addView(item, new LinearLayout.LayoutParams(0, WRAP, 1)); }

    GradientDrawable shape(int fill, float radius, int stroke) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radius));
        if (stroke != 0) shape.setStroke(dp(1), stroke);
        return shape;
    }

    GradientDrawable counterSurface() {
        GradientDrawable surface = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{FOREST, 0xff184f3e});
        surface.setCornerRadius(dp(24));
        return surface;
    }

    void action(View view, int fill, int radius, int stroke, Runnable click) {
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x25489675), shape(fill, radius, stroke),
                shape(WHITE, radius, 0)));
        view.setFocusable(true);
        view.setOnClickListener(v -> click.run());
        view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName("android.widget.Button");
            }
        });
    }

    TextView button(String label, int fill, int ink, int stroke, Runnable click) {
        TextView button = text(label, 15, ink, 700);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(dp(48));
        pad(button, 14, 9, 14, 9);
        action(button, fill, 15, stroke, click);
        return button;
    }

    TextView pill(String label, Runnable click) {
        TextView pill = text(label, 13, FOREST, 650);
        pill.setGravity(Gravity.CENTER);
        pill.setMinHeight(dp(42));
        pad(pill, 12, 4, 12, 4);
        action(pill, MINT, 20, 0, click);
        return pill;
    }

    View icon(String name, int color) { return new Glyph(context, name, color); }

    void iconTo(LinearLayout row, String name, int color, int size) {
        row.addView(icon(name, color), new LinearLayout.LayoutParams(dp(size), dp(size)));
    }

    static final class Glyph extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String name;
        private final int color;

        Glyph(Context context, String name, int color) {
            super(context);
            this.name = name;
            this.color = color;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.save();
            float size = Math.min(getWidth(), getHeight());
            canvas.translate((getWidth() - size) / 2f, (getHeight() - size) / 2f);
            canvas.scale(size / 24f, size / 24f);
            p.setColor(color);
            p.setStrokeWidth(1.65f);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setStyle(Paint.Style.STROKE);
            switch (name) {
                case "mic" -> {
                    canvas.drawRoundRect(9, 2.5f, 15, 14.1f, 3, 3, p);
                    canvas.drawArc(5.5f, 7.6f, 18.5f, 18.5f, 0, 180, false, p);
                    line(canvas, 12, 18.5f, 12, 22);
                    line(canvas, 9, 22, 15, 22);
                }
                case "stop" -> canvas.drawRoundRect(6, 6, 18, 18, 2, 2, p);
                case "shop" -> {
                    path(canvas, 3, 11, 3, 21, 21, 21, 21, 11);
                    path(canvas, 2, 10, 4, 4, 20, 4, 22, 10, 20, 13, 16, 13, 12, 10, 8, 13, 4, 13, 2, 10);
                    path(canvas, 9, 21, 9, 16, 15, 16, 15, 21);
                }
                case "today" -> {
                    canvas.drawRoundRect(3, 5, 21, 21, 3, 3, p);
                    line(canvas, 3, 10, 21, 10);
                    line(canvas, 8, 3, 8, 7);
                    line(canvas, 16, 3, 16, 7);
                }
                case "talk" -> path(canvas, 4, 4, 20, 4, 22, 7, 22, 15, 19, 18, 10, 18, 5, 22, 5, 18, 2, 15, 2, 7, 4, 4);
                case "box" -> {
                    path(canvas, 3, 7, 12, 2.5f, 21, 7, 21, 17, 12, 22, 3, 17, 3, 7, 12, 12, 21, 7);
                    line(canvas, 12, 12, 12, 22);
                    line(canvas, 8, 4.5f, 16.5f, 9.5f);
                }
                case "chart" -> {
                    line(canvas, 5, 20, 5, 13);
                    line(canvas, 12, 20, 12, 8);
                    line(canvas, 19, 20, 19, 3);
                }
                case "people" -> {
                    canvas.drawCircle(9, 7, 3, p);
                    canvas.drawCircle(17.5f, 8, 2.4f, p);
                    canvas.drawArc(2, 13, 16, 24, 180, 180, false, p);
                    canvas.drawArc(14, 13, 23, 23, 270, 90, false, p);
                }
                case "truck" -> {
                    canvas.drawRoundRect(2, 5, 14, 17, 1.5f, 1.5f, p);
                    path(canvas, 14, 9, 18, 9, 22, 13, 22, 17, 14, 17);
                    canvas.drawCircle(7, 18, 2, p);
                    canvas.drawCircle(18, 18, 2, p);
                }
                case "settings" -> {
                    canvas.drawCircle(12, 12, 3, p);
                    path(canvas, 9, 3, 15, 3, 16, 6, 19, 6, 22, 11, 20, 13, 20, 16, 17, 20, 14, 19, 12, 21,
                            8, 20, 7, 17, 4, 17, 2, 12, 5, 10, 5, 7, 8, 6, 9, 3);
                }
                case "arrow" -> path(canvas, 9, 6, 15, 12, 9, 18);
                case "back" -> {
                    path(canvas, 11, 5, 4, 12, 11, 19);
                    line(canvas, 4, 12, 21, 12);
                }
                case "send" -> {
                    path(canvas, 2, 3, 22, 12, 2, 21, 6, 12, 2, 3);
                    line(canvas, 6, 12, 22, 12);
                }
                case "speaker" -> {
                    path(canvas, 3, 9, 7, 9, 12, 5, 12, 19, 7, 15, 3, 15, 3, 9);
                    canvas.drawArc(9, 7, 20, 17, -59, 118, false, p);
                    canvas.drawArc(7, 3, 24, 21, -58, 116, false, p);
                }
                case "milk" -> {
                    path(canvas, 7, 3, 16, 3, 16, 7, 20, 11, 20, 22, 4, 22, 4, 11, 7, 7, 7, 3);
                    path(canvas, 7, 7, 16, 7, 12, 11, 12, 22);
                    line(canvas, 4, 11, 20, 11);
                }
                default -> path(canvas, 4, 12, 10, 18, 20, 5);
            }
            canvas.restore();
        }

        private void line(Canvas canvas, float x1, float y1, float x2, float y2) {
            canvas.drawLine(x1, y1, x2, y2, p);
        }

        private void path(Canvas canvas, float... points) {
            Path path = new Path();
            path.moveTo(points[0], points[1]);
            for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
            canvas.drawPath(path, p);
        }
    }
}
