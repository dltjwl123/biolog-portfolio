package com.biolog.biologserver.observation.domain;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;

@Component
public class ObscuredLocationGenerator {
    static final double MAX_OFFSET_METERS = 2_000.0;
    private static final double EARTH_RADIUS_METERS = 6_371_008.8;
    private static final double MIN_LONGITUDE_COSINE = 1.0e-12;

    private final SecureRandom secureRandom;

    public ObscuredLocationGenerator() {
        this(new SecureRandom());
    }

    ObscuredLocationGenerator(SecureRandom secureRandom) {
        this.secureRandom = secureRandom;
    }

    public Location generate(double latitude, double longitude) {
        double northMeters = randomOffset();
        double eastMeters = randomOffset();
        double latitudeRadians = Math.toRadians(latitude);
        double obscuredLatitude = latitude
                + Math.toDegrees(northMeters / EARTH_RADIUS_METERS);
        double longitudeCosine = Math.max(
                Math.abs(Math.cos(latitudeRadians)),
                MIN_LONGITUDE_COSINE
        );
        double obscuredLongitude = longitude
                + Math.toDegrees(eastMeters / (EARTH_RADIUS_METERS * longitudeCosine));
        return new Location(
                Math.max(-90.0, Math.min(90.0, obscuredLatitude)),
                normalizeLongitude(obscuredLongitude)
        );
    }

    private double randomOffset() {
        return (secureRandom.nextDouble() * 2.0 - 1.0) * MAX_OFFSET_METERS;
    }

    private double normalizeLongitude(double longitude) {
        double normalized = (longitude + 180.0) % 360.0;
        if (normalized < 0.0) {
            normalized += 360.0;
        }
        return normalized - 180.0;
    }

    public record Location(double latitude, double longitude) {
    }
}
