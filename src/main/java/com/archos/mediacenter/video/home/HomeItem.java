package com.archos.mediacenter.video.home;

/** One video of the library, as needed by the home screen. */
final class HomeItem {
    long id;
    long showId;
    boolean movie;
    int season;
    int episode;
    String title;
    String poster;
    String wide;
    int position;
    int duration;
    long lastPlayed;
    long added;
    boolean finished;

    boolean isEpisode() {
        return showId > 0;
    }

    /** 0 to 100, how far the user got. */
    int progress() {
        if (finished) return 100;
        if (position <= 0 || duration <= 0) return 0;
        return (int) Math.min(100, position * 100L / duration);
    }
}
