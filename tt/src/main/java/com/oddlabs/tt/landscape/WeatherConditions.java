package com.oddlabs.tt.landscape;

import org.jspecify.annotations.NonNull;

public final class WeatherConditions {
    public static final WeatherConditions DEFAULT = new WeatherConditions(false, Rain.NONE);

    public enum Rain {
        NONE(0f),
        LIGHT(0.05f),
        HEAVY(1f);

        private final float density;

        Rain(float density) {
            this.density = density;
        }

        public static @NonNull Rain fromIndex(int index) {
            Rain[] values = values();
            return index >= 0 && index < values.length ? values[index] : NONE;
        }
    }

    private final boolean night;
    private final @NonNull Rain rain;

    public WeatherConditions(boolean night, @NonNull Rain rain) {
        this.night = night;
        this.rain = rain;
    }

    public boolean isNight() {
        return night;
    }

    public @NonNull Rain getRain() {
        return rain;
    }

    public boolean isRaining() {
        return rain != Rain.NONE;
    }

    public float getRainDensity() {
        return rain.density;
    }

    public @NonNull WeatherConditions withNight(boolean night) {
        return new WeatherConditions(night, rain);
    }
}
