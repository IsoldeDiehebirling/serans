package local.seransate;

final class CaptureFrameVisibility {
    private static final int BLACK_CHANNEL_LIMIT = 8;

    private CaptureFrameVisibility() {}

    static boolean mostlyBlack(int[] pixels) {
        int black = 0;
        for (int color : pixels) {
            if (((color >> 16) & 0xff) <= BLACK_CHANNEL_LIMIT
                    && ((color >> 8) & 0xff) <= BLACK_CHANNEL_LIMIT
                    && (color & 0xff) <= BLACK_CHANNEL_LIMIT) {
                black++;
            }
        }
        return black * 3L > pixels.length * 2L;
    }
}
