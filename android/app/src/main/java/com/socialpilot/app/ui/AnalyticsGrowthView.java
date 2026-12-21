package com.socialpilot.app.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import com.socialpilot.app.domain.contract.analytics.DashboardData.GrowthPoint;
import java.util.*;

/** Plots supplied follower readings. Missing points break the line; values are never interpolated. */
public final class AnalyticsGrowthView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private List<GrowthPoint> points = Collections.emptyList();
    public AnalyticsGrowthView(Context context, AttributeSet attributes) { super(context, attributes); }
    public void setPoints(List<GrowthPoint> values) {
        points = new ArrayList<>(values);
        Collections.sort(points, (a, b) -> Long.compare(a.observedAt(), b.observedAt())); invalidate();
    }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (points.isEmpty()) return;
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        for (GrowthPoint point : points) if (!point.isGap() && point.reading().value() != null) {
            double value = point.reading().value().doubleValue(); min = Math.min(min, value); max = Math.max(max, value);
        }
        if (Double.isInfinite(min) || Double.isNaN(min)) return;
        long start = points.get(0).observedAt(), end = points.get(points.size() - 1).observedAt();
        paint.setColor(androidx.core.content.ContextCompat.getColor(getContext(), com.socialpilot.app.R.color.sp_accent));
        paint.setStrokeWidth(getResources().getDisplayMetrics().density * 2);
        float previousX = 0, previousY = 0; boolean connected = false;
        for (GrowthPoint point : points) {
            if (point.isGap() || point.reading().value() == null) { connected = false; continue; }
            float x = 12 + (getWidth() - 24) * (end == start ? .5f : (float) ((double) (point.observedAt() - start) / (end - start)));
            float y = 12 + (getHeight() - 24) * (max == min ? .5f : (float) ((max - point.reading().value().doubleValue()) / (max - min)));
            if (connected) canvas.drawLine(previousX, previousY, x, y, paint);
            canvas.drawCircle(x, y, 5 * getResources().getDisplayMetrics().density, paint);
            connected = true; previousX = x; previousY = y;
        }
    }
}
