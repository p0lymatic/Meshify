package com.polymatic.meshify.ui.screens

import com.polymatic.meshify.map.GeoPoint
import com.polymatic.meshify.mesh.Contact
import kotlin.math.*

internal fun clusterCenter(group: List<Contact>): GeoPoint {
    val origin = group.first().longitude
    val offsets = group.map { (it.longitude - origin + 180).mod(360.0) - 180 }
    val longitude = origin + (offsets.min() + offsets.max()) / 2
    return GeoPoint(
        (group.minOf { it.latitude } + group.maxOf { it.latitude }) / 2,
        (longitude + 180).mod(360.0) - 180,
    )
}

internal fun splitZoom(group: List<Contact>, zoom: Int, limit: Int, radius: Float): Int? =
    (zoom + 1..limit).firstOrNull { clusterContacts(group, it, radius).size > 1 }

// Group projected markers by proximity to an anchor. Wrapping keeps neighbors across 180° together.
internal fun clusterContacts(contacts: List<Contact>, zoom: Int, radius: Float): List<List<Contact>> {
    val world = 256 * 2.0.pow(zoom)
    val cellsPerAxis = maxOf(1, floor(world / radius).toInt())
    val cellSize = world / cellsPerAxis
    val buckets = mutableMapOf<Pair<Int, Int>, MutableList<ClusterAnchor>>()
    val clusters = mutableListOf<ClusterAnchor>()
    for (contact in contacts) {
        val x = ((contact.longitude + 180) / 360 * world).mod(world)
        val sine = sin(Math.toRadians(contact.latitude.coerceIn(-85.051128, 85.051128)))
        val y = (.5 - ln((1 + sine) / (1 - sine)) / (4 * PI)) * world
        val column = (x / cellSize).toInt()
        val row = (y / cellSize).toInt()
        val nearby = (-1..1).asSequence().flatMap { dx ->
            (-1..1).asSequence().flatMap { dy ->
                buckets[(column + dx).mod(cellsPerAxis) to (row + dy)].orEmpty().asSequence()
            }
        }.firstOrNull { anchor ->
            val dx = abs(x - anchor.x)
            hypot(minOf(dx, world - dx), y - anchor.y) < radius
        }
        if (nearby != null) {
            nearby.contacts.add(contact)
        } else {
            val anchor = ClusterAnchor(x, y, mutableListOf(contact))
            clusters.add(anchor)
            buckets.getOrPut(column to row) { mutableListOf() }.add(anchor)
        }
    }
    return clusters.map { it.contacts }
}

private data class ClusterAnchor(val x: Double, val y: Double, val contacts: MutableList<Contact>)

