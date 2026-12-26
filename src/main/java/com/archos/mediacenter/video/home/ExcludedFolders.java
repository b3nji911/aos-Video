package com.archos.mediacenter.video.home;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;

import com.archos.mediacenter.utils.BlacklistedDbAdapter;
import com.archos.mediaprovider.video.Blacklist;
import com.archos.mediaprovider.video.VideoStore;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Folders the user does not want in the library. Stored in Nova's own blacklist table. */
public final class ExcludedFolders {

    private ExcludedFolders() {}

    /** A stored entry: the value as saved, and the folder path it stands for. */
    public static final class Entry {
        public final String stored;
        public final String path;

        Entry(String stored, String path) {
            this.stored = stored;
            this.path = path;
        }
    }

    public static List<Entry> list(Context context) {
        List<Entry> entries = new ArrayList<>();
        Cursor c = BlacklistedDbAdapter.VIDEO.queryAllBlacklisteds(context);
        if (c == null) return entries;
        try {
            int column = c.getColumnIndexOrThrow(BlacklistedDbAdapter.KEY_PATH);
            while (c.moveToNext()) {
                String stored = c.getString(column);
                if (stored == null) continue;
                String path = Uri.parse(stored).getPath();
                if (path == null || path.isEmpty()) continue;
                if (!path.endsWith("/")) path += "/";
                entries.add(new Entry(stored, path));
            }
        } finally {
            c.close();
        }
        return entries;
    }

    public static boolean add(Context context, File folder) {
        for (Entry e : list(context)) {
            if (e.path.equals(folder.getAbsolutePath() + "/")) return true;
        }
        boolean added = BlacklistedDbAdapter.VIDEO.addBlacklisted(context,
                new BlacklistedDbAdapter.Blacklisted(Uri.fromFile(folder).toString()));
        refresh(context);
        return added;
    }

    public static void remove(Context context, Entry entry) {
        BlacklistedDbAdapter.VIDEO.deleteBlacklisted(context, entry.stored);
        refresh(context);
    }

    private static void refresh(Context context) {
        Blacklist.getInstance(context);
        Blacklist.updateBlacklisteds();
        context.getContentResolver().notifyChange(VideoStore.Video.Media.EXTERNAL_CONTENT_URI, null);
    }

    /** SQL condition that hides videos inside excluded folders, or "" when there are none. */
    public static String selection(Context context) {
        StringBuilder sb = new StringBuilder();
        for (Entry e : list(context)) {
            if (sb.length() > 0) sb.append(" AND ");
            sb.append("IFNULL(instr(").append(VideoStore.Video.VideoColumns.DATA)
              .append(", '").append(e.path.replace("'", "''")).append("'), 0) != 1");
        }
        return sb.toString();
    }
}
