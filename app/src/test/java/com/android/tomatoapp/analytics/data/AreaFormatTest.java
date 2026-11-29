package com.android.tomatoapp.analytics.data;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class AreaFormatTest {
    @Test
    public void keepsFourDecimalsAndWholeSquareMetres() {
        assertEquals("0.025", AreaFormat.hectares(0.025));
        assertEquals(250L, AreaFormat.squareMetres(0.025));
        assertEquals("0.025 ha / 250 m²", AreaFormat.label(0.025));

        assertEquals("1.5", AreaFormat.hectares(1.5));
        assertEquals(15_000L, AreaFormat.squareMetres(1.5));
        assertEquals("1.5 ha / 15,000 m²", AreaFormat.label(1.5));

        assertEquals("0", AreaFormat.hectares(0));
        assertEquals(0L, AreaFormat.squareMetres(0));
        assertEquals("0 ha / 0 m²", AreaFormat.label(0));

        assertEquals("0.0333", AreaFormat.hectares(0.03333));
        assertEquals(333L, AreaFormat.squareMetres(0.03333));
        assertEquals("0.0333 ha / 333 m²", AreaFormat.label(0.03333));
    }
}
