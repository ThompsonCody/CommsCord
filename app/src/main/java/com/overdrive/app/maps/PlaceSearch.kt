package com.overdrive.app.maps

import android.content.Context
import java.text.Normalizer
import java.util.Locale
import java.util.PriorityQueue
import java.util.zip.GZIPInputStream
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Searches a worldwide directory on the device. The query is never sent to a server. */
internal class PlaceSearch(context: Context) {
    private val assets = context.applicationContext.assets

    suspend fun search(query: String): List<MapPlace> {
        val input = query.trim()
        if (input.length > 100) return emptyList()
        val coordinatePair = coordinates.matchEntire(input)
        if (coordinatePair != null) return listOfNotNull(coordinatePlace(coordinatePair))

        val name = searchKey(input)
        if (name.length < 2) return emptyList()
        val terms = name.split(' ')
        val qualifiedPhrases = (1 until terms.size).map { index ->
            QualifiedPhrase(terms.take(index).joinToString(" "), terms.drop(index))
        }
        val queryWords = SearchWords(name, qualifiedPhrases)

        return withContext(Dispatchers.IO) {
            val best = PriorityQueue(RESULT_LIMIT, ranking.reversed())
            GZIPInputStream(assets.open("places/world.places")).bufferedReader().use { reader ->
                check(reader.readLine() == "commscord-places-v1") { "Unsupported place directory format" }
                var rowNumber = 0
                while (true) {
                    val line = reader.readLine() ?: break
                    if (rowNumber++ % 1024 == 0) ensureActive()
                    val candidate = line.match(queryWords) ?: continue
                    if (best.size < RESULT_LIMIT || ranking.compare(candidate, best.peek()!!) < 0) {
                        if (best.size == RESULT_LIMIT) best.remove()
                        best.add(candidate)
                    }
                }
            }
            best.sortedWith(ranking).map { it.place }
        }
    }

    private fun String.match(query: SearchWords): RankedPlace? {
        val keyEnd = indexOf('\t')
        if (keyEnd < 0) return null
        val keys = substring(0, keyEnd)
        // Most rows can be skipped before allocating field lists or display strings.
        if (!keys.contains(query.firstWord)) return null
        val fields = split('\t', limit = 8)
        if (fields.size != 8) return null
        val aliases = keys.split('|')
        val exact = when {
            aliases.first() == query.name -> 0
            query.name in aliases -> 1
            else -> null
        }
        val rank = exact ?: qualifiedRank(query.qualifiedPhrases, aliases, fields[1])
            ?: when {
                aliases.any { it.startsWith(query.name) } -> 4
                aliases.any { it.contains(" ${query.name}") } -> 5
                else -> return null
            }
        val latitude = fields[6].toDoubleOrNull()?.takeIf { it in -89.8..89.8 } ?: return null
        val longitude = fields[7].toDoubleOrNull()?.takeIf { it in -180.0..180.0 } ?: return null
        val population = fields[2].toIntOrNull() ?: 0
        return RankedPlace(MapPlace(fields[3], fields[4], fields[5], latitude, longitude), rank, population)
    }

    private fun qualifiedRank(phrases: List<QualifiedPhrase>, names: List<String>, area: String): Int? {
        if (phrases.isEmpty()) return null
        val areaWords = area.split(' ')
        var rank: Int? = null
        for ((name, qualifiers) in phrases) {
            if (!qualifiers.all { qualifier -> areaWords.any { word -> word.startsWith(qualifier) } }) continue
            if (name in names) return 2
            if (names.any { it.startsWith(name) }) rank = 3
        }
        return rank
    }

    private data class QualifiedPhrase(val name: String, val qualifiers: List<String>)
    private data class SearchWords(val name: String, val qualifiedPhrases: List<QualifiedPhrase>) {
        val firstWord = name.substringBefore(' ')
    }
    private data class RankedPlace(val place: MapPlace, val rank: Int, val population: Int)

    private companion object {
        const val RESULT_LIMIT = 16
        val ranking = compareBy<RankedPlace> { it.rank }
            .thenByDescending { it.population }
            .thenBy { it.place.name }
            .thenBy { it.place.id }
        val coordinates = Regex("([+-]?\\d{1,3}(?:\\.\\d+)?)\\s*,\\s*([+-]?\\d{1,3}(?:\\.\\d+)?)")
        val marks = Regex("\\p{M}+")
        val separators = Regex("[^\\p{L}\\p{N}]+")

        fun searchKey(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFKD)
            .replace(marks, "")
            .lowercase(Locale.ROOT)
            .replace(separators, " ")
            .trim()

        fun coordinatePlace(match: MatchResult): MapPlace? {
            val latitude = match.groupValues[1].toDoubleOrNull()?.takeIf { it in -89.8..89.8 } ?: return null
            val longitude = match.groupValues[2].toDoubleOrNull()?.takeIf { it in -180.0..180.0 } ?: return null
            val latUnits = (latitude * 100_000).roundToInt()
            val lonUnits = (longitude * 100_000).roundToInt()
            val centerLat = latUnits / 100_000.0
            val centerLon = lonUnits / 100_000.0
            return MapPlace(
                id = "point_${latUnits}_${lonUnits}",
                name = String.format(Locale.ROOT, "%.5f, %.5f", centerLat, centerLon),
                detail = "Custom center",
                latitude = centerLat,
                longitude = centerLon,
            )
        }
    }
}
