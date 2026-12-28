package com.stat_resharer.ui

import com.stat_resharer.data.MediaType
import org.junit.Assert.assertEquals
import org.junit.Test

class InboundShareRoutingTest {

    @Test
    fun classifyInboundTypes_returnsNoneForEmptyList() {
        assertEquals(InboundShareAction.NONE, classifyInboundTypes(emptyList()))
    }

    @Test
    fun classifyInboundTypes_opensViewerForImagesOnly() {
        assertEquals(
            InboundShareAction.OPEN_VIEWER,
            classifyInboundTypes(listOf(MediaType.IMAGE, MediaType.IMAGE))
        )
    }

    @Test
    fun classifyInboundTypes_asksChoiceWhenAnyVideoPresent() {
        assertEquals(
            InboundShareAction.ASK_VIDEO_CHOICE,
            classifyInboundTypes(listOf(MediaType.VIDEO))
        )
        assertEquals(
            InboundShareAction.ASK_VIDEO_CHOICE,
            classifyInboundTypes(listOf(MediaType.IMAGE, MediaType.VIDEO))
        )
    }
}
