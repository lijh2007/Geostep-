package com.geostep.app.geo

import com.geostep.core.model.LatLng
import org.json.JSONObject
import java.util.Locale

/**
 * 免费在线地形高程客户端：优先请求 Open-Meteo Elevation API，失败时回退 Open-Elevation。
 * 路线点超过 90 个时均匀抽样请求后再按索引线性插值，兼顾响应速度与高程平滑度。
 */
internal class ElevationClient(
    private val userAgent: String = "GeostepPro/1.0 (Android)",
) {
    /**
     * 为路线点获取真实海拔（米）。返回与 [points] 等长的海拔列表。
     */
    suspend fun fetchElevations(points: List<LatLng>): Result<List<Double>> = runCatching {
        require(points.isNotEmpty()) { "路线为空" }
        val maxSamples = 90
        val sampleIndices = if (points.size <= maxSamples) {
            points.indices.toList()
        } else {
            val indices = ArrayList<Int>(maxSamples)
            val last = points.lastIndex
            for (i in 0 until maxSamples) {
                indices += (i.toDouble() * last / (maxSamples - 1)).toInt()
            }
            indices.distinct()
        }
        val sampledPts = sampleIndices.map { points[it] }
        val sampledAlt = geoDeadline(10_000L, "获取地形高程超时，已回退本地地形模型") {
            runCatching { fetchFromOpenMeteo(sampledPts) }
                .recoverCatching { fetchFromOpenElevation(sampledPts) }
                .getOrThrow()
        }
        check(sampledAlt.size == sampledPts.size) { "高程返回数量不匹配" }
        interpolateBack(points.size, sampleIndices, sampledAlt)
    }

    private suspend fun fetchFromOpenMeteo(points: List<LatLng>): List<Double> {
        val lats = points.joinToString(",") { "%.5f".format(Locale.US, it.lat) }
        val lngs = points.joinToString(",") { "%.5f".format(Locale.US, it.lng) }
        val url = "https://api.open-meteo.com/v1/elevation?latitude=$lats&longitude=$lngs"
        val body = GeoHttp.get(url, userAgent, connectTimeoutMs = 4_500, readTimeoutMs = 5_000)
        val arr = JSONObject(body).getJSONArray("elevation")
        return List(arr.length()) { idx ->
            val v = arr.optDouble(idx, Double.NaN)
            check(v.isFinite()) { "Open-Meteo 返回了无效海拔" }
            v.coerceIn(-500.0, 9000.0)
        }
    }

    private suspend fun fetchFromOpenElevation(points: List<LatLng>): List<Double> {
        val locations = points.joinToString("|") {
            "%.5f,%.5f".format(Locale.US, it.lat, it.lng)
        }
        val url = "https://api.open-elevation.com/api/v1/lookup?locations=$locations"
        val body = GeoHttp.get(url, userAgent, connectTimeoutMs = 4_500, readTimeoutMs = 5_500)
        val arr = JSONObject(body).getJSONArray("results")
        return List(arr.length()) { idx ->
            val v = arr.getJSONObject(idx).optDouble("elevation", Double.NaN)
            check(v.isFinite()) { "Open-Elevation 返回了无效海拔" }
            v.coerceIn(-500.0, 9000.0)
        }
    }

    private fun interpolateBack(totalCount: Int, sampleIndices: List<Int>, sampledAlt: List<Double>): List<Double> {
        if (sampleIndices.size == totalCount) return sampledAlt
        val out = DoubleArray(totalCount)
        for (k in 0 until sampleIndices.lastIndex) {
            val i0 = sampleIndices[k]
            val i1 = sampleIndices[k + 1]
            val v0 = sampledAlt[k]
            val v1 = sampledAlt[k + 1]
            val span = (i1 - i0).coerceAtLeast(1)
            for (i in i0..i1) {
                val t = (i - i0).toDouble() / span
                out[i] = v0 + (v1 - v0) * t
            }
        }
        return out.toList()
    }
}
