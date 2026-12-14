package me.rhunk.snapenhance.gallery

import org.junit.Assert.*
import org.junit.Test

class GalleryTest {
    private val photo = GalleryItem("content://demo/1", "image/png", 1586, 992)
    private val movie = GalleryItem("content://demo/2", "video/mp4", 720, 1560)
    private val vertical = photo.copy(vertical = true)

    @Test fun originalIsPreservedUntilCropChangesTheFrame() {
        assertFalse(photo.cropped)
        assertSame(photo, photo.move(1f, 1f, 3f))
        assertEquals(Window(0, 0, 1586, 992), photo.window)
        assertEquals(Window(514, 0, 558, 992), vertical.window)
        assertEquals(Window(0, 140, 720, 1280), movie.copy(vertical = true).window)
        assertFalse(movie.copy(vertical = true, height = 1280).cropped)
        assertFalse(vertical.copy(vertical = false, framing = Framing(.1f, .4f, 3f)).cropped)
    }

    @Test fun panStopsAtEdgesAndCanImmediatelyReverse() {
        val left = vertical.move(9f, 8f, 1f)
        assertEquals(0, left.window.left)
        assertEquals(0, left.window.top)
        assertEquals(558, left.move(-1f, 0f, 1f).window.left)
        val right = left.move(-50f, 0f, 1f).window
        assertEquals(photo.width, right.left + right.width)
    }

    @Test fun zoomFollowsPivotAndClamps() {
        val zoom = vertical.move(0f, 0f, 2f, 0f, 0f)
        assertEquals(Window(514, 0, 279, 496), zoom.window)
        assertEquals(4f, zoom.move(0f, 0f, 7f).framing.zoom, 0f)
        assertEquals(1f, zoom.move(0f, 0f, .01f).framing.zoom, 0f)
        assertEquals(vertical, zoom.copy(framing = Framing()))
    }

    @Test fun videoUsesEvenCoordinatesAtAllZoomLevels() {
        for ((w, h) in listOf(721 to 1561, 2160 to 3840, 4095 to 1081, 18 to 32)) {
            var item = movie.copy(width = w, height = h, vertical = true)
            repeat(40) {
                val n = (it % 9 - 4) / 5f
                item = item.move(n, -n, 1.1f + n)
                val rect = item.window
                assertTrue(rect.width > 0 && rect.height > 0)
                assertEquals(rect.width * 16, rect.height * 9)
                assertTrue(listOf(rect.width, rect.height, rect.left, rect.top).all { v -> v % 2 == 0 })
                assertTrue(rect.left in 0..w - rect.width && rect.top in 0..h - rect.height)
            }
        }
    }

    @Test fun unsupportedCropsKeepTheOriginal() {
        for (item in listOf(vertical.copy(animated = true), vertical.copy(width = 8),
            vertical.copy(height = 15), movie.copy(width = 17, vertical = true))) {
            assertFalse(item.canFrame)
            assertFalse(item.cropped)
            assertSame(item, item.move(.5f, .2f, 2f))
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidDimensionsFailEarly() { photo.copy(width = 0) }

    @Test fun pickingAgainKeepsTheOriginalOrderAndEdits() {
        val edited = vertical.move(-.2f, 0f, 2f)
        val first = GallerySelection().add(listOf(photo, photo)).edit(edited)
        val batch = first.add(listOf(photo, movie, movie))
        assertEquals(listOf(edited, movie), batch.items)
        assertEquals(movie, batch.current)
        assertEquals(edited, batch.add(listOf(photo)).current)
        assertEquals(edited, batch.select(0).current)
        assertSame(batch, batch.add(emptyList()))
        assertSame(batch, batch.select(-1))
        assertSame(batch, batch.edit(photo))
    }

    @Test fun removingItemsKeepsAValidSelection() {
        val third = photo.copy(uri = "content://demo/3")
        val batch = GallerySelection().add(listOf(photo, movie, third))
        val next = batch.select(1).remove()
        assertEquals(third, next.current)
        assertEquals(photo, next.remove().current)
        val empty = next.remove().remove()
        assertNull(empty.current)
        assertEquals(GallerySelection(), empty)
        assertSame(empty, empty.remove())
    }

    @Test fun sharesUseTheNarrowestCommonMimeType() {
        assertEquals("video/mp4", shareType(listOf(movie.mime)))
        assertEquals("image/png", shareType(listOf(photo.mime, photo.mime)))
        assertEquals("image/*", shareType(listOf(photo.mime, "image/jpeg")))
        assertEquals("*/*", shareType(listOf(movie.mime, photo.mime)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun emptyShareIsRejected() { shareType(emptyList()) }
}
