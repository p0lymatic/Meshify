package com.polymatic.meshify

import com.polymatic.meshify.mesh.Contact
import com.polymatic.meshify.mesh.ContactType
import com.polymatic.meshify.ui.screens.*
import org.junit.Assert.*
import org.junit.Test

class NodeClustersTest {
    private fun node(lon: Double) = Contact("$lon", "", ContactType.Chat, false, 0, 0, 1.0, lon)

    @Test fun zoomSeparatesNeighborsButKeepsCoincidentNodesAccessible() {
        val group = listOf(node(10.0), node(10.01))
        assertEquals(1, clusterContacts(group, 10, 56f).size)
        val level = requireNotNull(splitZoom(group, 10, 19, 56f))
        assertEquals(2, clusterContacts(group, level, 56f).size)
        assertNull(splitZoom(listOf(node(10.0), node(10.0)), 10, 19, 56f))
    }

    @Test fun centerWrapsAtDateLine() {
        val group = listOf(node(179.99), node(-179.99))
        assertEquals(1, clusterContacts(group, 10, 56f).size)
        assertEquals(180.0, kotlin.math.abs(clusterCenter(group).longitude), .001)
    }
}
