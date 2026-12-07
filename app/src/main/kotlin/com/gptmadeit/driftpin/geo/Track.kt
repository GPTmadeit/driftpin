package com.gptmadeit.driftpin.geo

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream

/** A named ordered list of points imported from a file. */
data class Track(val name: String, val points: List<LatLng>) {
    val lengthMeters: Double get() = Geo.pathLength(points)
}

/**
 * Reads GPX (`<trkpt>`/`<rtept>`/`<wpt>`) and KML (`<coordinates>`) tracks. We only want the
 * geometry — a path to walk or drive along — so timestamps and elevation in the file are ignored;
 * Driftpin generates its own realistic timing and altitude when it plays the track.
 */
object TrackReader {

    fun read(input: InputStream, fallbackName: String): Track {
        val bytes = input.readBytes()
        val text = bytes.toString(Charsets.UTF_8)
        val looksKml = text.contains("<kml", ignoreCase = true) || text.contains("<coordinates")
        val points = if (looksKml) parseKml(text) else parseGpx(bytes.inputStream())
        require(points.size >= 2) { "Track has fewer than two points" }
        return Track(fallbackName, points)
    }

    private fun parseGpx(input: InputStream): List<LatLng> {
        val points = ArrayList<LatLng>()
        input.use {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(it, null)
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    val tag = parser.name
                    if (tag == "trkpt" || tag == "rtept" || tag == "wpt") {
                        val lat = parser.getAttributeValue(null, "lat")?.toDoubleOrNull()
                        val lon = parser.getAttributeValue(null, "lon")?.toDoubleOrNull()
                        if (lat != null && lon != null) points += LatLng(lat, lon)
                    }
                }
                event = parser.next()
            }
        }
        return points
    }

    /** KML stores whole paths as "lng,lat,alt lng,lat,alt ...". Note the lng-first order. */
    private fun parseKml(text: String): List<LatLng> {
        val points = ArrayList<LatLng>()
        val blocks = Regex("<coordinates>(.*?)</coordinates>", RegexOption.DOT_MATCHES_ALL)
            .findAll(text)
        for (block in blocks) {
            for (tuple in block.groupValues[1].trim().split(Regex("\\s+"))) {
                val parts = tuple.split(",")
                if (parts.size >= 2) {
                    val lng = parts[0].toDoubleOrNull()
                    val lat = parts[1].toDoubleOrNull()
                    if (lat != null && lng != null) points += LatLng(lat, lng)
                }
            }
        }
        return points
    }
}
