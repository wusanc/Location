package com.wusan.location.ui.mock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RouteFileCodecTest {
    @Test
    fun editorCoordinatesKeepTheirOrderAndUseTheEditedValues() {
        val route = RouteFileCodec.decodeEditorRoute(
            "已编辑", """[{"first":30.02,"second":114},{"first":30,"second":114.01}]"""
        )

        val result = RouteFileCodec.merge(emptyList(), listOf(route))

        assertEquals(
            HistoricalRoute("已编辑", listOf(30.02 to 114.0, 30.0 to 114.01)),
            result.routes.single()
        )
    }

    @Test
    fun editorRejectsTruncatedOrIncompleteCoordinates() {
        val invalid = listOf(
            """[{"first":30,"second":114},{"first":30.02,"second":""",
            """[{"first":30,"second":114},{"first":30.02}]"""
        )
        invalid.forEach { text ->
            assertThrows(IllegalArgumentException::class.java) {
                RouteFileCodec.decodeEditorRoute("格式错误", text)
            }
        }
    }

    @Test
    fun singlePointJsonCanBeReadButCannotBeImported() {
        val incoming = RouteFileCodec.decode(
            """{"name":"单点路线","route":[{"first":30,"second":114}]}""".byteInputStream()
        )

        assertEquals(1, incoming.single().route.size)
        assertThrows(IllegalArgumentException::class.java) {
            RouteFileCodec.merge(emptyList(), incoming)
        }
    }

    @Test
    fun singlePointGpxCannotBeImported() {
        val incoming = RouteFileCodec.decode(
            """<gpx><trk><trkseg><trkpt lat="30" lon="114"/></trkseg></trk></gpx>""".byteInputStream()
        )

        assertThrows(IllegalArgumentException::class.java) {
            RouteFileCodec.merge(emptyList(), incoming)
        }
    }

    @Test
    fun coincidentPointsCannotBeImported() {
        val routes = listOf(
            HistoricalRoute("重合点", listOf(30.0 to 114.0, 30.0 to 114.0)),
            HistoricalRoute("经线重合", listOf(30.0 to -180.0, 30.0 to 180.0))
        )

        routes.forEach { route ->
            assertThrows(IllegalArgumentException::class.java) {
                RouteFileCodec.merge(emptyList(), listOf(route))
            }
        }
    }

    @Test
    fun routeWithMovementCanBeImportedAlongsideLegacySinglePointRoute() {
        val legacy = HistoricalRoute("旧记录", listOf(30.0 to 114.0))
        val incoming = HistoricalRoute("有效路线", listOf(30.0 to 114.0, 30.0 to 114.0, 30.01 to 114.0))

        val result = RouteFileCodec.merge(listOf(legacy), listOf(incoming))

        assertEquals(1, result.added)
        assertEquals(listOf(legacy, incoming), result.routes)
    }
}
