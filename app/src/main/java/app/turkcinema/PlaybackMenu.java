package app.turkcinema;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/** Playback defaults are applied to the next playback session. */
final class PlaybackMenu {
    private final TvActivity host;
    private final PlayerPreferences prefs;

    PlaybackMenu(TvActivity host, PlayerPreferences prefs) {
        this.host = host;
        this.prefs = prefs;
    }

    void show(int focused) {
        TvUi.Menu menu = host.ui.new Menu();
        add(menu, R.string.playback_quality, Arrays.asList(PlaybackPolicy.values()),
                prefs.quality(), this::qualityName, prefs::quality);
        add(menu, R.string.playback_timeout, PlaybackPolicy.TIMEOUTS,
                prefs.timeout(), this::seconds, prefs::timeout);
        add(menu, R.string.playback_speed, PlaybackTiming.SPEEDS,
                prefs.speed(), PlaybackMenu::rate, prefs::speed);
        add(menu, R.string.playback_step, PlaybackTiming.STEPS,
                prefs.step(), this::seconds, prefs::step);
        menu.show(host.getString(R.string.playback_defaults), focused);
    }

    static String rate(int speed) {
        return (speed % 100 == 0 ? Integer.toString(speed / 100) : Float.toString(speed / 100f)) + "×";
    }

    private String seconds(int count) { return host.getString(R.string.startup_seconds, count); }

    private String qualityName(PlaybackPolicy option) {
        return switch (option) {
            case STANDARD -> host.getString(R.string.playback_standard);
            case AUTO -> host.getString(R.string.player_auto);
            case MAXIMUM -> host.getString(R.string.playback_maximum);
            case SAVER -> host.getString(R.string.playback_saver);
            default -> host.getString(R.string.playback_cap, option.limit);
        };
    }

    private <T> void add(TvUi.Menu menu, int title, List<T> values, T current,
                         Function<T,String> format, Consumer<T> save) {
        String name = host.getString(title);
        menu.add(host.getString(R.string.pref_value, name, format.apply(current)), index -> {
            List<String> labels = new ArrayList<>();
            for (T value : values) labels.add(format.apply(value));
            host.ui.choose(name, labels, values.indexOf(current), selection -> {
                save.accept(values.get(selection));
                show(index);
            });
        });
    }
}
