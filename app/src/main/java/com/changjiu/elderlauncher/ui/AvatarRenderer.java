package com.changjiu.elderlauncher.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.util.TypedValue;

import com.changjiu.elderlauncher.data.LauncherPrefs;
import com.changjiu.elderlauncher.model.FamilyContact;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

public class AvatarRenderer {

    // 柔和高级渐变色板（无照片时的现代通讯录海报底色，彻底告别简陋卡通小人）
    private static final int[][] POSTER_GRADIENTS = {
            {0xFF3B82F6, 0xFF1D4ED8}, // 沉稳海蓝
            {0xFFEC4899, 0xFFBE185D}, // 柔和玫瑰
            {0xFF10B981, 0xFF047857}, // 翡翠森绿
            {0xFFF59E0B, 0xFFB45309}, // 暖阳琥珀
            {0xFF8B5CF6, 0xFF5B21B6}, // 优雅暮紫
            {0xFF06B6D4, 0xFF0E7490}  // 晴空青蓝
    };

    public static int dp(Context ctx, float dpVal) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dpVal, ctx.getResources().getDisplayMetrics()));
    }

    public static GradientDrawable roundedBox(int fillColor, float radiusDp, int strokeColor, int strokeWidthPx, Context ctx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setColor(fillColor);
        gd.setCornerRadius(dp(ctx, radiusDp));
        if (strokeWidthPx > 0) {
            gd.setStroke(strokeWidthPx, strokeColor);
        }
        return gd;
    }

    /**
     * 保存高清人像照片（保留原始竖版构图，最长边最高达 1080px，确保大卡片撑开时依然纤毫毕现）
     */
    public static String saveCroppedAvatarFromUri(Context ctx, Uri uri, String contactId) {
        try {
            InputStream in1 = ctx.getContentResolver().openInputStream(uri);
            if (in1 == null) return null;
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(in1, null, bounds);
            in1.close();

            int sample = 1;
            int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
            while (maxDim / sample > 1280) {
                sample *= 2;
            }

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            InputStream in2 = ctx.getContentResolver().openInputStream(uri);
            if (in2 == null) return null;
            Bitmap raw = BitmapFactory.decodeStream(in2, null, opts);
            in2.close();
            if (raw == null) return null;

            int w = raw.getWidth();
            int h = raw.getHeight();
            Bitmap finalBmp = raw;
            int targetMax = 1000;
            if (Math.max(w, h) > targetMax) {
                float ratio = targetMax / (float) Math.max(w, h);
                int nw = Math.max(1, Math.round(w * ratio));
                int nh = Math.max(1, Math.round(h * ratio));
                finalBmp = Bitmap.createScaledBitmap(raw, nw, nh, true);
                if (finalBmp != raw) raw.recycle();
            }

            Context storageCtx = LauncherPrefs.safeStorageContext(ctx);
            File dir = new File(storageCtx.getFilesDir(), "avatars");
            if (!dir.exists()) dir.mkdirs();
            File outFile = new File(dir, "avatar_" + contactId + "_" + System.currentTimeMillis() + ".jpg");
            FileOutputStream fos = new FileOutputStream(outFile);
            finalBmp.compress(Bitmap.CompressFormat.JPEG, 92, fos);
            fos.flush();
            fos.close();
            finalBmp.recycle();
            return outFile.getAbsolutePath();
        } catch (Exception e) {
            return null;
        }
    }

    public static Bitmap loadRawPhoto(FamilyContact contact) {
        if (contact == null || contact.avatarPath == null || contact.avatarPath.isEmpty()) {
            return null;
        }
        File f = new File(contact.avatarPath);
        if (!f.exists()) return null;
        try {
            return BitmapFactory.decodeFile(f.getAbsolutePath());
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 生成铺满整张圆角大卡片的高清人像海报 Bitmap（人像偏上对齐裁剪，绝不切头顶，底部带柔和暗角衬托白色大字）
     */
    public static Bitmap createFullCardPortraitBitmap(Context ctx, FamilyContact contact, int widthPx, int heightPx, float cornerDp) {
        if (widthPx <= 0 || heightPx <= 0) return null;
        Bitmap out = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);

        float radiusPx = dp(ctx, cornerDp);
        Path clip = new Path();
        clip.addRoundRect(new RectF(0, 0, widthPx, heightPx), radiusPx, radiusPx, Path.Direction.CW);
        canvas.clipPath(clip);

        Bitmap photo = loadRawPhoto(contact);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

        if (photo != null) {
            float scale = Math.max((float) widthPx / photo.getWidth(), (float) heightPx / photo.getHeight());
            float scaledW = photo.getWidth() * scale;
            float scaledH = photo.getHeight() * scale;
            float dx = (widthPx - scaledW) * 0.5f;
            // 竖向采用 0.22 偏上对齐，优先完整保留人脸与头部
            float dy = (heightPx - scaledH) * 0.22f;

            Matrix m = new Matrix();
            m.postScale(scale, scale);
            m.postTranslate(dx, dy);
            canvas.drawBitmap(photo, m, paint);
            photo.recycle();
        } else {
            drawModernMinimalPoster(canvas, widthPx, heightPx, contact);
        }

        // 底部柔和渐变暗角（让底部白色称呼大字在任何浅色照片上都清晰锐利）
        Paint scrim = new Paint(Paint.ANTI_ALIAS_FLAG);
        scrim.setShader(new LinearGradient(
                0, heightPx * 0.56f, 0, heightPx,
                new int[]{0x00000000, 0x66000000, 0xCC0F172A},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawRect(0, heightPx * 0.56f, widthPx, heightPx, scrim);

        return out;
    }

    /**
     * 渲染圆形头像 Bitmap（用于拨号动画弹层、圆形模式与后台列表，智能偏上居中取景）
     */
    public static Bitmap createCircularAvatarBitmap(Context ctx, FamilyContact contact, int sizePx, float ringDp) {
        Bitmap output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        float ringPx = dp(ctx, ringDp);
        float center = sizePx / 2f;
        float innerRadius = center - ringPx - 1.5f;

        Bitmap photo = loadRawPhoto(contact);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

        if (photo != null) {
            int side = Math.min(photo.getWidth(), photo.getHeight());
            int cropX = (photo.getWidth() - side) / 2;
            int cropY = Math.max(0, (int) ((photo.getHeight() - side) * 0.2f));
            Bitmap square = Bitmap.createBitmap(photo, cropX, cropY, side, side);
            Bitmap scaled = Bitmap.createScaledBitmap(square, sizePx, sizePx, true);
            BitmapShader shader = new BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            paint.setShader(shader);
            canvas.drawCircle(center, center, innerRadius, paint);
            paint.setShader(null);
            if (scaled != square) scaled.recycle();
            if (square != photo) square.recycle();
            photo.recycle();
        } else {
            int save = canvas.save();
            Path cPath = new Path();
            cPath.addCircle(center, center, innerRadius, Path.Direction.CW);
            canvas.clipPath(cPath);
            drawModernMinimalPoster(canvas, sizePx, sizePx, contact);
            canvas.restoreToCount(save);
        }

        if (ringPx > 0) {
            Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeWidth(ringPx);
            ringPaint.setColor(contact.ringColor);
            canvas.drawCircle(center, center, center - ringPx / 2f - 0.5f, ringPaint);
        }

        return output;
    }

    /**
     * 无真实照片时的现代极简人像剪影海报（干净优雅，类似 iOS / OriginOS 原生通讯录海报）
     */
    private static void drawModernMinimalPoster(Canvas canvas, int w, int h, FamilyContact contact) {
        int idx = Math.abs(contact != null ? contact.presetAvatarIndex : 0) % POSTER_GRADIENTS.length;
        int cTop = POSTER_GRADIENTS[idx][0];
        int cBot = POSTER_GRADIENTS[idx][1];

        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setShader(new LinearGradient(0, 0, w * 0.6f, h, cTop, cBot, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, bg);

        // 柔和装饰光晕圆
        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setColor(0x18FFFFFF);
        canvas.drawCircle(w * 0.82f, h * 0.16f, Math.min(w, h) * 0.34f, glow);

        // 干净现代的极简白色半透明人像剪影（无五官涂鸦，清爽大气）
        Paint sil = new Paint(Paint.ANTI_ALIAS_FLAG);
        sil.setColor(0x42FFFFFF);
        float minSide = Math.min(w, h);
        float cx = w / 2f;
        float headCy = h * 0.36f;
        float headR = minSide * 0.19f;
        canvas.drawCircle(cx, headCy, headR, sil);

        RectF shoulders = new RectF(
                cx - minSide * 0.38f,
                headCy + headR * 1.22f,
                cx + minSide * 0.38f,
                headCy + headR * 4.2f);
        canvas.drawOval(shoulders, sil);
    }
}
