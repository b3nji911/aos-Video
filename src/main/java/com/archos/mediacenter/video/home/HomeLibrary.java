package com.archos.mediacenter.video.home;

import android.content.Context;
import android.database.Cursor;

import com.archos.mediacenter.video.player.PlayerActivity;
import com.archos.mediaprovider.video.LoaderUtils;
import com.archos.mediaprovider.video.VideoStore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reads the library and sorts it into the rows of the home screen. Call off the main thread. */
final class HomeLibrary {
    private static final int ROW_LIMIT = 30;

    final List<HomeItem> continueWatching = new ArrayList<>();
    final List<HomeItem> shows = new ArrayList<>();
    final List<HomeItem> movies = new ArrayList<>();
    final List<HomeItem> others = new ArrayList<>();

    static HomeLibrary load(Context context) {
        List<HomeItem> all = query(context);
        HomeLibrary library = new HomeLibrary();
        library.fillContinueWatching(all);

        Collections.sort(all, (a, b) -> Long.compare(b.added, a.added));
        Set<Long> seenShows = new HashSet<>();
        for (HomeItem item : all) {
            if (item.isEpisode()) {
                if (seenShows.add(item.showId)) library.shows.add(item);
            } else if (item.movie) {
                library.movies.add(item);
            } else {
                library.others.add(item);
            }
        }
        return library;
    }

    /** One entry per movie or show, newest first. A finished episode is replaced by the next one. */
    private void fillContinueWatching(List<HomeItem> all) {
        List<HomeItem> played = new ArrayList<>();
        for (HomeItem item : all) {
            if (item.lastPlayed > 0) played.add(item);
        }
        Collections.sort(played, (a, b) -> Long.compare(b.lastPlayed, a.lastPlayed));

        Map<String, HomeItem> rows = new LinkedHashMap<>();
        Set<String> handled = new HashSet<>();
        for (HomeItem item : played) {
            String key = item.isEpisode() ? "show" + item.showId : "video" + item.id;
            if (!handled.add(key)) continue;
            HomeItem next = item;
            if (item.finished) next = item.isEpisode() ? nextEpisode(all, item) : null;
            if (next != null) rows.put(key, next);
            if (rows.size() >= ROW_LIMIT) break;
        }
        continueWatching.addAll(rows.values());
    }

    private static HomeItem nextEpisode(List<HomeItem> all, HomeItem current) {
        Comparator<HomeItem> order = (a, b) -> a.season != b.season
                ? Integer.compare(a.season, b.season)
                : Integer.compare(a.episode, b.episode);
        HomeItem next = null;
        for (HomeItem item : all) {
            if (item.showId != current.showId || item.finished) continue;
            // Season 0 holds specials, which should not follow a regular episode.
            if (item.season == 0 && current.season != 0) continue;
            if (order.compare(item, current) <= 0) continue;
            if (next == null || order.compare(item, next) < 0) next = item;
        }
        return next;
    }

    private static List<HomeItem> query(Context context) {
        String[] projection = {
                VideoStore.Video.VideoColumns._ID,
                VideoStore.MediaColumns.TITLE,
                VideoStore.Video.VideoColumns.SCRAPER_TITLE,
                VideoStore.Video.VideoColumns.SCRAPER_SHOW_ID,
                VideoStore.Video.VideoColumns.SCRAPER_MOVIE_ID,
                VideoStore.Video.VideoColumns.SCRAPER_E_SEASON,
                VideoStore.Video.VideoColumns.SCRAPER_E_EPISODE,
                VideoStore.Video.VideoColumns.SCRAPER_COVER,
                VideoStore.Video.VideoColumns.SCRAPER_S_COVER,
                VideoStore.Video.VideoColumns.SCRAPER_E_PICTURE,
                VideoStore.Video.VideoColumns.SCRAPER_BACKDROP_LARGE_FILE,
                VideoStore.Video.VideoColumns.BOOKMARK,
                VideoStore.Video.VideoColumns.DURATION,
                VideoStore.Video.VideoColumns.ARCHOS_LAST_TIME_PLAYED,
                VideoStore.Video.VideoColumns.DATE_ADDED,
        };
        StringBuilder selection = new StringBuilder(LoaderUtils.HIDE_USER_HIDDEN_FILTER);
        String excluded = ExcludedFolders.selection(context);
        if (!excluded.isEmpty()) selection.append(" AND ").append(excluded);

        List<HomeItem> items = new ArrayList<>();
        try (Cursor c = context.getContentResolver().query(
                VideoStore.Video.Media.EXTERNAL_CONTENT_URI, projection, selection.toString(), null, null)) {
            if (c == null) return items;
            while (c.moveToNext()) {
                HomeItem item = new HomeItem();
                item.id = c.getLong(0);
                item.showId = c.getLong(3);
                item.movie = c.getLong(4) > 0;
                item.season = c.getInt(5);
                item.episode = c.getInt(6);
                String scraped = c.getString(2);
                item.title = scraped != null ? scraped : c.getString(1);
                item.poster = item.showId > 0 ? first(c.getString(8), c.getString(7)) : c.getString(7);
                item.wide = first(c.getString(9), c.getString(10), item.poster);
                int bookmark = c.getInt(11);
                item.finished = bookmark == PlayerActivity.LAST_POSITION_END;
                item.position = Math.max(0, bookmark);
                item.duration = c.getInt(12);
                item.lastPlayed = c.getLong(13);
                item.added = c.getLong(14);
                items.add(item);
            }
        }
        return items;
    }

    private static String first(String... values) {
        for (String value : values) {
            if (value != null && !value.isEmpty()) return value;
        }
        return null;
    }
}
