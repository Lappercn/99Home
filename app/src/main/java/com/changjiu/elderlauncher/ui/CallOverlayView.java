package com.changjiu.elderlauncher.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.changjiu.elderlauncher.model.FamilyContact;

public class CallOverlayView extends FrameLayout {

    public interface CallActionListener {
        void onExecuteDial(FamilyContact contact);
        void onCancelDial();
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable dialRunnable;
    private RippleAvatarView rippleAvatarView;
    private TextView badgeView;
    private TextView nameView;
    private TextView phoneView;
    private TextView statusView;
    private CallActionListener listener;

    public CallOverlayView(Context context) {
        super(context);
        setBackgroundColor(0xFA0F172A);
        setClickable(true);
        setFocusable(true);
        setElevation(UiKit.dp(context, 24));
        setVisibility(GONE);
        initViews(context);
    }

    private void initViews(Context ctx) {
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        int padH = UiKit.dp(ctx, 24);
        int padV = UiKit.dp(ctx, 44);
        root.setPadding(padH, padV, padH, padV);

        badgeView = new TextView(ctx);
        badgeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        badgeView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        badgeView.setTextColor(0xFF93C5FD);
        badgeView.setSingleLine(true);
        badgeView.setGravity(Gravity.CENTER);
        badgeView.setPadding(UiKit.dp(ctx, 20), UiKit.dp(ctx, 10), UiKit.dp(ctx, 20), UiKit.dp(ctx, 10));
        badgeView.setBackground(UiKit.cardDrawable(ctx, 0xFF1E293B, 24, 0xFF334155, 1f));
        root.addView(badgeView, new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));

        LinearLayout centerBox = new LinearLayout(ctx);
        centerBox.setOrientation(LinearLayout.VERTICAL);
        centerBox.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams centerLp = new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, 0, 1f);

        rippleAvatarView = new RippleAvatarView(ctx);
        int rippleBoxSize = UiKit.dp(ctx, 256);
        centerBox.addView(rippleAvatarView, new LinearLayout.LayoutParams(rippleBoxSize, rippleBoxSize));

        nameView = new TextView(ctx);
        nameView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 38);
        nameView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        nameView.setTextColor(Color.WHITE);
        nameView.setSingleLine(true);
        nameView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        nameLp.topMargin = UiKit.dp(ctx, 10);
        centerBox.addView(nameView, nameLp);

        phoneView = new TextView(ctx);
        phoneView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        phoneView.setTextColor(0xFF94A3B8);
        phoneView.setSingleLine(true);
        phoneView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams phLp = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        phLp.topMargin = UiKit.dp(ctx, 4);
        centerBox.addView(phoneView, phLp);

        statusView = new TextView(ctx);
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        statusView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        statusView.setTextColor(0xFF4ADE80);
        statusView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        stLp.topMargin = UiKit.dp(ctx, 14);
        centerBox.addView(statusView, stLp);

        root.addView(centerBox, centerLp);

        TextView cancelBtn = UiKit.pillButton(ctx, "取消拨打", 0xFFEF4444, Color.WHITE,
                22, 32, 24, 16, v -> cancelAndDismiss());
        root.addView(cancelBtn, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        addView(root, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    public void showAndAutoDial(FamilyContact contact, CallActionListener actionListener) {
        this.listener = actionListener;
        if (dialRunnable != null) {
            handler.removeCallbacks(dialRunnable);
        }

        badgeView.setText("语音播报 · 正在呼叫 " + contact.name);
        nameView.setText(contact.name);
        phoneView.setText(contact.phone);
        statusView.setText("正在自动为您接通...");
        statusView.setTextColor(0xFFFDE047);

        int avatarPx = UiKit.dp(getContext(), 164);
        Bitmap bmp = AvatarRenderer.createCircularAvatarBitmap(getContext(), contact, avatarPx, 4.5f);
        rippleAvatarView.bind(bmp, contact.ringColor);

        setVisibility(VISIBLE);
        rippleAvatarView.setScaleX(0.5f);
        rippleAvatarView.setScaleY(0.5f);
        rippleAvatarView.setAlpha(0f);
        rippleAvatarView.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(340)
                .setInterpolator(new OvershootInterpolator(1.2f))
                .start();
        rippleAvatarView.startRipples();

        dialRunnable = () -> {
            statusView.setText("已拨出电话");
            statusView.setTextColor(0xFF4ADE80);
            if (listener != null) {
                listener.onExecuteDial(contact);
            }
            handler.postDelayed(this::dismissQuietly, 850);
        };
        handler.postDelayed(dialRunnable, 1200);
    }

    public void cancelAndDismiss() {
        if (dialRunnable != null) {
            handler.removeCallbacks(dialRunnable);
            dialRunnable = null;
        }
        rippleAvatarView.stopRipples();
        setVisibility(GONE);
        if (listener != null) {
            listener.onCancelDial();
        }
    }

    public void dismissQuietly() {
        if (dialRunnable != null) {
            handler.removeCallbacks(dialRunnable);
            dialRunnable = null;
        }
        rippleAvatarView.stopRipples();
        setVisibility(GONE);
    }

    private static class RippleAvatarView extends View {
        private Bitmap avatarBitmap;
        private int ringColor = 0xFF4ADE80;
        private float progress = 0f;
        private ValueAnimator animator;
        private final Paint ripplePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        RippleAvatarView(Context context) {
            super(context);
            ripplePaint.setStyle(Paint.Style.STROKE);
            ripplePaint.setStrokeWidth(UiKit.dp(context, 3.5f));
        }

        void bind(Bitmap bmp, int color) {
            this.avatarBitmap = bmp;
            this.ringColor = color;
            invalidate();
        }

        void startRipples() {
            stopRipples();
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(1300);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.addUpdateListener(a -> {
                progress = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        }

        void stopRipples() {
            if (animator != null) {
                animator.cancel();
                animator = null;
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            if (avatarBitmap == null) return;

            float baseR = avatarBitmap.getWidth() / 2f;
            float maxExtra = Math.min(cx, cy) - baseR - 6f;

            drawSingleRipple(canvas, cx, cy, baseR, maxExtra, progress);
            drawSingleRipple(canvas, cx, cy, baseR, maxExtra, (progress + 0.5f) % 1.0f);
            canvas.drawBitmap(avatarBitmap, cx - baseR, cy - baseR, bmpPaint);
        }

        private void drawSingleRipple(Canvas canvas, float cx, float cy, float baseR, float maxExtra, float p) {
            int alpha = (int) ((1f - p) * 200);
            int rgb = ringColor & 0x00FFFFFF;
            ripplePaint.setColor((alpha << 24) | rgb);
            canvas.drawCircle(cx, cy, baseR + maxExtra * p, ripplePaint);
        }
    }
}
