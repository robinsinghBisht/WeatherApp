package com.robin.weather.lambda;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

public class WeatherClient {
    private static final String CURRENT_URL = "https://api.openweathermap.org/data/2.5/weather";
    private static final String FORECAST_URL = "https://api.openweathermap.org/data/2.5/forecast";

    // Shared across instances/invocations so connection pools are reused.
    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build();

    private final String apiKey;

    public WeatherClient(String apiKey) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
    }

    /** Returns "imperial" or "metric" (default). */
    public static String normalizeUnit(String unit) {
        return "imperial".equalsIgnoreCase(unit == null ? null : unit.trim()) ? "imperial" : "metric";
    }

    public JSONObject fetchCurrent(String city, String unit) {
        return fetch(CURRENT_URL, city, unit);
    }

    public JSONObject fetchForecast(String city, String unit) {
        return fetch(FORECAST_URL, city, unit);
    }

    private JSONObject fetch(String endpoint, String city, String unit) {
        if (apiKey.isEmpty()) {
            throw new WeatherException(500, "Weather service is not configured");
        }
        if (city == null || city.isBlank()) {
            throw new WeatherException(400, "city query parameter is required");
        }

        HttpUrl baseUrl = HttpUrl.parse(endpoint);
        if (baseUrl == null) {
            throw new WeatherException(500, "Invalid OpenWeather endpoint");
        }

        HttpUrl url = baseUrl.newBuilder()
                .addQueryParameter("q", city.trim())
                .addQueryParameter("units", normalizeUnit(unit))
                .addQueryParameter("appid", apiKey)
                .build();

        Request request = new Request.Builder().url(url).get().build();
        try (Response response = CLIENT.newCall(request).execute()) {
            ResponseBody responseBody = response.body();
            String body = responseBody == null ? "{}" : responseBody.string();

            if (!response.isSuccessful()) {
                throw mapError(response.code(), body);
            }
            return new JSONObject(body);
        } catch (IOException e) {
            throw new WeatherException(502, "Unable to reach weather provider", e);
        } catch (JSONException e) {
            throw new WeatherException(502, "Invalid response from weather provider", e);
        }
    }

    private WeatherException mapError(int upstreamStatus, String body) {
        String message = "OpenWeather request failed";
        try {
            message = new JSONObject(body).optString("message", message);
        } catch (JSONException ignored) {
            // non-JSON error body; keep default message
        }
        switch (upstreamStatus) {
            case 400:
                return new WeatherException(400, message);
            case 404:
                return new WeatherException(404, "City not found");
            case 429:
                return new WeatherException(429, "Weather provider rate limit reached");
            case 401:
                // Don't expose key problems to callers.
                return new WeatherException(502, "Weather provider authentication failed");
            default:
                return new WeatherException(502, message);
        }
    }
}
