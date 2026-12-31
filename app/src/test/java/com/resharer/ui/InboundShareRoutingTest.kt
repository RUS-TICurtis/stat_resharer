package com.resharer.ui

import com.resharer.data.MediaType
import org.junit.Assert.assertEquals
import org.junit.Test

class InboundShareRoutingTest {

    @Test
    fun classifyInboundTypes_returnsNoneForEmptyList() {
        assertEquals(InboundShareAction.NONE, classifyInboundTypes(emptyList()))
    }

    @Test
    fun classifyInboundTypes_showsActionSheetForImagesOnly() {
        assertEquals(
            InboundShareAction.SHOW_ACTION_SHEET,
            classifyInboundTypes(listOf(MediaType.IMAGE, MediaType.IMAGE))
        )
    }

    @Test
    fun classifyInboundTypes_showsActionSheetForVideosAndMixed() {
        assertEquals(
            InboundShareAction.SHOW_ACTION_SHEET,
            classifyInboundTypes(listOf(MediaType.VIDEO))
        )
        assertEquals(
            InboundShareAction.SHOW_ACTION_SHEET,
            classifyInboundTypes(listOf(MediaType.IMAGE, MediaType.VIDEO))
        )
    }

    @Test
    fun classifyInboundTypes_showsActionSheetForGeneralFiles() {
        assertEquals(
            InboundShareAction.SHOW_ACTION_SHEET,
            classifyInboundTypes(listOf(MediaType.FILE))
        )
    }
}
