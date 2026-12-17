package syu.justtrace.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageLoaderTest {

    @Test
    fun smallImagesAreDecodedInFull() {
        assertEquals(1, sampleSize(800, 600))
        assertEquals(1, sampleSize(2048, 2048))
        assertEquals(1, sampleSize(4000, 3000))
    }

    @Test
    fun largeImagesAreReducedByPowersOfTwo() {
        assertEquals(2, sampleSize(4096, 3072))
        assertEquals(4, sampleSize(12000, 9000))
        assertEquals(8, sampleSize(100, 20000))
    }

    @Test
    fun decodedImageIsNeverSmallerThanNeededNorTwiceTooLarge() {
        for (size in 2048..40000 step 37) {
            val decoded = size / sampleSize(size, 10)
            assertTrue("$size gives $decoded", decoded in 2048..4095)
        }
    }

    @Test
    fun unreadableImageDoesNotLoopForever() {
        assertEquals(1, sampleSize(-1, -1))
    }
}
