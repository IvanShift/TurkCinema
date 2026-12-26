package app.turkcinema.sources;

import app.turkcinema.Models.Stream;

import okhttp3.HttpUrl;

final class ArmDb {
    private ArmDb() {}

    static Stream frame(String origin, String url) {
        HttpUrl frame = Pages.https(url);
        if (frame == null || !(frame.host().equals("armdb.org") || frame.host().equals("intrdb.com"))
                || !frame.encodedPath().matches("/player/[0-9]+/?")) return null;
        return new Stream(frame.toString(), origin, true, frame.host());
    }
}
