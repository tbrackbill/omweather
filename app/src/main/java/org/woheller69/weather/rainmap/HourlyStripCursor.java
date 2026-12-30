package org.woheller69.weather.rainmap;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.woheller69.weather.R;
import org.woheller69.weather.database.HourlyForecast;
import org.woheller69.weather.ui.RecycleList.CourseOfDayAdapter;

import java.util.List;

/** Time bar of the hourly strip, keeps the strip scrolled to {@link ScrubTime}. */
public class HourlyStripCursor extends RecyclerView.ItemDecoration {
    private final RecyclerView strip;
    private final Paint paint = new Paint();
    private List<HourlyForecast> hours;

    public HourlyStripCursor(RecyclerView strip) {
        this.strip = strip;
        paint.setColor(ContextCompat.getColor(strip.getContext(), R.color.colorPrimaryDark));
        paint.setStrokeWidth(2 * strip.getResources().getDisplayMetrics().density);
        strip.addItemDecoration(this);
        strip.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView view, int newState) {
                // strip is moved by hand: header follows the visible items again
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING && view.getAdapter() != null) {
                    ((CourseOfDayAdapter) view.getAdapter()).setScrubTime(0);
                }
            }
        });
    }

    public void setHours(List<HourlyForecast> hours) {
        this.hours = hours;
    }

    /** Keeps the selected time in the center. At both ends the strip stops and the time bar moves instead. */
    public void showTime(long timezoneOffsetMs) {
        LinearLayoutManager manager = (LinearLayoutManager) strip.getLayoutManager();
        CourseOfDayAdapter adapter = (CourseOfDayAdapter) strip.getAdapter();
        if (hours == null || hours.isEmpty() || manager == null || adapter == null) return;
        adapter.setScrubTime(ScrubTime.get() + timezoneOffsetMs);
        float x = getX();
        if (Float.isNaN(x)) manager.scrollToPositionWithOffset((int) getPosition(), strip.getWidth() / 2);
        else strip.scrollBy(Math.round(x - strip.getWidth() / 2f), 0);
        strip.invalidate();
    }

    private float getPosition() {
        float position = (ScrubTime.get() - hours.get(0).getForecastTime()) / 3600000f;
        return Math.max(0, Math.min(position, hours.size() - 1));
    }

    /** x of the selected time, NaN if it is not visible */
    private float getX() {
        RecyclerView.LayoutManager manager = strip.getLayoutManager();
        float position = getPosition();
        View left = manager == null ? null : manager.findViewByPosition((int) position);
        if (left == null) return Float.NaN;
        View right = manager.findViewByPosition((int) position + 1);
        float x = (left.getLeft() + left.getRight()) / 2f;
        if (right != null) x += ((right.getLeft() + right.getRight()) / 2f - x) * (position - (int) position);
        return x;
    }

    @Override
    public void onDrawOver(@NonNull Canvas canvas, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        if (hours == null || hours.isEmpty()) return;
        float x = getX();
        if (!Float.isNaN(x)) canvas.drawLine(x, 0, x, parent.getHeight(), paint);
    }
}
