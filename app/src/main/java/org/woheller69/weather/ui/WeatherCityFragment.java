package org.woheller69.weather.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.woheller69.weather.R;
import org.woheller69.weather.activities.ForecastCityActivity;
import org.woheller69.weather.database.CurrentWeatherData;
import org.woheller69.weather.database.HourlyForecast;
import org.woheller69.weather.database.SQLiteHelper;
import org.woheller69.weather.database.WeekForecast;
import org.woheller69.weather.preferences.AppPreferencesManager;
import org.woheller69.weather.rainmap.HourlyStripCursor;
import org.woheller69.weather.rainmap.RainMapPanel;
import org.woheller69.weather.rainmap.ScrubTime;
import org.woheller69.weather.ui.RecycleList.CourseOfDayAdapter;
import org.woheller69.weather.ui.RecycleList.OnSwipeDownListener;
import org.woheller69.weather.ui.updater.IUpdateableCityUI;
import org.woheller69.weather.ui.updater.ViewUpdater;
import org.woheller69.weather.ui.viewPager.WeatherPagerAdapter;
import org.woheller69.weather.ui.views.MeteographView;

import java.util.ArrayList;
import java.util.List;

public class WeatherCityFragment extends Fragment implements IUpdateableCityUI {

    private int mCityId = -1;

    private MeteographView mMeteographView;
    private RainMapPanel   mRainMap;
    private HourlyStripCursor mHourlyCursor;
    private RecyclerView   mDayRecycler;
    private TextView       mDayHeader;

    private List<HourlyForecast> mAllHourly;
    private int     mTzOffsetMs = 0;
    private boolean mFahrenheit = false;
    private boolean mUseMetric  = true;

    private final Runnable mScrubListener = this::showScrubTime;

    public static WeatherCityFragment newInstance(Bundle args) {
        WeatherCityFragment f = new WeatherCityFragment();
        f.setArguments(args);
        return f;
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        ViewUpdater.addSubscriber(this);
    }

    @Override
    public void onDetach() {
        ViewUpdater.removeSubscriber(this);
        super.onDetach();
    }

    @SuppressLint({"ClickableViewAccessibility"})
    @Override
    public View onCreateView(LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        final View v = inflater.inflate(R.layout.fragment_weather_forecast_city_overview, container, false);

        mMeteographView = v.findViewById(R.id.meteograph_view);
        mRainMap        = v.findViewById(R.id.rain_map_panel);
        mDayRecycler    = v.findViewById(R.id.recycler_view_course_day);
        mDayHeader      = v.findViewById(R.id.recycler_view_header);

        mDayRecycler.setLayoutManager(
                new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false));
        mHourlyCursor = new HourlyStripCursor(mDayRecycler);

        v.setOnTouchListener(new OnSwipeDownListener(getContext()) {
            public void onSwipeDown() {
                WeatherPagerAdapter.refreshSingleData(getContext(), true, mCityId);
                ForecastCityActivity.startRefreshAnimation();
            }
        });

        mCityId = getArguments().getInt("city_id");
        loadData();
        return v;
    }

    public void loadData() {
        if (getContext() == null) return;

        SQLiteHelper db  = SQLiteHelper.getInstance(getContext());
        CurrentWeatherData cwd = db.getCurrentWeatherByCityId(mCityId);
        if (cwd == null || cwd.getTimestamp() == 0) return;

        mTzOffsetMs = cwd.getTimeZoneSeconds() * 1000;

        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(getContext());
        AppPreferencesManager prefs = new AppPreferencesManager(sp);
        mFahrenheit = !prefs.getTemperatureUnit().equals("°C");
        mUseMetric  = sp.getString("precipitationUnit", "1").equals("1");

        mAllHourly = db.getForecastsByCityId(mCityId);
        if (mMeteographView != null)
            mMeteographView.setData(mAllHourly, mTzOffsetMs, mFahrenheit, mUseMetric);

        setupHourlyAdapter(mAllHourly);

        if (isResumed()) mRainMap.showCity(mCityId);
    }

    @Override
    public void onResume() {
        super.onResume();
        mRainMap.onResume();
        mRainMap.showCity(mCityId);  // only here, so nothing is downloaded for cities that are not on screen
        ScrubTime.addListener(mScrubListener);
        showScrubTime();
    }

    @Override
    public void onPause() {
        ScrubTime.removeListener(mScrubListener);
        mRainMap.onPause();
        super.onPause();
    }

    @Override
    public void onDestroyView() {
        mRainMap.onDestroy();
        super.onDestroyView();
    }

    /** Meteograph and hourly strip follow the time selected on the rain map */
    private void showScrubTime() {
        mMeteographView.setCursorTime(ScrubTime.get());
        mHourlyCursor.showTime(mTzOffsetMs);
    }

    private void setupHourlyAdapter(List<HourlyForecast> allHourly) {
        if (getContext() == null || mDayRecycler == null) return;
        List<HourlyForecast> current = new ArrayList<>();
        long cutoff = System.currentTimeMillis() - 60L * 60 * 1000;
        for (HourlyForecast f : allHourly) {
            if (f.getForecastTime() >= cutoff) current.add(f);
        }
        CourseOfDayAdapter adapter = new CourseOfDayAdapter(current, getContext(), mDayHeader, mDayRecycler);
        mHourlyCursor.setHours(current);
        mDayRecycler.setAdapter(adapter);
        mDayRecycler.setFocusable(false);
        mDayRecycler.post(this::showScrubTime);
    }

    @Override
    public void processNewCurrentWeatherData(CurrentWeatherData data) {
        if (data != null && data.getCity_id() == mCityId) loadData();
    }

    @Override
    public void processNewForecasts(List<HourlyForecast> hourlyForecasts) {
        if (hourlyForecasts == null || hourlyForecasts.isEmpty()
                || hourlyForecasts.get(0).getCity_id() != mCityId) return;
        mAllHourly = hourlyForecasts;
        if (mMeteographView != null)
            mMeteographView.setData(mAllHourly, mTzOffsetMs, mFahrenheit, mUseMetric);
        setupHourlyAdapter(mAllHourly);
    }

    @Override
    public void processNewWeekForecasts(List<WeekForecast> forecasts) {
        // week card removed
    }
}
