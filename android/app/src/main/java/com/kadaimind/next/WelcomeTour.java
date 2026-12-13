package com.kadaimind.next;

import static com.kadaimind.next.Design.*;

import android.animation.ValueAnimator;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

final class WelcomeTour {
    private record Step(int image, String title, String description, String path) { }

    private static final Step[] STEPS = {
            new Step(R.drawable.shopkeeper, "tourWelcomeTitle", "tourWelcomeDescription", ""),
            new Step(R.drawable.tour_stock, "tourTodayTitle", "tourTodayDescription", "tourTodayPath"),
            new Step(R.drawable.tour_billing, "tourBillingTitle", "tourBillingDescription", "tourBillingPath"),
            new Step(R.drawable.tour_voice, "tourTalkTitle", "tourTalkDescription", "tourTalkPath")
    };

    private final MainActivity app;
    private final Design ui;
    private int position;
    private PhotoPager photo;
    private TextView progress;
    private TextView title;
    private TextView description;
    private TextView path;
    private TextView next;
    private TextView back;
    private TextView demo;
    private TextView setup;
    private TextView signIn;
    private final View[] marks = new View[STEPS.length];
    private Runnable explore;

    WelcomeTour(MainActivity app) {
        this.app = app;
        this.ui = app.ui;
    }

    int position() { return position; }

    void restore(int value) { position = Math.max(0, Math.min(STEPS.length - 1, value)); }

    boolean back() {
        if (position <= 0) return false;
        move(position - 1);
        return true;
    }

    void render(LinearLayout body, Runnable setupShop, Runnable exploreDemo, Runnable openShop) {
        explore = exploreDemo;
        LinearLayout brand = ui.row();
        app.icon(brand, 39);
        ui.space(brand, 9);
        ui.stretch(brand, ui.text("KadaiMind AI", 20, INK, 800));
        brand.addView(ui.pill(app.language.label + "  ▾", app::languageDialog));
        ui.fill(body, brand);
        ui.gap(body, 22);

        LinearLayout indicator = ui.row();
        progress = ui.text("", 13, FOREST, 700);
        ui.stretch(indicator, progress);
        for (int index = 0; index < marks.length; index++) {
            marks[index] = new View(app);
            marks[index].setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(ui.dp(18), ui.dp(4));
            if (index > 0) size.setMarginStart(ui.dp(4));
            indicator.addView(marks[index], size);
        }
        ui.fill(body, indicator);
        ui.gap(body, 10);

        photo = new PhotoPager();
        photo.setBackground(ui.shape(MINT, 21, 0));
        photo.setClipToOutline(true);
        int height = app.getResources().getConfiguration().screenHeightDp;
        int photoHeight = Math.max(140, Math.min(290, Math.round(height * .34f)));
        body.addView(photo, new LinearLayout.LayoutParams(MATCH, ui.dp(photoHeight)));
        ui.gap(body, 16);

        title = ui.text("", 32, INK, 800);
        title.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        ui.fill(body, title);
        ui.gap(body, 7);
        description = ui.text("", 16, MUTED, 470);
        ui.fill(body, description);
        path = ui.text("", 13, FOREST, 680);
        path.setBackground(ui.shape(MINT, 12, 0));
        ui.pad(path, 11, 8, 11, 8);
        LinearLayout.LayoutParams pathSize = new LinearLayout.LayoutParams(WRAP, WRAP);
        pathSize.topMargin = ui.dp(11);
        body.addView(path, pathSize);

        ui.gap(body, 18);
        LinearLayout actions = ui.row();
        back = ui.button(app.t("back"), PAPER, FOREST, LINE, () -> back());
        LinearLayout.LayoutParams backSize = new LinearLayout.LayoutParams(WRAP, WRAP);
        backSize.setMarginEnd(ui.dp(8));
        actions.addView(back, backSize);
        next = ui.button("", FOREST, WHITE, 0, () -> {
            if (position == STEPS.length - 1) explore.run();
            else move(position + 1);
        });
        ui.stretch(actions, next);
        ui.fill(body, actions);
        ui.gap(body, 6);
        demo = ui.button(app.t("tourExplore"), IVORY, FOREST, 0, explore);
        ui.fill(body, demo);
        setup = ui.button(app.t("setup"), PAPER, FOREST, LINE, setupShop);
        ui.fill(body, setup);
        signIn = ui.button(app.t(app.prefs.contains("shop_name") ? "open" : "signin"), IVORY, FOREST, 0, openShop);
        ui.fill(body, signIn);
        refresh();
        photo.present(position, false);
    }

    private void move(int target) {
        if (target < 0 || target >= STEPS.length || position == target) {
            photo.recenter();
            return;
        }
        position = target;
        photo.present(target, true);
        refresh();
    }

    private void refresh() {
        Step step = STEPS[position];
        boolean last = position == STEPS.length - 1;
        progress.setText(app.t("tourProgress", position + 1, STEPS.length));
        for (int index = 0; index < marks.length; index++) {
            marks[index].setBackground(ui.shape(index == position ? FOREST : LINE, 4, 0));
        }
        title.setText(app.t(step.title()));
        description.setText(app.t(step.description()));
        path.setVisibility(step.path().isEmpty() ? View.GONE : View.VISIBLE);
        if (!step.path().isEmpty()) path.setText(app.t(step.path()));
        back.setVisibility(position == 0 ? View.GONE : View.VISIBLE);
        next.setText(app.t(last ? "tourExplore" : "tourContinue"));
        demo.setVisibility(last ? View.GONE : View.VISIBLE);
        setup.setVisibility(last ? View.VISIBLE : View.GONE);
        signIn.setVisibility(last || app.prefs.contains("shop_name") ? View.VISIBLE : View.GONE);
    }

    private final class PhotoPager extends FrameLayout {
        private final ImageView covered;
        private final ImageView front;
        private final int slop;
        private int shown = -1;
        private int incoming = -1;
        private int transition = -1;
        private float downX;
        private float downY;
        private boolean horizontal;
        private boolean vertical;

        PhotoPager() {
            super(WelcomeTour.this.app);
            slop = ViewConfiguration.get(app).getScaledTouchSlop();
            covered = photo();
            front = photo();
            addView(covered, new LayoutParams(MATCH, MATCH));
            addView(front, new LayoutParams(MATCH, MATCH));
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            setFocusable(true);
        }

        private ImageView photo() {
            ImageView image = new ImageView(app);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            return image;
        }

        void present(int index, boolean animate) {
            if (transition != -1) settle(transition);
            if (shown == -1 || shown == index || !animate || getWidth() == 0 || !ValueAnimator.areAnimatorsEnabled()) {
                settle(index);
                return;
            }
            int side = Integer.compare(index, shown);
            putIncoming(index, side * getWidth() + front.getTranslationX());
            transition = index;
            front.animate().translationX(-side * getWidth()).setDuration(230)
                    .setInterpolator(new DecelerateInterpolator()).withEndAction(() -> settle(index)).start();
            covered.animate().translationX(0).setDuration(230).setInterpolator(new DecelerateInterpolator()).start();
        }

        private void putIncoming(int index, float at) {
            if (incoming != index) {
                covered.setImageResource(STEPS[index].image());
                incoming = index;
            }
            covered.setTranslationX(at);
            covered.setVisibility(View.VISIBLE);
        }

        private void settle(int index) {
            front.animate().withEndAction(null).cancel();
            covered.animate().cancel();
            front.setTranslationX(0);
            covered.setTranslationX(0);
            covered.setVisibility(View.INVISIBLE);
            front.setImageResource(STEPS[index].image());
            setContentDescription(app.t(STEPS[index].title()));
            shown = index;
            incoming = -1;
            transition = -1;
        }

        void recenter() {
            if (shown < 0) return;
            settle(transition == -1 ? shown : transition);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN -> {
                    if (transition != -1) settle(transition);
                    downX = event.getX();
                    downY = event.getY();
                    horizontal = vertical = false;
                    return true;
                }
                case MotionEvent.ACTION_MOVE -> {
                    float dx = event.getX() - downX;
                    float dy = event.getY() - downY;
                    if (!horizontal && Math.abs(dy) > slop && Math.abs(dy) > Math.abs(dx)) vertical = true;
                    if (!horizontal && !vertical && Math.abs(dx) > slop && Math.abs(dx) > 1.25f * Math.abs(dy)) {
                        horizontal = true;
                        getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    if (horizontal && ValueAnimator.areAnimatorsEnabled()) {
                        int direction = dx < 0 ? 1 : -1;
                        int target = shown + direction;
                        if (target >= 0 && target < STEPS.length && getWidth() > 0) {
                            float shift = Math.max(-getWidth(), Math.min(getWidth(), dx));
                            front.setTranslationX(shift);
                            putIncoming(target, shift + direction * getWidth());
                        } else recenter();
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP -> {
                    float dx = event.getX() - downX;
                    if (horizontal && Math.abs(dx) >= Math.max(ui.dp(36), getWidth() * .16f)) {
                        move(shown + (dx < 0 ? 1 : -1));
                    } else recenter();
                    return true;
                }
                case MotionEvent.ACTION_CANCEL -> {
                    recenter();
                    return true;
                }
                default -> { return true; }
            }
        }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setScrollable(true);
            if (position < STEPS.length - 1) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
            if (position > 0) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
        }

        @Override public boolean performAccessibilityAction(int action, android.os.Bundle arguments) {
            if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD && position < STEPS.length - 1) {
                move(position + 1);
                return true;
            }
            if (action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD && position > 0) {
                move(position - 1);
                return true;
            }
            return super.performAccessibilityAction(action, arguments);
        }
    }
}
