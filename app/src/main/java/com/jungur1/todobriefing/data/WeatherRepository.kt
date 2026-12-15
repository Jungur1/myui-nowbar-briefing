package com.jungur1.todobriefing.data

import com.jungur1.todobriefing.model.WeatherInfo
import com.jungur1.todobriefing.model.WeatherRegion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

/**
 * API 키 없이 사용할 수 있는 Open-Meteo 기반 경량 날씨 조회기.
 * 외부 브리핑 JSON에 weather 필드가 없을 때 기기에서 오늘 날씨를 보완한다.
 */
object WeatherRepository {

    suspend fun fetchTodayWeather(
        region: WeatherRegion,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<WeatherInfo> = fetchTodayWeather(region.latitude, region.longitude, region.label, nowMillis)

    suspend fun fetchTodayWeather(
        latitude: Double,
        longitude: Double,
        label: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<WeatherInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val urlStr = "https://api.open-meteo.com/v1/forecast" +
                "?latitude=$latitude&longitude=$longitude" +
                "&current=temperature_2m,weather_code" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                "&hourly=precipitation_probability" +
                "&timezone=Asia%2FSeoul&forecast_days=1"

            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("User-Agent", "TodoBriefing/1.0")
            }

            try {
                if (conn.responseCode !in 200..299) {
                    error("날씨 서버 응답 오류 (HTTP ${conn.responseCode})")
                }
                val raw = conn.inputStream.bufferedReader().use { it.readText() }
                val root = JSONObject(raw)
                val current = root.optJSONObject("current")
                val daily = root.optJSONObject("daily")

                val currentTemp = current?.optDouble("temperature_2m", Double.NaN)
                    ?.takeIf { !it.isNaN() }?.roundToInt()
                val weatherCode = current?.optInt("weather_code", -1) ?: -1

                val maxTemp = daily?.optJSONArray("temperature_2m_max")
                    ?.optDouble(0, Double.NaN)?.takeIf { !it.isNaN() }?.roundToInt()
                val minTemp = daily?.optJSONArray("temperature_2m_min")
                    ?.optDouble(0, Double.NaN)?.takeIf { !it.isNaN() }?.roundToInt()
                val precipProb = daily?.optJSONArray("precipitation_probability_max")
                    ?.optInt(0, -1)?.takeIf { it >= 0 }
                // 일 최대값이 어느 시간대인지 함께 보여줘 "지금 100%"로 오해하지 않게 한다.
                val hourlyProbs = root.optJSONObject("hourly")
                    ?.optJSONArray("precipitation_probability")
                val hourlyTimes = root.optJSONObject("hourly")?.optJSONArray("time")
                var peakHour: Int? = null
                if (hourlyProbs != null && precipProb != null) {
                    for (i in 0 until hourlyProbs.length()) {
                        if (hourlyProbs.optInt(i, -1) >= precipProb) {
                            peakHour = hourlyTimes?.optString(i)
                                ?.substringAfter('T')?.substringBefore(':')?.toIntOrNull()
                            break
                        }
                    }
                }
                val precipLabel = if (peakHour != null) {
                    "강수 확률 최대 ${precipProb}% (${peakHour}시부터)"
                } else {
                    "강수 확률 최대 ${precipProb}%"
                }

                val dailyCode = daily?.optJSONArray("weather_code")?.optInt(0, -1) ?: -1

                val condition = describeWmoCode(weatherCode)
                val rainExpected = isPrecipitationCode(dailyCode) || isPrecipitationCode(weatherCode)
                val detail = buildString {
                    if (rainExpected && dailyCode >= 0 && dailyCode != weatherCode) {
                        append("오늘 ${describeWmoCode(dailyCode)} 예보")
                        if (precipProb != null) append(" · $precipLabel")
                    } else if (precipProb != null && precipProb >= 30) {
                        append(precipLabel)
                    } else if (minTemp != null && maxTemp != null && (maxTemp - minTemp) >= 10) {
                        append("일교차가 커서 겉옷을 챙기면 좋아요")
                    } else {
                        append("오늘 외출 전 기온을 확인하세요")
                    }
                }

                WeatherInfo(
                    locationName = label,
                    conditionText = condition,
                    currentTempC = currentTemp,
                    minTempC = minTemp,
                    maxTempC = maxTemp,
                    detail = detail,
                    updatedAtMillis = nowMillis,
                    sourceLabel = "Open-Meteo",
                    precipitationProbability = precipProb,
                    rainExpected = rainExpected
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    /** WMO 코드가 비·눈·소나기·뇌우 등 강수 계열인지 */
    internal fun isPrecipitationCode(code: Int): Boolean = code in 51..67 || code in 71..86 || code in 95..99

    internal fun describeWmoCode(code: Int): String {
        return when (code) {
            0 -> "맑음"
            1 -> "대체로 맑음"
            2 -> "구름 조금"
            3 -> "흐림"
            45, 48 -> "안개"
            51, 53, 55, 56, 57 -> "이슬비"
            61, 63, 65, 66, 67 -> "비"
            71, 73, 75, 77 -> "눈"
            80, 81, 82 -> "소나기"
            85, 86 -> "눈소나기"
            95, 96, 99 -> "천둥번개"
            else -> "날씨 정보"
        }
    }
}
