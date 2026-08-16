package com.qcby.agent.tool.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qcby.agent.enums.ToolCategory;
import com.qcby.agent.tool.Tool;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * 天气查询工具
 *
 * 使用 Open-Meteo 免费 API（无需 API key，无请求限制）
 *   1. 通过 geocoding API 把城市名转成经纬度
 *   2. 通过 forecast API 查询当前天气
 *
 * 示例：
 *   get_weather("Beijing") → 返回北京当前温度、湿度、风速等
 */
@Slf4j
@Component
public class WeatherTool {

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private final ObjectMapper mapper = new ObjectMapper();

    @Tool(name = "get_weather",
          description = "查询指定城市的当前天气。返回温度、湿度、风速、天气状况等信息。例如: 'Beijing', 'Shanghai', 'New York'",
          category = ToolCategory.HTTP)
    public String getWeather(String city) {
        log.info("Weather query: city='{}'", city);

        if (city == null || city.isBlank()) {
            return "Error: city name is required";
        }

        try {
            // Step 1: 城市名 → 经纬度
            String encodedCity = URLEncoder.encode(city.trim(), StandardCharsets.UTF_8);
            String geocodeUrl = "https://geocoding-api.open-meteo.com/v1/search?name=" + encodedCity + "&count=1&language=zh";

            HttpRequest geoReq = HttpRequest.newBuilder()
                    .uri(URI.create(geocodeUrl))
                    .timeout(Duration.ofSeconds(10))
                    .GET()
                    .build();

            HttpResponse<String> geoResp = httpClient.send(geoReq, HttpResponse.BodyHandlers.ofString());
            if (geoResp.statusCode() != 200) {
                return "Error: geocoding failed (status " + geoResp.statusCode() + ")";
            }

            JsonNode geoJson = mapper.readTree(geoResp.body());
            JsonNode results = geoJson.path("results");
            if (!results.isArray() || results.isEmpty()) {
                return "Error: city '" + city + "' not found";
            }

            JsonNode cityInfo = results.get(0);
            double lat = cityInfo.path("latitude").asDouble();
            double lon = cityInfo.path("longitude").asDouble();
            String cityName = cityInfo.path("name").asText();
            String country = cityInfo.path("country").asText("");

            // Step 2: 经纬度 → 天气
            String weatherUrl = String.format(
                    "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
                    "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m,wind_direction_10m",
                    lat, lon);

            HttpRequest weatherReq = HttpRequest.newBuilder()
                    .uri(URI.create(weatherUrl))
                    .timeout(Duration.ofSeconds(10))
                    .GET()
                    .build();

            HttpResponse<String> weatherResp = httpClient.send(weatherReq, HttpResponse.BodyHandlers.ofString());
            if (weatherResp.statusCode() != 200) {
                return "Error: weather API failed (status " + weatherResp.statusCode() + ")";
            }

            JsonNode weatherJson = mapper.readTree(weatherResp.body());
            JsonNode current = weatherJson.path("current");

            double temp = current.path("temperature_2m").asDouble();
            int humidity = current.path("relative_humidity_2m").asInt();
            double feelsLike = current.path("apparent_temperature").asDouble();
            int weatherCode = current.path("weather_code").asInt();
            double windSpeed = current.path("wind_speed_10m").asDouble();
            int windDir = current.path("wind_direction_10m").asInt();

            String weatherDesc = describeWeatherCode(weatherCode);
            String windDirDesc = describeWindDirection(windDir);

            StringBuilder sb = new StringBuilder();
            sb.append("Weather for ").append(cityName).append(", ").append(country).append(":\n");
            sb.append("- Temperature: ").append(String.format("%.1f", temp)).append("°C\n");
            sb.append("- Feels like: ").append(String.format("%.1f", feelsLike)).append("°C\n");
            sb.append("- Condition: ").append(weatherDesc).append("\n");
            sb.append("- Humidity: ").append(humidity).append("%\n");
            sb.append("- Wind: ").append(String.format("%.1f", windSpeed)).append(" km/h ").append(windDirDesc).append("\n");

            log.info("Weather result: {} - {}°C, {}", cityName, String.format("%.1f", temp), weatherDesc);
            return sb.toString();

        } catch (Exception e) {
            log.error("Weather query failed: {}", e.getMessage(), e);
            return "Error: " + e.getMessage();
        }
    }

    /** WMO 天气代码 → 描述 */
    private String describeWeatherCode(int code) {
        return switch (code) {
            case 0 -> "Clear sky";
            case 1, 2, 3 -> "Partly cloudy";
            case 45, 48 -> "Foggy";
            case 51, 53, 55 -> "Drizzle";
            case 61, 63, 65 -> "Rain";
            case 71, 73, 75 -> "Snow";
            case 80, 81, 82 -> "Rain showers";
            case 95 -> "Thunderstorm";
            default -> "Unknown (code=" + code + ")";
        };
    }

    /** 风向角度 → 方位描述 */
    private String describeWindDirection(int degree) {
        String[] dirs = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        int idx = (int) Math.round(degree / 45.0) % 8;
        return dirs[idx];
    }
}
