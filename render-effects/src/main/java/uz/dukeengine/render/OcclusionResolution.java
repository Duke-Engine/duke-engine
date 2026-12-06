package uz.dukeengine.render;

/**
 * At how many pixels {@link GtaoFilter} looks for the creases. Its search reads the depth a few dozen times a pixel, as far
 * as a few hundred pixels off, and the far reads stop hitting the card's cache as the picture grows: at 3200x1800 it took
 * 9 ms of a 24 ms frame, eight times what it takes at 1600x900. The occlusion is soft and is smoothed over a 5x5 patch and
 * by TAA anyway, so on a big screen it is found at half the width and height, reaching as far on the screen as before, and
 * joined back to each pixel's own surface by depth.
 */
public enum OcclusionResolution {

    /** Half the width and height where that still leaves at least {@link #HALF_FROM} pixels, every pixel below. */
    AUTO,
    /** Every pixel, whatever the screen. */
    FULL,
    /** Half the width and height, whatever the screen. */
    HALF;

    /** The fewest pixels a half-size search may have: 1280x720's, so 2560x1440 and up search at half, 1920x1200 and down in full. */
    static final long HALF_FROM = 1280L * 720L;

    /** Whether a picture {@code width} by {@code height} is searched at half its width and height. */
    public boolean half(int width, int height) {
        return switch (this) {
            case FULL -> false;
            case HALF -> true;
            case AUTO -> (long) (width / 2) * (height / 2) >= HALF_FROM;
        };
    }
}
