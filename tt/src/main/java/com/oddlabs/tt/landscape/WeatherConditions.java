package com.oddlabs.tt.landscape;

import org.jspecify.annotations.NonNull;

public final class WeatherConditions {
    public static final WeatherConditions DEFAULT = new WeatherConditions(false, Precip.NONE);

    public enum Precip {
        NONE,
        SNOW;

        public static @NonNull Precip fromIndex(int index) {
            Precip[] values = values();
            return index >= 0 && index < values.length ? values[index] : NONE;
        }
    }

    private final boolean night;
    private final @NonNull Precip precip;

    public WeatherConditions(boolean night, @NonNull Precip precip) {
        this.night = night;
        this.precip = precip;
    }

    public boolean isNight() {
        return night;
    }

    public @NonNull Precip getPrecip() {
        return precip;
    }

    public boolean isSnowing() {
        return precip == Precip.SNOW;
    }

    public @NonNull WeatherConditions withNight(boolean night) {
        return new WeatherConditions(night, precip);
    }
}
