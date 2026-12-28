package com.socialpilot.app.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;
import com.socialpilot.app.R;
import com.socialpilot.app.domain.contract.analytics.DashboardData.GrowthPoint;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.*;

/** Plots supplied follower readings. Missing points break the line; values are never interpolated. */
public final class AnalyticsGrowthView extends View {
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint();
    private final Paint surface = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private List<GrowthPoint> points = Collections.emptyList();

    public AnalyticsGrowthView(Context context, AttributeSet attributes) {
        super(context, attributes);
        float density = getResources().getDisplayMetrics().density;
        line.setColor(ContextCompat.getColor(context, R.color.sp_accent));
        line.setStrokeWidth(density * 2);
        line.setStrokeCap(Paint.Cap.ROUND);
        grid.setColor(ContextCompat.getColor(context, R.color.sp_border));
        grid.setStrokeWidth(Math.max(1, density));
        surface.setColor(ContextCompat.getColor(context, R.color.sp_surface));
        label.setColor(ContextCompat.getColor(context, R.color.sp_muted));
        label.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12, getResources().getDisplayMetrics()));
        if (!isInEditMode()) label.setTypeface(ResourcesCompat.getFont(context, R.font.be_vietnam_regular));
    }

    public void setPoints(List<GrowthPoint> values) {
        points = new ArrayList<>(values);
        Collections.sort(points, (a, b) -> Long.compare(a.observedAt(), b.observedAt()));
        invalidate();
    }

    /** Round grid step, so the axis reads 1.150, 1.200 rather than raw extremes. */
    static double step(double min, double max) {
        double rough = Math.max(1, (max - min) / 3);
        double scale = Math.pow(10, Math.floor(Math.log10(rough)));
        for (double factor : new double[] {1, 2, 5}) if (rough <= factor * scale) return factor * scale;
        return 10 * scale;
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        List<GrowthPoint> known = new ArrayList<>();
        for (GrowthPoint point : points) {
            if (point.isGap() || point.reading().value() == null) continue;
            double value = point.reading().value().doubleValue();
            min = Math.min(min, value);
            max = Math.max(max, value);
            known.add(point);
        }
        if (known.isEmpty()) return;
        double step = step(min, max);
        double floor = Math.floor(min / step) * step;
        double ceiling = Math.max(floor + step, Math.ceil(max / step) * step);
        NumberFormat numbers = NumberFormat.getIntegerInstance(getResources().getConfiguration().locale);
        float density = getResources().getDisplayMetrics().density;
        float text = label.getTextSize();
        float left = Math.max(label.measureText(numbers.format(ceiling)), label.measureText(numbers.format(floor))) + 10 * density;
        float top = text / 2 + 2 * density;
        float bottom = getHeight() - text - 10 * density;
        float inset = Math.max(14 * density, label.measureText("00/00") / 2);
        label.setTextAlign(Paint.Align.LEFT);
        for (double tick = floor; tick <= ceiling + step / 2; tick += step) {
            float y = (float) (bottom - (bottom - top) * (tick - floor) / (ceiling - floor));
            canvas.drawLine(left, y, getWidth(), y, grid);
            canvas.drawText(numbers.format(tick), 0, y + text * .35f, label);
        }
        // Gaps at either end are explained in text, so the time axis spans only the days that have data.
        long start = known.get(0).observedAt();
        long end = known.get(known.size() - 1).observedAt();
        SimpleDateFormat days = new SimpleDateFormat("dd/MM", Locale.ROOT);
        days.setTimeZone(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        label.setTextAlign(Paint.Align.CENTER);
        float labelWidth = label.measureText("00/00") + 8 * density;
        float lastLabel = Float.NEGATIVE_INFINITY;
        float previousX = 0;
        float previousY = 0;
        boolean connected = false;
        List<float[]> marks = new ArrayList<>();
        for (GrowthPoint point : points) {
            if (point.observedAt() < start || point.observedAt() > end) continue;
            if (point.isGap() || point.reading().value() == null) {
                connected = false;
                continue;
            }
            float span = getWidth() - left - 2 * inset;
            float x = left + inset + span * (end == start ? .5f
                    : (float) ((double) (point.observedAt() - start) / (end - start)));
            float y = (float) (bottom - (bottom - top) * (point.reading().value().doubleValue() - floor) / (ceiling - floor));
            if (connected) canvas.drawLine(previousX, previousY, x, y, line);
            marks.add(new float[] {x, y});
            if (x - lastLabel >= labelWidth) {
                canvas.drawText(days.format(new Date(point.observedAt())), x, getHeight() - 2 * density, label);
                lastLabel = x;
            }
            connected = true;
            previousX = x;
            previousY = y;
        }
        float radius = (marks.size() > 12 ? 3 : 5) * density;
        for (float[] mark : marks) {
            canvas.drawCircle(mark[0], mark[1], radius + 2 * density, surface);
            canvas.drawCircle(mark[0], mark[1], radius, line);
        }
    }
}
