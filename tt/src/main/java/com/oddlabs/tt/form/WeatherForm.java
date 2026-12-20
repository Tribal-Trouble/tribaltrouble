package com.oddlabs.tt.form;

import com.oddlabs.tt.gui.CancelButton;
import com.oddlabs.tt.gui.FocusDirection;
import com.oddlabs.tt.gui.Form;
import com.oddlabs.tt.gui.HorizButton;
import com.oddlabs.tt.gui.Label;
import com.oddlabs.tt.gui.OKButton;
import com.oddlabs.tt.gui.RadioButton;
import com.oddlabs.tt.gui.RadioButtonGroup;
import com.oddlabs.tt.gui.Skin;
import com.oddlabs.tt.landscape.WeatherConditions;
import com.oddlabs.tt.util.Utils;
import org.jspecify.annotations.NonNull;

import java.util.ResourceBundle;

import static com.oddlabs.tt.gui.Placement.BOTTOM_LEFT;
import static com.oddlabs.tt.gui.Placement.BOTTOM_RIGHT;
import static com.oddlabs.tt.gui.Placement.LEFT_MID;
import static com.oddlabs.tt.gui.Placement.RIGHT_MID;

public final class WeatherForm extends Form {
    private static final int BUTTON_WIDTH = 100;
    private static final int LABEL_WIDTH = 140;
    private static final ResourceBundle bundle = ResourceBundle.getBundle(TerrainMenu.class.getName());

    @FunctionalInterface
    public interface Listener {
        void applied(@NonNull WeatherConditions weather);
    }

    private final @NonNull Listener listener;
    private final @NonNull RadioButton rb_day;
    private final @NonNull RadioButton rb_night;
    private final @NonNull RadioButton @NonNull [] rb_rain;

    public WeatherForm(@NonNull WeatherConditions current, @NonNull Listener listener) {
        super(i18n("weather_caption"));
        this.listener = listener;

        Label label_time_of_day = new Label(i18n("time_of_day"), Skin.getSkin().getEditFont(), LABEL_WIDTH);
        RadioButtonGroup group_time_of_day = new RadioButtonGroup();
        rb_day = new RadioButton(!current.isNight(), group_time_of_day, i18n("day"));
        rb_night = new RadioButton(current.isNight(), group_time_of_day, i18n("night"));

        Label label_rain = new Label(i18n("rain"), Skin.getSkin().getEditFont(), LABEL_WIDTH);
        RadioButtonGroup group_rain = new RadioButtonGroup();
        WeatherConditions.Rain[] rains = WeatherConditions.Rain.values();
        rb_rain = new RadioButton[rains.length];
        for (int i = 0; i < rains.length; i++) {
            rb_rain[i] = new RadioButton(rains[i] == current.getRain(), group_rain, rainName(rains[i]));
        }

        HorizButton button_ok = new OKButton(BUTTON_WIDTH);
        button_ok.addMouseClickListener((_, _, _, _) -> submit());
        HorizButton button_cancel = new CancelButton(BUTTON_WIDTH);
        button_cancel.addMouseClickListener((_, _, _, _) -> this.cancel());

        addChild(label_time_of_day);
        addChild(rb_day);
        addChild(rb_night);
        addChild(label_rain);
        for (RadioButton rb : rb_rain) {
            addChild(rb);
        }
        addChild(button_ok);
        addChild(button_cancel);

        label_time_of_day.place();
        rb_day.place(label_time_of_day, RIGHT_MID);
        rb_night.place(rb_day, RIGHT_MID);
        label_rain.place(label_time_of_day, BOTTOM_LEFT);
        rb_rain[0].place(label_rain, RIGHT_MID);
        for (int i = 1; i < rb_rain.length; i++) {
            rb_rain[i].place(rb_rain[i - 1], RIGHT_MID);
        }
        button_cancel.place(rb_rain[rb_rain.length - 1], BOTTOM_RIGHT, Skin.getSkin().getFormData().sectionSpacing());
        button_ok.place(button_cancel, LEFT_MID);

        compileCanvas();
        centerPos();
    }

    private static @NonNull String i18n(@NonNull String key, @NonNull Object @NonNull... args) {
        return Utils.getBundleString(bundle, key, args);
    }

    public static @NonNull String rainName(WeatherConditions.@NonNull Rain rain) {
        return switch (rain) {
            case NONE -> i18n("rain_none");
            case LIGHT -> i18n("rain_light");
            case HEAVY -> i18n("rain_heavy");
        };
    }

    public static @NonNull String summary(@NonNull WeatherConditions weather) {
        return i18n("weather_summary", i18n(weather.isNight() ? "night" : "day"), rainName(weather.getRain()));
    }

    @Override
    public void setFocus(@NonNull FocusDirection direction) {
        if (direction == FocusDirection.BACKWARD) {
            super.setFocus(direction);
        } else {
            (rb_night.isMarked() ? rb_night : rb_day).setFocus(direction);
        }
    }

    private void submit() {
        remove();
        WeatherConditions.Rain rain = WeatherConditions.Rain.NONE;
        for (int i = 0; i < rb_rain.length; i++) {
            if (rb_rain[i].isMarked()) {
                rain = WeatherConditions.Rain.fromIndex(i);
            }
        }
        listener.applied(new WeatherConditions(rb_night.isMarked(), rain));
    }
}
