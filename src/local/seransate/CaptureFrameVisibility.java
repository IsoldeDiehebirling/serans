package local.seransate;

final class CaptureFrameVisibility {
    private static final int BLACK_CHANNEL_LIMIT = 12;

    private CaptureFrameVisibility() {}

    static boolean mostlyBlack(int[] pixels) {
        return mostlyBlack(pixels, BLACK_CHANNEL_LIMIT);
    }

    static boolean mostlyBlack(int[] pixels, int channelLimit) {
        int black = 0;
        for (int color : pixels) {
            if (((color >> 16) & 0xff) <= channelLimit
                    && ((color >> 8) & 0xff) <= channelLimit
                    && (color & 0xff) <= channelLimit) {
                black++;
            }
        }
        return black * 3L > pixels.length * 2L;
    }
}
