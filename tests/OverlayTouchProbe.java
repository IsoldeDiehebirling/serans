package local.seransate.touchprobe;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.res.Configuration;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.text.StaticLayout;
import android.util.DisplayMetrics;
import android.util.TypedValue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Exercises the installed app's actual touch geometry without opening a window. */
public final class OverlayTouchProbe extends Instrumentation {
    private static final float MIN_TARGET = 48f;

    @Override
    public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override
    public void onStart() {
        Bundle result = new Bundle();
        try {
            result.putString("result", validateLayouts());
            finish(Activity.RESULT_OK, result);
        } catch (ReflectiveOperationException | AssertionError | RuntimeException error) {
            result.putString("result", "FAIL " + error);
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private String validateLayouts() throws ReflectiveOperationException {
        ClassLoader app = getTargetContext().getClassLoader();
        Class<?> layout = app.loadClass("local.seransate.ProbeActivity$CardLayout");
        Object[] actions = app.loadClass("local.seransate.ProbeActivity$OverlayTouch").getEnumConstants();
        Constructor<?> create = layout.getDeclaredConstructor(float.class, float.class, boolean.class,
                boolean.class, boolean.class, boolean.class, DisplayMetrics.class);
        create.setAccessible(true);

        int sizeCount = 0;
        int actionCount = 0;
        float[][] sizes = {{144, 96}, {144, 124}, {240, 124}, {280, 148}};
        for (float scale : new float[] {1f, 2f}) {
            Configuration configuration = new Configuration(getTargetContext().getResources().getConfiguration());
            configuration.fontScale = scale;
            DisplayMetrics metrics = getTargetContext().createConfigurationContext(configuration)
                    .getResources().getDisplayMetrics();
            for (float[] size : sizes) {
                for (boolean image : new boolean[] {false, true}) {
                    for (boolean audio : new boolean[] {false, true}) {
                        int subtitleStates = audio ? 2 : 1;
                        for (int active = 0; active < subtitleStates; active++) {
                            Object card = create.newInstance(size[0], size[1], image, audio,
                                    active == 1, true, metrics);
                            String profile = size[0] + "x" + size[1] + " at " + Math.round(scale * 100)
                                    + "% font, image=" + image + ", audio=" + audio + ", subtitles=" + (active == 1);
                            actionCount += validateActions(card, actions, size, profile);
                            sizeCount++;
                        }
                    }
                }
            }
            if (scale == 2f) {
                validateScaledText(app, layout, create, metrics);
            }
        }
        return "PASS " + sizeCount + " layout profiles, " + actionCount
                + " hit boxes >=48dp, all inside the card with no overlapping actions; "
                + "200% title measurements and synthetic Chinese/Latin body pagination fit the measured frames";
    }

    private static void validateScaledText(ClassLoader app, Class<?> layout, Constructor<?> create,
            DisplayMetrics metrics) throws ReflectiveOperationException {
        Object empty = create.newInstance(240f, 341f / metrics.density, true, false, false, false, metrics);
        Paint title = new Paint(Paint.ANTI_ALIAS_FLAG);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 13f, metrics) / metrics.density);
        float titleHeight = title.descent() - title.ascent();
        float titleSpace = number(empty, "bodyBottom") - number(empty, "bodyTop");
        if (titleHeight > titleSpace || title.measureText("隐私小窗") > 224f) {
            throw new AssertionError("200% title exceeds the available area");
        }
        Object withBody = create.newInstance(240f, 418f / metrics.density, true, false, false, true, metrics);
        Class<?> paged = app.loadClass("local.seransate.ProbeActivity$PagedText");
        Constructor<?> constructor = paged.getDeclaredConstructor(String.class, int.class, layout);
        constructor.setAccessible(true);
        Object page = constructor.newInstance("海岸小径布满湿润石块。The path turns near the station.\n"
                + "淡水和灯光倒映在水里。中文标点、拉丁字母 gyjp 和第二行都应该完整。", 0, withBody);
        Field textField = paged.getDeclaredField("text");
        Field startsField = paged.getDeclaredField("starts");
        textField.setAccessible(true);
        startsField.setAccessible(true);
        StaticLayout text = (StaticLayout) textField.get(page);
        List<?> starts = (List<?>) startsField.get(page);
        if (starts.size() < 2) {
            throw new AssertionError("Synthetic body must exercise pagination");
        }
        float available = number(withBody, "bodyBottom") - number(withBody, "bodyTop");
        for (int index = 0; index < starts.size(); index++) {
            int firstLine = (int) starts.get(index);
            int endLine = index + 1 < starts.size() ? (int) starts.get(index + 1) : text.getLineCount();
            if (text.getLineTop(endLine) - text.getLineTop(firstLine) > available) {
                throw new AssertionError("200% body page " + index + " is vertically clipped");
            }
            for (int line = firstLine; line < endLine; line++) {
                if (text.getLineWidth(line) > text.getWidth() + 0.5f) {
                    throw new AssertionError("200% body line " + line + " is horizontally clipped");
                }
            }
        }
    }

    private static float number(Object card, String name) throws ReflectiveOperationException {
        Field field = card.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.getFloat(card);
    }

    private static int validateActions(Object card, Object[] actions, float[] size, String profile)
            throws ReflectiveOperationException {
        Map<String, RectF> normal = new LinkedHashMap<>();
        Map<String, RectF> confirmation = new LinkedHashMap<>();
        int checked = 0;
        for (Object action : actions) {
            String name = ((Enum<?>) action).name();
            switch (name) {
                case "CLOSE":
                    addTarget(normal, name, field(card, "closeHit"), size, profile);
                    addTarget(confirmation, name, field(card, "confirm"), size, profile);
                    checked += 2;
                    break;
                case "CANCEL":
                    addTarget(confirmation, name, field(card, "cancel"), size, profile);
                    checked++;
                    break;
                case "RESIZE":
                    addTarget(normal, name, field(card, "resize"), size, profile);
                    checked++;
                    break;
                case "PREVIOUS_PAGE":
                    addTarget(normal, name, field(card, "previous"), size, profile);
                    checked++;
                    break;
                case "NEXT_PAGE":
                    addTarget(normal, name, field(card, "next"), size, profile);
                    checked++;
                    break;
                default:
                    break;
            }
        }
        if (checked != 6) {
            throw new AssertionError("Expected five stage 1 controls and the confirm-close variant");
        }
        for (String field : new String[] {"modeTag", "analyze", "audio", "subtitle"}) {
            RectF chip = field(card, field);
            if (!chip.isEmpty()) {
                addNonOverlapping(normal, field, chip, profile);
            }
        }
        return checked;
    }

    private static RectF field(Object card, String name) throws ReflectiveOperationException {
        Field field = card.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return (RectF) field.get(card);
    }

    private static void addTarget(Map<String, RectF> active, String name, RectF rect, float[] size, String profile) {
        if (rect.width() < MIN_TARGET || rect.height() < MIN_TARGET) {
            throw new AssertionError(profile + ": " + name + " hit box is smaller than 48dp: " + rect);
        }
        if (rect.left < 0f || rect.top < 0f || rect.right > size[0] || rect.bottom > size[1]) {
            throw new AssertionError(profile + ": " + name + " hit box leaves the card: " + rect);
        }
        addNonOverlapping(active, name, rect, profile);
    }

    private static void addNonOverlapping(Map<String, RectF> active, String name, RectF rect, String profile) {
        for (Map.Entry<String, RectF> other : active.entrySet()) {
            if (RectF.intersects(rect, other.getValue())) {
                throw new AssertionError(profile + ": " + name + " " + rect + " overlaps "
                        + other.getKey() + " " + other.getValue());
            }
        }
        active.put(name, rect);
    }
}
