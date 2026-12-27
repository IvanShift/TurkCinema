package app.turkcinema;

/** The catalogue layout and card size are independent preferences. */
final class PosterStyle {
    enum Mode { MIXED, SEPARATE, UNIFORM, DENSE }
    enum Size { LARGE, COMPACT }

    final Mode mode;
    final Size size;

    PosterStyle(Mode mode, Size size) {
        this.mode = mode;
        this.size = size;
    }

    PosterStyle selectMode(int index) { return new PosterStyle(Mode.values()[index], size); }
    PosterStyle selectSize(int index) { return new PosterStyle(mode, Size.values()[index]); }
}
