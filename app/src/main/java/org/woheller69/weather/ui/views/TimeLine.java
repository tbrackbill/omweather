package org.woheller69.weather.ui.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;

import androidx.core.content.ContextCompat;

import org.woheller69.weather.R;

/** Dotted vertical line at the selected time, used by the meteograph and the hourly strip */
public class TimeLine {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    public TimeLine(Context context) {
        float dp = context.getResources().getDisplayMetrics().density;
        paint.setColor(ContextCompat.getColor(context, R.color.red));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f * dp);
        paint.setStrokeCap(Paint.Cap.ROUND);  // turns the very short dashes into dots
        paint.setPathEffect(new DashPathEffect(new float[]{0.1f, 4 * dp}, 0));
    }

    public void draw(Canvas canvas, float x, float top, float bottom) {
        path.rewind();  // drawLine() does not support dots on old Android versions
        path.moveTo(x, top);
        path.lineTo(x, bottom);
        canvas.drawPath(path, paint);
    }
}
