package com.robin.weather.lambda;

/** Error that carries the HTTP status code the Lambda should return. */
public class WeatherException extends RuntimeException {
    private final int statusCode;

    public WeatherException(int statusCode, String message) {
        super(message);
        this.statusCode = statusCode;
    }

    public WeatherException(int statusCode, String message, Throwable cause) {
        super(message, cause);
        this.statusCode = statusCode;
    }

    public int getStatusCode() {
        return statusCode;
    }
}
