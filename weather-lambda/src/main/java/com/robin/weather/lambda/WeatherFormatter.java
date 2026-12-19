package com.robin.weather.lambda;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class WeatherFormatter {
    private static final String[] DIRECTIONS = {
            "N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE",
            "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW"
    };

    public Map<String, Object> toCurrentResponse(JSONObject weather, String unit) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("city", weather.optString("name"));
        response.put("country", object(weather, "sys").optString("country"));
        response.put("main", object(weather, "main").toMap());
        response.put("wind", object(weather, "wind").toMap());
        response.put("weather", array(weather, "weather").toList());
        response.put("unit", unit);
        return response;
    }

    public Map<String, Object> toDetailsResponse(JSONObject weather, String unit) {
        JSONObject main = object(weather, "main");
        JSONObject wind = object(weather, "wind");
        JSONObject sys = object(weather, "sys");
        JSONObject coord = object(weather, "coord");
        JSONObject weatherInfo = array(weather, "weather").optJSONObject(0);
        if (weatherInfo == null) {
            weatherInfo = new JSONObject();
        }

        int deg = wind.optInt("deg", 0);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("city", weather.optString("name"));
        response.put("country", sys.optString("country"));
        // optDouble without a default returns NaN, which org.json refuses to serialize.
        response.put("temperature", main.optDouble("temp", 0));
        response.put("feelsLike", main.optDouble("feels_like", 0));
        response.put("tempMin", main.optDouble("temp_min", 0));
        response.put("tempMax", main.optDouble("temp_max", 0));
        response.put("pressure", main.optInt("pressure", 0));
        response.put("humidity", main.optInt("humidity", 0));
        response.put("windSpeed", wind.optDouble("speed", 0));
        response.put("windDegree", deg);
        response.put("windDirection", convertDegreeToCardinalDirection(deg));
        response.put("visibility", weather.optInt("visibility", 0));
        response.put("clouds", object(weather, "clouds").optInt("all", 0));
        response.put("description", weatherInfo.optString("description", "No description"));
        response.put("icon", weatherInfo.optString("icon", "01d"));
        response.put("sunrise", sys.optLong("sunrise", 0));
        response.put("sunset", sys.optLong("sunset", 0));
        response.put("observedAt", weather.optLong("dt", 0));
        response.put("timezone", weather.optInt("timezone", 0));
        response.put("lat", coord.optDouble("lat", 0));
        response.put("lon", coord.optDouble("lon", 0));
        response.put("unit", unit);
        return response;
    }

    public List<Map<String, Object>> toForecastResponse(JSONObject forecast) {
        List<Map<String, Object>> items = new ArrayList<>();
        JSONArray list = array(forecast, "list");
        for (int i = 0; i < Math.min(list.length(), 8); i++) {
            JSONObject item = list.optJSONObject(i);
            if (item == null) {
                continue;
            }
            JSONObject main = object(item, "main");
            JSONObject wind = object(item, "wind");
            JSONObject rain = object(item, "rain");
            JSONObject info = array(item, "weather").optJSONObject(0);
            if (info == null) {
                info = new JSONObject();
            }

            Map<String, Object> mapped = new LinkedHashMap<>();
            mapped.put("timestamp", item.optLong("dt", 0));
            mapped.put("temperature", main.optDouble("temp", 0));
            mapped.put("feelsLike", main.optDouble("feels_like", 0));
            mapped.put("humidity", main.optInt("humidity", 0));
            mapped.put("windSpeed", wind.optDouble("speed", 0));
            mapped.put("rainChance", item.optDouble("pop", 0) * 100);
            mapped.put("rainVolume", rain.optDouble("3h", 0));
            mapped.put("description", info.optString("description", "No description"));
            mapped.put("icon", info.optString("icon", "01d"));
            items.add(mapped);
        }
        return items;
    }

    public String convertDegreeToCardinalDirection(int directionInDegrees) {
        // floorMod handles negative degrees; the outer % 16 wraps 360° back to N.
        int normalized = Math.floorMod(directionInDegrees, 360);
        int index = (int) Math.round(normalized / 22.5) % 16;
        return DIRECTIONS[index];
    }

    private JSONObject object(JSONObject parent, String key) {
        JSONObject value = parent.optJSONObject(key);
        return value == null ? new JSONObject() : value;
    }

    private JSONArray array(JSONObject parent, String key) {
        JSONArray value = parent.optJSONArray(key);
        return value == null ? new JSONArray() : value;
    }
}
