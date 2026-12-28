package com.socialpilot.app.data.ai.image;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import com.socialpilot.app.domain.agent.ImageSpec;
import java.io.ByteArrayOutputStream;

/** Android implementation: one scale factor for both axes, then a centred crop. */
public final class BitmapImageResizer implements ImageResizer {
    @Override
    public byte[] fit(byte[] png, ImageSpec spec) {
        PngInfo info = PngInfo.read(png);
        if (info == null) throw new IllegalArgumentException("Not a PNG");
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        options.inSampleSize = 1;
        // Halve oversized images while decoding, but keep enough pixels for the preset.
        while (info.width / (options.inSampleSize * 2) >= spec.widthPx
                && info.height / (options.inSampleSize * 2) >= spec.heightPx) options.inSampleSize *= 2;
        Bitmap source = BitmapFactory.decodeByteArray(png, 0, png.length, options);
        if (source == null) throw new IllegalArgumentException("Unreadable image");
        Bitmap output = null;
        try {
            output = Bitmap.createBitmap(spec.widthPx, spec.heightPx, Bitmap.Config.ARGB_8888);
            float scale = Math.max(spec.widthPx / (float) source.getWidth(),
                    spec.heightPx / (float) source.getHeight());
            Matrix matrix = new Matrix();
            matrix.setScale(scale, scale);
            matrix.postTranslate((spec.widthPx - source.getWidth() * scale) / 2f,
                    (spec.heightPx - source.getHeight() * scale) / 2f);
            new Canvas(output).drawBitmap(source, matrix, new Paint(Paint.FILTER_BITMAP_FLAG));
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            if (!output.compress(Bitmap.CompressFormat.PNG, 100, bytes)) {
                throw new IllegalStateException("PNG encode failed");
            }
            return bytes.toByteArray();
        } finally {
            source.recycle();
            if (output != null) output.recycle();
        }
    }
}
