package com.android.tomatoapp.analytics.data;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

/**
 * Prints a stored hectare area without rounding it down to two decimals.
 */
public final class AreaFormat {

    private AreaFormat() { }

    /** "0.025 ha / 250 m²" */
    public static String label(double ha) {
        return hectares(ha) + " ha / " + String.format(Locale.US, "%,d", squareMetres(ha)) + " m²";
    }

    /** Hectares with at most four decimals and trailing zeros removed. */
    public static String hectares(double ha) {
        if (Double.isNaN(ha) || Double.isInfinite(ha)) return "0";
        String text = BigDecimal.valueOf(ha)
                .setScale(4, RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString();
        return "-0".equals(text) ? "0" : text;
    }

    /** Whole square metres. One hectare is 10,000 m². */
    public static long squareMetres(double ha) {
        if (Double.isNaN(ha) || Double.isInfinite(ha)) return 0L;
        return BigDecimal.valueOf(ha)
                .multiply(BigDecimal.valueOf(10_000L))
                .setScale(0, RoundingMode.HALF_UP)
                .longValue();
    }
}
