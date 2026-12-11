package com.socialpilot.app.ui;

import android.content.Context;
import android.util.AttributeSet;
import androidx.appcompat.widget.AppCompatImageView;

/** Cropped channel preview. Full-size images are opened separately. */
public final class PostImageView extends AppCompatImageView {
    private boolean instagram;

    public PostImageView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    void setInstagram(boolean instagram) {
        if (this.instagram != instagram) {
            this.instagram = instagram;
            requestLayout();
        }
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        int height = Math.round(width / (instagram ? 1.72f : 2.3f));
        setMeasuredDimension(resolveSize(width, widthSpec), resolveSize(height, heightSpec));
    }
}
