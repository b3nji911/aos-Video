package com.archos.mediacenter.video.home;

import static com.archos.filecorelibrary.FileUtils.hasManageExternalStoragePermission;

import android.content.ActivityNotFoundException;
import android.content.ContentUris;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.ContentObserver;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.archos.mediacenter.video.CustomApplication;
import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.browser.MainActivity;
import com.archos.mediacenter.video.browser.PermissionChecker;
import com.archos.mediacenter.video.player.PlayerActivity;
import com.archos.mediacenter.video.player.PlayerService;
import com.archos.mediacenter.video.utils.VideoPreferencesActivity;
import com.archos.mediaprovider.video.VideoStore;
import com.archos.mediascraper.AutoScrapeService;
import com.squareup.picasso.Picasso;

import java.io.File;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Phone home screen: last played on top, then rows of posters. */
public class HomeActivity extends AppCompatActivity {

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService mExecutor = Executors.newSingleThreadExecutor();
    private final Runnable mReload = this::reload;
    private PermissionChecker mPermissionChecker;
    private LinearLayout mContent;

    private final ContentObserver mObserver = new ContentObserver(mHandler) {
        @Override
        public void onChange(boolean selfChange) {
            // A scan changes the library many times a second.
            mHandler.removeCallbacks(mReload);
            mHandler.postDelayed(mReload, 2000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(R.style.ArchosThemeBlackNoActionBar);
        ((CustomApplication) getApplication()).loadLocale();
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(HomeViews.BACKGROUND);
        root.setFitsSystemWindows(true);

        mContent = new LinearLayout(this);
        mContent.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(mContent);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        root.addView(bottomBar());
        setContentView(root);

        AutoScrapeService.registerObserver(this);
        mPermissionChecker = new PermissionChecker(hasManageExternalStoragePermission(getApplicationContext()));
        mPermissionChecker.setListener(() -> mHandler.post(mReload));
    }

    @Override
    protected void onResume() {
        super.onResume();
        mPermissionChecker.checkAndRequestPermission(this);
        getContentResolver().registerContentObserver(VideoStore.Video.Media.EXTERNAL_CONTENT_URI, true, mObserver);
        reload();
    }

    @Override
    protected void onPause() {
        getContentResolver().unregisterContentObserver(mObserver);
        mHandler.removeCallbacks(mReload);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        mExecutor.shutdown();
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        mPermissionChecker.onRequestPermissionsResult(requestCode, permissions, grantResults, this);
    }

    private void reload() {
        if (mExecutor.isShutdown()) return;
        mExecutor.execute(() -> {
            HomeLibrary library = HomeLibrary.load(getApplicationContext());
            mHandler.post(() -> {
                if (!isDestroyed()) show(library);
            });
        });
    }

    private void show(HomeLibrary library) {
        mContent.removeAllViews();
        TextView heading = HomeViews.text(this, getString(R.string.home_title), 20, true);
        pad(heading, 16, 16);
        mContent.addView(heading);

        if (!library.continueWatching.isEmpty()) {
            mContent.addView(banner(library.continueWatching.get(0)));
        }
        if (library.continueWatching.size() > 1) {
            addRow(R.string.home_continue_watching,
                    library.continueWatching.subList(1, library.continueWatching.size()), true, false);
        }
        addRow(R.string.home_tv_shows, library.shows, false, true);
        addRow(R.string.home_movies, library.movies, false, false);
        addRow(R.string.home_other_videos, library.others, true, false);

        if (library.shows.isEmpty() && library.movies.isEmpty() && library.others.isEmpty()) {
            TextView empty = HomeViews.text(this, getString(R.string.home_empty), 15, false);
            pad(empty, 16, 32);
            mContent.addView(empty);
        }
    }

    private View banner(HomeItem item) {
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(HomeViews.CARD);
        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        load(image, item.wide);
        frame.addView(image, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{Color.argb(235, 0, 0, 0), Color.TRANSPARENT}));
        pad(info, 16, 16);
        info.addView(HomeViews.text(this, getString(R.string.home_last_played), 12, false));
        info.addView(HomeViews.text(this, item.title, 24, true));
        info.addView(HomeViews.text(this, subtitle(item), 13, false));
        info.addView(progressBar(item));
        Button resume = new Button(this);
        resume.setText(item.position > 0 ? R.string.home_resume : R.string.home_play);
        resume.setOnClickListener(v -> play(item));
        info.addView(resume);
        frame.addView(info, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        frame.setLayoutParams(new LinearLayout.LayoutParams(-1, HomeViews.dp(this, 300)));
        return frame;
    }

    private String subtitle(HomeItem item) {
        StringBuilder sb = new StringBuilder();
        if (item.isEpisode()) sb.append("S").append(item.season).append(" E").append(item.episode);
        if (item.position > 0 && item.duration > item.position) {
            if (sb.length() > 0) sb.append("  ·  ");
            sb.append(getString(R.string.home_minutes_left, (item.duration - item.position) / 60000 + 1));
        }
        return sb.toString();
    }

    private ProgressBar progressBar(HomeItem item) {
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(item.progress());
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(HomeViews.ACCENT));
        bar.setVisibility(item.progress() > 0 ? View.VISIBLE : View.INVISIBLE);
        return bar;
    }

    private void addRow(int title, List<HomeItem> items, boolean wide, boolean shows) {
        if (items.isEmpty()) return;
        TextView heading = HomeViews.text(this, getString(title), 16, true);
        pad(heading, 16, 10);
        mContent.addView(heading);

        RecyclerView row = new RecyclerView(this);
        row.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        row.setPadding(HomeViews.dp(this, 12), 0, HomeViews.dp(this, 12), 0);
        row.setClipToPadding(false);
        row.setAdapter(new RowAdapter(items, wide, shows));
        mContent.addView(row);
    }

    private final class RowAdapter extends RecyclerView.Adapter<RowHolder> {
        private final List<HomeItem> mItems;
        private final boolean mWide;
        private final boolean mShows;

        RowAdapter(List<HomeItem> items, boolean wide, boolean shows) {
            mItems = items;
            mWide = wide;
            mShows = shows;
        }

        @Override
        public RowHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            return new RowHolder(HomeActivity.this, mWide);
        }

        @Override
        public void onBindViewHolder(RowHolder holder, int position) {
            HomeItem item = mItems.get(position);
            holder.image.setImageDrawable(null);
            load(holder.image, mWide ? item.wide : item.poster);
            String label = item.title;
            if (!mShows && item.isEpisode()) label += "  S" + item.season + " E" + item.episode;
            holder.label.setText(label);
            holder.progress.setProgress(item.progress());
            holder.progress.setVisibility(!mShows && item.progress() > 0 ? View.VISIBLE : View.INVISIBLE);
            holder.itemView.setContentDescription(label);
            holder.itemView.setOnClickListener(v -> {
                if (mShows) openShow(item);
                else play(item);
            });
        }

        @Override
        public int getItemCount() {
            return mItems.size();
        }
    }

    private static final class RowHolder extends RecyclerView.ViewHolder {
        final ImageView image;
        final ProgressBar progress;
        final TextView label;

        RowHolder(HomeActivity activity, boolean wide) {
            super(new LinearLayout(activity));
            LinearLayout card = (LinearLayout) itemView;
            card.setOrientation(LinearLayout.VERTICAL);
            int width = HomeViews.dp(activity, wide ? 170 : 110);
            RecyclerView.LayoutParams params = new RecyclerView.LayoutParams(width, -2);
            params.setMargins(HomeViews.dp(activity, 4), 0, HomeViews.dp(activity, 4), 0);
            card.setLayoutParams(params);

            image = new ImageView(activity);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setBackgroundColor(HomeViews.CARD);
            card.addView(image, new LinearLayout.LayoutParams(width, HomeViews.dp(activity, wide ? 96 : 165)));

            progress = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
            progress.setMax(100);
            progress.setProgressTintList(android.content.res.ColorStateList.valueOf(HomeViews.ACCENT));
            card.addView(progress, new LinearLayout.LayoutParams(width, HomeViews.dp(activity, 6)));

            label = HomeViews.text(activity, "", 12, false);
            label.setMaxLines(2);
            label.setMinLines(2);
            card.addView(label);
        }
    }

    private View bottomBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.addView(tab(R.string.home_tab_home, v -> reload()));
        bar.addView(tab(R.string.home_tab_library, v -> startActivity(new Intent(this, MainActivity.class))));
        bar.addView(tab(R.string.preferences, v -> startActivity(new Intent(this, VideoPreferencesActivity.class))));
        return bar;
    }

    private View tab(int label, View.OnClickListener listener) {
        TextView tab = HomeViews.text(this, getString(label), 14, true);
        tab.setGravity(Gravity.CENTER);
        tab.setOnClickListener(listener);
        tab.setLayoutParams(new LinearLayout.LayoutParams(0, HomeViews.dp(this, 56), 1));
        return tab;
    }

    private void load(ImageView view, String path) {
        if (path != null) Picasso.get().load(new File(path)).fit().centerCrop().into(view);
    }

    private void pad(View view, int horizontal, int vertical) {
        int h = HomeViews.dp(this, horizontal);
        int v = HomeViews.dp(this, vertical);
        view.setPadding(h, v, h, v);
    }

    /** Nova's own page for a show: seasons and episodes in order. */
    private void openShow(HomeItem item) {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse("show://show/" + item.showId));
        intent.setClass(this, MainActivity.class);
        startActivity(intent);
    }

    private void play(HomeItem item) {
        Uri uri = ContentUris.withAppendedId(VideoStore.Video.Media.EXTERNAL_CONTENT_URI, item.id);
        Intent intent = new Intent(Intent.ACTION_VIEW, uri);
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
        if (!prefs.getBoolean(VideoPreferencesActivity.ALLOW_3RD_PARTY_PLAYER,
                VideoPreferencesActivity.ALLOW_3RD_PARTY_PLAYER_DEFAULT)) {
            intent.setClass(this, PlayerActivity.class);
        }
        intent.putExtra(PlayerActivity.RESUME,
                item.finished ? PlayerService.RESUME_NO : PlayerService.RESUME_FROM_LAST_POS);
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.cannot_open_video, Toast.LENGTH_SHORT).show();
        }
    }
}
