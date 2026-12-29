package com.changjiu.elderlauncher.ui;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

public class SosOverlayView extends FrameLayout {

    public interface SosActionListener {
        void onCountdownTick(int secondsLeft);
        void onExecuteSos();
        void onCancelSos();
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private ValueAnimator bgAnimator;
    private Runnable countdownTask;
    private int secondsRemaining = 3;

    private TextView titleView;
    private TextView bigCountView;
    private TextView detailLogView;
    private SosActionListener listener;

    public SosOverlayView(Context context) {
        super(context);
        setBackgroundColor(0xFFB91C1C);
        setClickable(true);
        setFocusable(true);
        setElevation(UiKit.dp(context, 26));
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

        UiKit.VectorIconBadge sosBadge = new UiKit.VectorIconBadge(
                ctx, UiKit.VectorIconBadge.ICON_SOS, 0x33FFFFFF, 0x22FFFFFF);
        int iconSize = UiKit.dp(ctx, 64);
        root.addView(sosBadge, new LinearLayout.LayoutParams(iconSize, iconSize));

        titleView = new TextView(ctx);
        titleView.setText("SOS 紧急求救");
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleView.setTextColor(Color.WHITE);
        titleView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        tLp.topMargin = UiKit.dp(ctx, 14);
        root.addView(titleView, tLp);

        bigCountView = new TextView(ctx);
        bigCountView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 72);
        bigCountView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        bigCountView.setTextColor(0xFFFDE047);
        bigCountView.setGravity(Gravity.CENTER);
        root.addView(bigCountView, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, 0, 1f));

        detailLogView = new TextView(ctx);
        detailLogView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        detailLogView.setTextColor(Color.WHITE);
        detailLogView.setLineSpacing(UiKit.dp(ctx, 5), 1f);
        int boxPad = UiKit.dp(ctx, 18);
        detailLogView.setPadding(boxPad, boxPad, boxPad, boxPad);
        detailLogView.setBackground(UiKit.cardDrawable(ctx, 0x44000000, 20, 0x44FFFFFF, 1f));
        LinearLayout.LayoutParams logLp = new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        logLp.bottomMargin = UiKit.dp(ctx, 24);
        root.addView(detailLogView, logLp);

        TextView cancelBtn = UiKit.pillButton(ctx, "我没事 · 取消求救", Color.WHITE, 0xFF991B1B,
                22, 32, 24, 16, v -> cancelSos());
        root.addView(cancelBtn, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        addView(root, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    public void startSosFlow(SosActionListener sosListener) {
        this.listener = sosListener;
        stopTimers();
        secondsRemaining = 3;
        setVisibility(VISIBLE);
        startFlashingBackground();

        titleView.setText("即将发起紧急求救");
        detailLogView.setText("1. 自动向紧急联系人发送当前位置短信\n2. 自动调至最大音量并呼叫第一联系人\n3. 若误碰屏幕，点下方白色按钮即可取消");
        updateTickUi();

        countdownTask = new Runnable() {
            @Override
            public void run() {
                secondsRemaining--;
                if (secondsRemaining > 0) {
                    updateTickUi();
                    handler.postDelayed(this, 1000);
                } else {
                    bigCountView.setText("呼救中");
                    bigCountView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 48);
                    titleView.setText("正在发送定位并呼叫家人");
                    if (listener != null) {
                        listener.onExecuteSos();
                    }
                }
            }
        };
        handler.postDelayed(countdownTask, 1000);
    }

    private void updateTickUi() {
        bigCountView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 72);
        bigCountView.setText(secondsRemaining + " 秒");
        if (listener != null) {
            listener.onCountdownTick(secondsRemaining);
        }
    }

    public void updateProgressStatus(String statusLines) {
        detailLogView.setText(statusLines);
    }

    public void cancelSos() {
        stopTimers();
        setVisibility(GONE);
        if (listener != null) {
            listener.onCancelSos();
        }
    }

    public void dismissAfterCall() {
        stopTimers();
        setVisibility(GONE);
    }

    private void startFlashingBackground() {
        bgAnimator = ValueAnimator.ofObject(new ArgbEvaluator(), 0xFF991B1B, 0xFFDC2626);
        bgAnimator.setDuration(800);
        bgAnimator.setRepeatMode(ValueAnimator.REVERSE);
        bgAnimator.setRepeatCount(ValueAnimator.INFINITE);
        bgAnimator.addUpdateListener(a -> setBackgroundColor((int) a.getAnimatedValue()));
        bgAnimator.start();
    }

    private void stopTimers() {
        if (countdownTask != null) {
            handler.removeCallbacks(countdownTask);
            countdownTask = null;
        }
        if (bgAnimator != null) {
            bgAnimator.cancel();
            bgAnimator = null;
        }
    }
}
