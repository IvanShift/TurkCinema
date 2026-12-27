package app.turkcinema;

/** A forced mode changes the presentation. Both input methods remain usable. */
enum InputMode {
    AUTO, REMOTE, TOUCH;

    static InputMode read(String value) {
        for (InputMode mode : values()) if (mode.name().equals(value)) return mode;
        return AUTO;
    }

    boolean touch(boolean pointer) { return this == AUTO ? pointer : this == TOUCH; }

    /** Fit the 960 x 540 landscape controls even when Android starts in portrait. */
    static int density(int width, int height, int dpi) {
        if (width <= 0 || height <= 0) return dpi;
        int fitWidth = Math.max(width, height) * 160 / 960;
        int fitHeight = Math.min(width, height) * 160 / 540;
        return Math.min(dpi, Math.min(fitWidth, fitHeight));
    }
}
