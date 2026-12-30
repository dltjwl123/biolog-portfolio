package com.biolog.biologserver.identification.exception;

public abstract sealed class PlantNetException extends RuntimeException
        permits PlantNetException.Configuration,
        PlantNetException.NoPlantFound,
        PlantNetException.QuotaExceeded,
        PlantNetException.Unavailable {
    protected PlantNetException(String message) {
        super(message);
    }

    protected PlantNetException(String message, Throwable cause) {
        super(message, cause);
    }

    public static final class Configuration extends PlantNetException {
        public Configuration(String message) {
            super(message);
        }
    }

    public static final class NoPlantFound extends PlantNetException {
        public NoPlantFound() {
            super("사진에서 식물을 식별하지 못했습니다.");
        }
    }

    public static final class QuotaExceeded extends PlantNetException {
        private final String retryAfter;

        public QuotaExceeded(String retryAfter) {
            super("오늘 사용할 수 있는 식물 동정 요청을 모두 사용했습니다.");
            this.retryAfter = retryAfter;
        }

        public String retryAfter() {
            return retryAfter;
        }
    }

    public static final class Unavailable extends PlantNetException {
        public Unavailable(String message) {
            super(message);
        }

        public Unavailable(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
