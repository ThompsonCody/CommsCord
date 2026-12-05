package com.overdrive.app.location

import java.io.InputStream
import java.io.Reader
import java.util.zip.GZIPInputStream

internal fun readRoadPack(input: InputStream): RoadIndex =
    readRoadPack(GZIPInputStream(input).bufferedReader())

internal fun readRoadPack(input: Reader): RoadIndex =
    input.buffered().useLines { lines ->
        val rows = lines.filter { it.isNotBlank() && !it.startsWith('#') }.iterator()
        require(rows.hasNext()) { "Empty road pack" }
        val header = rows.next().split('\t')
        require(header.size == 5 && header[0] == "commscord-roads-v1") { "Unrecognized road pack" }
        val bounds = MapBounds(header[1].toDouble(), header[2].toDouble(), header[3].toDouble(), header[4].toDouble())
        val segments = buildList {
            while (rows.hasNext()) {
                val row = rows.next().split('\t')
                require(row.size == 6) { "Invalid road segment" }
                val forward = row[4].toInt()
                val backward = row[5].toInt()
                val direction = when {
                    forward < 0 -> RoadDirection.Backward
                    backward < 0 -> RoadDirection.Forward
                    else -> RoadDirection.Both
                }
                add(
                    RoadSegment(
                        start = RoadPoint(row[0].toDouble(), row[1].toDouble()),
                        end = RoadPoint(row[2].toDouble(), row[3].toDouble()),
                        forwardLimitKmh = forward.takeIf { it > 0 },
                        backwardLimitKmh = backward.takeIf { it > 0 },
                        direction = direction,
                    ),
                )
            }
        }
        RoadIndex(bounds, segments)
    }
