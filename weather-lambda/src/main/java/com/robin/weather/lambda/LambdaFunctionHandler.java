package com.robin.weather.lambda;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestStreamHandler;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

public class LambdaFunctionHandler implements RequestStreamHandler {
    private final WeatherClient weatherClient;
    private final WeatherFormatter formatter = new WeatherFormatter();

    public LambdaFunctionHandler() {
        String apiKey = System.getenv("OPENWEATHERMAP_API_KEY");
        if (apiKey == null || apiKey.isBlank()) {
            apiKey = System.getProperty("openweathermap.api.key", "");
        }
        this.weatherClient = new WeatherClient(apiKey);
    }

    @Override
    public void handleRequest(InputStream inputStream, OutputStream outputStream, Context context)
            throws IOException {
        try {
            String rawInput = new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
            JSONObject event = rawInput.isBlank() ? new JSONObject() : new JSONObject(rawInput);

            String method = event.optJSONObject("requestContext") == null ? "" :
                    event.getJSONObject("requestContext").optJSONObject("http") == null ? "" :
                            event.getJSONObject("requestContext").getJSONObject("http").optString("method", "");
            if ("OPTIONS".equalsIgnoreCase(method)) {
                writeJson(outputStream, 204, new LinkedHashMap<String, Object>());
                return;
            }

            String path = normalizePath(event.optString("rawPath", "/"));
            if (context != null) {
                context.getLogger().log("Incoming method=" + method + " rawPath=" + path);
            }

            Map<String, String> query = parseQuery(event.optString("rawQueryString", ""));
            String city = query.getOrDefault("city", "");
            String unit = WeatherClient.normalizeUnit(query.get("unit"));

            String route = extractWeatherRoute(path);
            Map<String, Object> payload;

            if ("current".equals(route)) {
                payload = formatter.toCurrentResponse(weatherClient.fetchCurrent(city, unit), unit);
            } else if ("details".equals(route)) {
                payload = formatter.toDetailsResponse(weatherClient.fetchCurrent(city, unit), unit);
            } else if ("overview".equals(route)) {
                JSONObject current = weatherClient.fetchCurrent(city, unit);
                JSONObject forecast = weatherClient.fetchForecast(city, unit);
                payload = new LinkedHashMap<>();
                payload.put("current", formatter.toDetailsResponse(current, unit));
                payload.put("forecast", formatter.toForecastResponse(forecast));
            } else {
                writeJson(outputStream, 404, Map.of("error", "Not found: " + path));
                return;
            }

            writeJson(outputStream, 200, payload);
        } catch (WeatherException e) {
            writeJson(outputStream, e.getStatusCode(), Map.of("error", e.getMessage()));
        } catch (Exception e) {
            if (context != null) {
                context.getLogger().log("Unhandled error: " + e);
            }
            writeJson(outputStream, 500, Map.of("error", "Internal server error"));
        }
    }

    private String extractWeatherRoute(String path) {
        for (String route : new String[]{"current", "details", "overview"}) {
            if (path.endsWith("/api/weather/" + route) || path.endsWith("/weather/" + route)) {
                return route;
            }
        }
        return null;
    }

    private String normalizePath(String path) {
        if (path == null || path.isEmpty()) {
            return "/";
        }
        return path.length() > 1 && path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
    }

    private Map<String, String> parseQuery(String rawQuery) {
        Map<String, String> params = new HashMap<>();
        if (rawQuery == null || rawQuery.isBlank()) {
            return params;
        }
        for (String pair : rawQuery.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int idx = pair.indexOf('=');
            String rawKey = idx >= 0 ? pair.substring(0, idx) : pair;
            String rawValue = idx >= 0 ? pair.substring(idx + 1) : "";
            if (rawKey.isEmpty()) {
                continue;
            }
            params.put(
                    URLDecoder.decode(rawKey, StandardCharsets.UTF_8),
                    URLDecoder.decode(rawValue, StandardCharsets.UTF_8));
        }
        return params;
    }

    private void writeJson(OutputStream outputStream, int statusCode, Map<String, ?> body) throws IOException {
        JSONObject response = new JSONObject();
        response.put("statusCode", statusCode);
        response.put("headers", new JSONObject(Map.of(
                "Content-Type", "application/json",
                "Access-Control-Allow-Origin", "*",
                "Access-Control-Allow-Methods", "GET,OPTIONS"
        )));
        response.put("body", new JSONObject(body).toString());
        response.put("isBase64Encoded", false);

        outputStream.write(response.toString().getBytes(StandardCharsets.UTF_8));
        outputStream.flush();
    }
}