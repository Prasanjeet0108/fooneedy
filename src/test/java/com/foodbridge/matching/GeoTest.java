package com.foodbridge.matching;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class GeoTest {

    @Test
    void londonToParisIsAbout344Km() {
        double km = Geo.haversineKm(51.5074, -0.1278, 48.8566, 2.3522);
        assertThat(km).isCloseTo(343.6, within(1.0));
    }

    @Test
    void samePointIsZero() {
        assertThat(Geo.haversineKm(12.97, 77.59, 12.97, 77.59)).isZero();
    }

    @Test
    void distanceIsSymmetric() {
        double ab = Geo.haversineKm(12.9716, 77.5946, 13.0358, 77.5970);
        double ba = Geo.haversineKm(13.0358, 77.5970, 12.9716, 77.5946);
        assertThat(ab).isCloseTo(ba, within(1e-9));
    }
}
