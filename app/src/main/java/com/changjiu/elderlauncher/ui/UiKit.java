package com.changjiu.elderlauncher.ui;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ScrollView;

/**
 * 统一 OriginOS 风格现代 UI 组件库：
 * 彻底替代原生丑陋的 Button / Switch / AlertDialog / Emoji，
 * 提供矢量超椭圆图标、顺滑胶囊开关、按压回弹卡片、现代圆角弹窗。
 */
public class UiKit {

    public static final int BG_PAGE = 0xFFF2F4F8;
    public static final int BG_CARD = 0xFFFFFFFF;
    public static final int BG_SUBCARD = 0xFFF8FAFC;
    public static final int TEXT_PRIMARY = 0xFF0F172A;
    public static final int TEXT_SECONDARY = 0xFF64748B;
    public static final int BORDER_LIGHT = 0xFFE2E8F0;
    public static final int ACCENT_BLUE = 0xFF2563EB;
    public static final int ACCENT_GREEN = 0xFF16A34A;
    public static final int ACCENT_RED = 0xFFEF4444;

    public static int dp(Context ctx, float v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, ctx.getResources().getDisplayMetrics()));
    }

    public static GradientDrawable cardDrawable(Context ctx, int fillColor, float radiusDp, int strokeColor, float strokeDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setColor(fillColor);
        gd.setCornerRadius(dp(ctx, radiusDp));
        if (strokeDp > 0f) {
            gd.setStroke(Math.max(1, dp(ctx, strokeDp)), strokeColor);
        }
        return gd;
    }

    public static RippleDrawable clickableCard(Context ctx, int fillColor, float radiusDp, int strokeColor, float strokeDp) {
        GradientDrawable content = cardDrawable(ctx, fillColor, radiusDp, strokeColor, strokeDp);
        GradientDrawable mask = cardDrawable(ctx, Color.WHITE, radiusDp, 0, 0);
        return new RippleDrawable(ColorStateList.valueOf(0x180F172A), content, mask);
    }

    /**
     * 赋予卡片与按钮类似 OriginOS 桌面的轻盈按压缩放回弹手感
     */
    public static void attachPressBounce(View view) {
        view.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(100).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
                    break;
            }
            return false;
        });
    }

    /**
     * 按钮允许跟随系统字号自然换行，同时保证点击高度。
     */
    public static TextView pillButton(Context ctx, String text, int bgColor, int textColor, float textSp, float radiusDp, int padHDp, int padVDp, View.OnClickListener onClick) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setTextColor(textColor);
        tv.setMinHeight(dp(ctx, 48));
        tv.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_BALANCED);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(ctx, padHDp), dp(ctx, padVDp), dp(ctx, padHDp), dp(ctx, padVDp));
        tv.setBackground(clickableCard(ctx, bgColor, radiusDp, 0, 0));
        attachPressBounce(tv);
        if (onClick != null) {
            tv.setOnClickListener(onClick);
        }
        return tv;
    }

    /**
     * 现代圆角输入框（无原生下划线，柔和浅灰底色）
     */
    public static EditText styledEditText(Context ctx, String hint, String initialValue, int inputType) {
        EditText et = new EditText(ctx);
        et.setHint(hint);
        et.setHintTextColor(0xFF94A3B8);
        et.setTextColor(TEXT_PRIMARY);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        et.setInputType(inputType);
        et.setSingleLine(true);
        int padH = dp(ctx, 14);
        int padV = dp(ctx, 13);
        et.setPadding(padH, padV, padH, padV);
        et.setBackground(cardDrawable(ctx, 0xFFF1F5F9, 14, 0xFFCBD5E1, 1f));
        if (initialValue != null) {
            et.setText(initialValue);
            et.setSelection(initialValue.length());
        }
        return et;
    }

    /**
     * OriginOS 风格现代圆角模态卡片弹窗
     */
    public static Dialog showCustomDialog(Activity activity, String title, String subtitle, View customBody,
                                          String positiveText, Runnable onPositive,
                                          String negativeText, Runnable onNegative) {
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(activity, 16);
        card.setPadding(pad, pad, pad, dp(activity, 18));
        card.setBackground(cardDrawable(activity, BG_CARD, 26, 0, 0));
        card.setElevation(dp(activity, 12));

        TextView titleTv = new TextView(activity);
        titleTv.setText(title);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleTv.setTextColor(TEXT_PRIMARY);
        card.addView(titleTv);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView subTv = new TextView(activity);
            subTv.setText(subtitle);
            subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            subTv.setTextColor(TEXT_SECONDARY);
            subTv.setLineSpacing(dp(activity, 4), 1f);
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sLp.topMargin = dp(activity, 8);
            card.addView(subTv, sLp);
        }

        if (customBody != null) {
            LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bodyLp.topMargin = dp(activity, 14);
            card.addView(customBody, bodyLp);
        }

        LinearLayout btnRow = new LinearLayout(activity);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(activity, 20);

        if (negativeText != null) {
            TextView negBtn = pillButton(activity, negativeText, 0xFFF1F5F9, 0xFF475569, 16, 14, 14, 12, v -> {
                dialog.dismiss();
                if (onNegative != null) onNegative.run();
            });
            LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (positiveText != null) nLp.rightMargin = dp(activity, 10);
            btnRow.addView(negBtn, nLp);
        }

        if (positiveText != null) {
            TextView posBtn = pillButton(activity, positiveText, ACCENT_BLUE, Color.WHITE, 16, 14, 14, 12, v -> {
                dialog.dismiss();
                if (onPositive != null) onPositive.run();
            });
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            btnRow.addView(posBtn, pLp);
        }

        card.addView(btnRow, rowLp);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(card, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dialog.setContentView(scroll);

        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int screenW = activity.getResources().getDisplayMetrics().widthPixels;
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            w.setLayout(Math.min(screenW - dp(activity, 24), dp(activity, 520)),
                    WindowManager.LayoutParams.WRAP_CONTENT);
        }
        dialog.show();
        return dialog;
    }

    /**
     * 自定义 iOS / OriginOS 风格胶囊滑动开关（彻底解决原生 Switch 在不同 ROM 主题下看不清或变形的问题）
     */
    public static class PillToggleView extends View {
        public interface OnToggleListener {
            void onChanged(boolean isChecked);
        }

        private boolean checked;
        private float animPos; // 0f..1f
        private ValueAnimator animator;
        private OnToggleListener listener;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF trackRect = new RectF();

        public PillToggleView(Context context, boolean initialChecked, OnToggleListener onToggle) {
            super(context);
            this.checked = initialChecked;
            this.animPos = initialChecked ? 1f : 0f;
            this.listener = onToggle;
            setClickable(true);
            setOnClickListener(v -> setChecked(!checked, true));
        }

        public boolean isChecked() {
            return checked;
        }

        public void setChecked(boolean newChecked, boolean notify) {
            if (this.checked == newChecked) return;
            this.checked = newChecked;
            if (animator != null) animator.cancel();
            animator = ValueAnimator.ofFloat(animPos, checked ? 1f : 0f);
            animator.setDuration(180);
            animator.addUpdateListener(a -> {
                animPos = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
            if (notify && listener != null) {
                listener.onChanged(checked);
            }
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            setMeasuredDimension(dp(getContext(), 50), dp(getContext(), 28));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            trackRect.set(0, 0, w, h);

            int offColor = 0xFFCBD5E1;
            int onColor = 0xFF22C55E;
            paint.setColor(blendColor(offColor, onColor, animPos));
            canvas.drawRoundRect(trackRect, h / 2f, h / 2f, paint);

            float pad = dp(getContext(), 3);
            float thumbR = (h - pad * 2f) / 2f;
            float startCx = pad + thumbR;
            float endCx = w - pad - thumbR;
            float cx = startCx + (endCx - startCx) * animPos;

            paint.setColor(0x22000000);
            canvas.drawCircle(cx, h / 2f + 1.5f, thumbR, paint);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(cx, h / 2f, thumbR, paint);
        }

        private int blendColor(int c1, int c2, float ratio) {
            int r = (int) (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * ratio);
            int g = (int) (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * ratio);
            int b = (int) (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * ratio);
            return Color.rgb(r, g, b);
        }
    }

    /**
     * OriginOS 风格渐变超椭圆矢量图标组件（彻底告别廉价 Emoji 图标）
     */
    public static class VectorIconBadge extends View {
        public static final int ICON_PHONE = 1;
        public static final int ICON_WECHAT = 2;
        public static final int ICON_SMS = 3;
        public static final int ICON_TORCH_OFF = 4;
        public static final int ICON_TORCH_ON = 5;
        public static final int ICON_CAMERA = 6;
        public static final int ICON_GALLERY = 7;
        public static final int ICON_SOS = 8;

        private int iconType;
        private int colorTop;
        private int colorBottom;
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        public VectorIconBadge(Context context, int iconType, int colorTop, int colorBottom) {
            super(context);
            this.iconType = iconType;
            this.colorTop = colorTop;
            this.colorBottom = colorBottom;
            fgPaint.setColor(Color.WHITE);
            fgPaint.setStrokeCap(Paint.Cap.ROUND);
            fgPaint.setStrokeJoin(Paint.Join.ROUND);
        }

        public void updateAppearance(int newIconType, int newColorTop, int newColorBottom) {
            this.iconType = newIconType;
            this.colorTop = newColorTop;
            this.colorBottom = newColorBottom;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            rect.set(0, 0, w, h);

            bgPaint.setShader(new LinearGradient(0, 0, 0, h, colorTop, colorBottom, Shader.TileMode.CLAMP));
            float radius = w * 0.28f; // OriginOS 经典圆润超椭圆比例
            canvas.drawRoundRect(rect, radius, radius, bgPaint);

            float sw = Math.max(3.5f, w * 0.072f);
            fgPaint.setStrokeWidth(sw);

            switch (iconType) {
                case ICON_PHONE:
                    drawPhone(canvas, w, h);
                    break;
                case ICON_WECHAT:
                    drawWeChat(canvas, w, h);
                    break;
                case ICON_SMS:
                    drawSms(canvas, w, h);
                    break;
                case ICON_TORCH_OFF:
                case ICON_TORCH_ON:
                    drawTorch(canvas, w, h, iconType == ICON_TORCH_ON);
                    break;
                case ICON_CAMERA:
                    drawCamera(canvas, w, h);
                    break;
                case ICON_GALLERY:
                    drawGallery(canvas, w, h);
                    break;
                case ICON_SOS:
                    drawSosCross(canvas, w, h);
                    break;
            }
        }

        private void drawPhone(Canvas c, float w, float h) {
            fgPaint.setStyle(Paint.Style.STROKE);
            Path p = new Path();
            p.moveTo(w * 0.30f, h * 0.26f);
            p.lineTo(w * 0.39f, h * 0.26f);
            p.lineTo(w * 0.44f, h * 0.39f);
            p.lineTo(w * 0.37f, h * 0.45f);
            p.quadTo(w * 0.44f, h * 0.57f, w * 0.55f, h * 0.63f);
            p.lineTo(w * 0.61f, h * 0.56f);
            p.lineTo(w * 0.74f, h * 0.61f);
            p.lineTo(w * 0.74f, h * 0.71f);
            p.quadTo(w * 0.65f, h * 0.78f, w * 0.49f, h * 0.70f);
            p.quadTo(w * 0.30f, h * 0.58f, w * 0.25f, h * 0.38f);
            p.quadTo(w * 0.24f, h * 0.29f, w * 0.30f, h * 0.26f);
            c.drawPath(p, fgPaint);
        }

        private void drawWeChat(Canvas c, float w, float h) {
            fgPaint.setStyle(Paint.Style.FILL);
            fgPaint.setColor(0xEEFFFFFF);
            RectF b1 = new RectF(w * 0.20f, h * 0.24f, w * 0.66f, h * 0.60f);
            c.drawOval(b1, fgPaint);

            fgPaint.setColor(Color.WHITE);
            RectF b2 = new RectF(w * 0.40f, h * 0.41f, w * 0.81f, h * 0.73f);
            c.drawOval(b2, fgPaint);

            Paint eye = new Paint(Paint.ANTI_ALIAS_FLAG);
            eye.setColor(colorBottom);
            c.drawCircle(w * 0.36f, h * 0.40f, w * 0.035f, eye);
            c.drawCircle(w * 0.50f, h * 0.40f, w * 0.035f, eye);
            c.drawCircle(w * 0.54f, h * 0.56f, w * 0.032f, eye);
            c.drawCircle(w * 0.67f, h * 0.56f, w * 0.032f, eye);
        }

        private void drawSms(Canvas c, float w, float h) {
            fgPaint.setStyle(Paint.Style.STROKE);
            fgPaint.setColor(Color.WHITE);
            RectF env = new RectF(w * 0.22f, h * 0.29f, w * 0.78f, h * 0.71f);
            c.drawRoundRect(env, w * 0.08f, w * 0.08f, fgPaint);
            Path flap = new Path();
            flap.moveTo(w * 0.25f, h * 0.33f);
            flap.lineTo(w * 0.50f, h * 0.53f);
            flap.lineTo(w * 0.75f, h * 0.33f);
            c.drawPath(flap, fgPaint);
        }

        private void drawTorch(Canvas c, float w, float h, boolean on) {
            fgPaint.setStyle(Paint.Style.STROKE);
            fgPaint.setColor(on ? 0xFF0F172A : Color.WHITE);
            RectF head = new RectF(w * 0.33f, h * 0.30f, w * 0.67f, h * 0.43f);
            c.drawRoundRect(head, w * 0.05f, w * 0.05f, fgPaint);
            RectF body = new RectF(w * 0.40f, h * 0.43f, w * 0.60f, h * 0.76f);
            c.drawRoundRect(body, w * 0.06f, w * 0.06f, fgPaint);
            if (on) {
                c.drawLine(w * 0.50f, h * 0.14f, w * 0.50f, h * 0.23f, fgPaint);
                c.drawLine(w * 0.30f, h * 0.18f, w * 0.36f, h * 0.25f, fgPaint);
                c.drawLine(w * 0.70f, h * 0.18f, w * 0.64f, h * 0.25f, fgPaint);
            }
        }

        private void drawCamera(Canvas c, float w, float h) {
            fgPaint.setStyle(Paint.Style.STROKE);
            fgPaint.setColor(Color.WHITE);
            RectF body = new RectF(w * 0.21f, h * 0.33f, w * 0.79f, h * 0.73f);
            c.drawRoundRect(body, w * 0.09f, w * 0.09f, fgPaint);
            c.drawLine(w * 0.38f, h * 0.25f, w * 0.62f, h * 0.25f, fgPaint);
            c.drawCircle(w * 0.50f, h * 0.53f, w * 0.13f, fgPaint);
        }

        private void drawGallery(Canvas c, float w, float h) {
            fgPaint.setStyle(Paint.Style.STROKE);
            fgPaint.setColor(Color.WHITE);
            RectF frame = new RectF(w * 0.22f, h * 0.25f, w * 0.78f, h * 0.75f);
            c.drawRoundRect(frame, w * 0.09f, w * 0.09f, fgPaint);
            Path mt = new Path();
            mt.moveTo(w * 0.26f, h * 0.68f);
            mt.lineTo(w * 0.44f, h * 0.48f);
            mt.lineTo(w * 0.57f, h * 0.61f);
            mt.lineTo(w * 0.66f, h * 0.52f);
            mt.lineTo(w * 0.75f, h * 0.68f);
            c.drawPath(mt, fgPaint);
            fgPaint.setStyle(Paint.Style.FILL);
            c.drawCircle(w * 0.62f, h * 0.38f, w * 0.055f, fgPaint);
        }

        private void drawSosCross(Canvas c, float w, float h) {
            fgPaint.setStyle(Paint.Style.STROKE);
            fgPaint.setColor(Color.WHITE);
            fgPaint.setStrokeWidth(Math.max(4.5f, w * 0.13f));
            c.drawLine(w * 0.27f, h * 0.50f, w * 0.73f, h * 0.50f, fgPaint);
            c.drawLine(w * 0.50f, h * 0.27f, w * 0.50f, h * 0.73f, fgPaint);
        }
    }
}
