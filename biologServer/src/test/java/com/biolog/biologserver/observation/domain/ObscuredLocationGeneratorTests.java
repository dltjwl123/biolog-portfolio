package com.biolog.biologserver.observation.domain;

import org.junit.jupiter.api.Test;

import java.security.SecureRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ObscuredLocationGeneratorTests {
    private static final double EARTH_RADIUS_METERS = 6_371_008.8;

    @Test
    void generatesIndependentOffsetsWithinTwoKilometers() {
        ObscuredLocationGenerator generator = new ObscuredLocationGenerator(
                new FixedSecureRandom(0.0, 1.0)
        );

        ObscuredLocationGenerator.Location location = generator.generate(37.5, 127.0);

        double northMeters = Math.toRadians(location.latitude() - 37.5)
                * EARTH_RADIUS_METERS;
        double eastMeters = Math.toRadians(location.longitude() - 127.0)
                * EARTH_RADIUS_METERS
                * Math.cos(Math.toRadians(37.5));
        assertEquals(-2_000.0, northMeters, 0.001);
        assertEquals(2_000.0, eastMeters, 0.001);
    }

    private static final class FixedSecureRandom extends SecureRandom {
        private final double[] values;
        private int index;

        private FixedSecureRandom(double... values) {
            this.values = values;
        }

        @Override
        public double nextDouble() {
            return values[index++];
        }
    }
}
