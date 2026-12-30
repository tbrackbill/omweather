package org.woheller69.weather.rainmap;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ViewConfiguration;

import org.osmdroid.views.MapView;

/**
 * Map on which a one-finger swipe changes the time (horizontal: fast, vertical: slow).
 * Two fingers pan and zoom the map.
 */
public class RainMapView extends MapView {
    private static final long HOUR = 3600_000L;
    private static final long HORIZONTAL_RANGE = 72 * HOUR;  // swipe over the full width
    private static final long VERTICAL_RANGE = 12 * HOUR;    // swipe over the full height

    private enum Mode {UNDECIDED, HORIZONTAL, VERTICAL, MAP}

    private final int touchSlop;
    private Mode mode = Mode.UNDECIDED;
    private float startX, startY;
    private long startTime;
    private boolean touched = false;

    public RainMapView(Context context, AttributeSet attrs) {
        super(context, attrs);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mode = Mode.UNDECIDED;
                touched = true;
                startX = event.getX();
                startY = event.getY();
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (mode != Mode.MAP) {
                    mode = Mode.MAP;
                    MotionEvent down = MotionEvent.obtain(event.getDownTime(), event.getEventTime(),
                            MotionEvent.ACTION_DOWN, event.getX(0), event.getY(0), 0);
                    super.dispatchTouchEvent(down);  // the map has not seen the first finger yet
                    down.recycle();
                }
                break;
            case MotionEvent.ACTION_MOVE:
                if (mode != Mode.MAP) scrub(event.getX(), event.getY());
                break;
        }
        if (mode == Mode.MAP) super.dispatchTouchEvent(event);
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            touched = false;
            mode = Mode.UNDECIDED;
        }
        return true;
    }

    /** True while the map is handling a gesture */
    boolean isTouched() {
        return touched;
    }

    private void scrub(float x, float y) {
        if (mode == Mode.UNDECIDED) {
            float dx = Math.abs(x - startX);
            float dy = Math.abs(y - startY);
            if (Math.max(dx, dy) < touchSlop) return;
            mode = dx >= dy ? Mode.HORIZONTAL : Mode.VERTICAL;
            startX = x;  // avoid a jump by the touch slop
            startY = y;
            startTime = ScrubTime.get();
        }
        double delta = mode == Mode.HORIZONTAL
                ? (x - startX) / getWidth() * HORIZONTAL_RANGE
                : (startY - y) / getHeight() * VERTICAL_RANGE;
        ScrubTime.set(startTime + (long) delta);
    }
}
