package com.khovakrishnapilato.pixelpaper.data.files

import com.khovakrishnapilato.pixelpaper.data.Limits
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun store(free: Long = Long.MAX_VALUE) = FileStore(
        folder.newFolder("files"),
        folder.newFolder("cache"),
        folder.newFolder("legacy"),
        Dispatchers.Unconfined,
    ) { free }

    @Test
    fun `never touches a file that is not its own`() = runTest {
        val store = store()
        val stranger = folder.newFile("stranger.jpg")
        val sneaky = File(folder.root, "files/../stranger.jpg")
        store.delete(listOf(stranger.path, sneaky.path, File(folder.root, "files").path))
        assertTrue(stranger.exists())
        assertTrue(File(folder.root, "files").exists())
    }

    @Test
    fun `receives a whole file or nothing`() = runTest {
        val store = store()
        val bytes = ByteArray(200_000) { it.toByte() }
        assertArrayEquals(bytes, store.receive(bytes.inputStream(), "jpg", Limits.MAX_IMAGE_BYTES).readBytes())
        store.clearTransient()
        try {
            store.receive(bytes.inputStream(), "jpg", maxBytes = 1_000)
            fail("accepted a file over the limit")
        } catch (_: TooLargeException) {
            assertEquals(0, store.incoming.listFiles().orEmpty().size)
        }
    }

    @Test
    fun `keeps the reserve free`() {
        val store = store(free = Limits.RESERVED_FREE_BYTES + 10)
        store.requireSpace(10)
        assertThrows(NotEnoughSpaceException::class.java) { store.requireSpace(11) }
    }

    @Test
    fun `prunes the least recently used previews first`() = runTest {
        val store = store()
        store.thumbnails.mkdirs()
        val files = List(4) { index ->
            File(store.thumbnails, "$index").apply {
                writeBytes(ByteArray(100))
                setLastModified(1_000_000L * (index + 1))
            }
        }
        store.pruneThumbnails(budget = 250)
        assertEquals(listOf(false, false, true, true), files.map { it.exists() })
    }

    @Test
    fun `makes names that every file system accepts`() {
        assertEquals("a b", FileStore.safeName("a/b"))
        assertEquals("PixelPaper", FileStore.safeName(" ../ "))
        assertFalse(FileStore.safeName("x".repeat(500)).length > 80)
    }

    @Test
    fun `knows a file by its first bytes`() {
        assertEquals(FileFormat.PDF, FileFormat.of("%PDF-1.7\n....".toByteArray()))
        assertEquals(FileFormat.HEIF, FileFormat.of("....ftypheic".toByteArray()))
        assertEquals(null, FileFormat.of("hello, world".toByteArray()))
    }
}
