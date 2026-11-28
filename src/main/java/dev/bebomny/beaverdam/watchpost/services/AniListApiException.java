package dev.bebomny.beaverdam.watchpost.services;

public class AniListApiException extends RuntimeException {

    public AniListApiException(String message, Throwable cause) {
        super(message, cause);
    }

    public AniListApiException(String message) {
        super(message);
    }
}
