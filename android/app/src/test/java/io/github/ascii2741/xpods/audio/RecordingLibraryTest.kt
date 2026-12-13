/*
    Xpods - your AirPods, fully featured on Android
    Copyright (C) 2026 ASCII2741 and Xpods contributors
    See THIRD_PARTY_NOTICES.md for the original 2026 notice.

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

package io.github.ascii2741.xpods.audio

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RecordingLibraryTest {
    @get:Rule val temporary = TemporaryFolder()

    /** One second of silence: 96 000 bytes of mono PCM16 at 48 kHz. */
    private fun clip(): WavRecording =
        WavRecording(temporary.newFolder()).also { it.write(ByteBuffer.allocate(96_000), 48_000) }

    private fun RecordingLibrary.saveClip(name: String): RecordingEntry = clip().use { save(it, name) }

    private fun recordingsFolder() = File(temporary.root, "recordings")

    @Test
    fun savedClipsAreListedWithTheirDuration() {
        // The folder does not exist yet; save creates it.
        val library = RecordingLibrary(recordingsFolder())
        val first = library.saveClip("First")
        val second = library.saveClip("Second")

        val entries = library.list()
        assertEquals(2, entries.size)
        assertEquals(setOf("First", "Second"), entries.map { it.name }.toSet())
        for (entry in entries) {
            assertEquals(1, entry.durationSeconds)
            assertEquals(96_044L, entry.file.length())
            assertEquals("wav", entry.file.extension)
        }
        assertEquals("First.wav", first.file.name)
        assertEquals(1, second.durationSeconds)
        assertEquals(2 * 96_044L, library.totalBytes())
    }

    @Test
    fun saveDoesNotCloseTheClip() {
        val library = RecordingLibrary(recordingsFolder())
        clip().use { recording ->
            library.save(recording, "Kept")
            assertTrue(recording.hasAudio)
            // Still readable after saving.
            val copy = ByteArrayOutputStream()
            recording.export(copy)
            assertEquals(96_044, copy.size())
        }
    }

    @Test
    fun nameClashGetsANumberedSuffix() {
        val library = RecordingLibrary(recordingsFolder())
        val name = "AirPods 2026-01-01 10.00.00"
        assertEquals(name, library.saveClip(name).name)
        assertEquals("$name (2)", library.saveClip(name).name)
        assertEquals("$name (3)", library.saveClip(name).name)
        assertEquals(3, library.list().size)
    }

    @Test
    fun namesAreMadeSafe() {
        val library = RecordingLibrary(recordingsFolder())
        assertEquals("a_b_c", library.saveClip("a:b*c").name)
        assertEquals("Typed", library.saveClip("Typed.wav").name)
        assertEquals("Recording", library.saveClip("   ").name)
        assertEquals("Recording (2)", library.saveClip("...").name)
        assertEquals("Hidden", library.saveClip(".Hidden").name)
    }

    @Test
    fun renameKeepsTheExtensionAndRejectsBadNames() {
        val library = RecordingLibrary(recordingsFolder())
        val original = library.saveClip("Old")

        val renamed = library.rename(original, "New name")
        assertEquals("New name", renamed.name)
        assertEquals("New name.wav", renamed.file.name)
        assertEquals(1, renamed.durationSeconds)
        assertTrue(renamed.file.isFile)
        assertFalse(original.file.exists())
        assertEquals(listOf("New name"), library.list().map { it.name })

        assertThrows(IllegalArgumentException::class.java) { library.rename(renamed, "") }
        assertThrows(IllegalArgumentException::class.java) { library.rename(renamed, "   ") }
        assertThrows(IllegalArgumentException::class.java) { library.rename(renamed, "a/b") }
        assertThrows(IllegalArgumentException::class.java) { library.rename(renamed, "a\\b") }
        assertTrue(renamed.file.isFile)

        // A typed extension is not doubled, and the same name is a no-op.
        val typed = library.rename(renamed, "Typed.wav")
        assertEquals("Typed.wav", typed.file.name)
        assertEquals(typed, library.rename(typed, "Typed"))

        // Renaming onto a name in use never overwrites the other file.
        val other = library.saveClip("Other")
        val clash = library.rename(other, "Typed")
        assertEquals("Typed (2)", clash.name)
        assertTrue(typed.file.isFile)
        assertEquals(setOf("Typed", "Typed (2)"), library.list().map { it.name }.toSet())
    }

    @Test
    fun deleteRemovesTheRecording() {
        val library = RecordingLibrary(recordingsFolder())
        val kept = library.saveClip("Kept")
        val removed = library.saveClip("Removed")

        assertTrue(library.delete(removed))
        assertFalse(removed.file.exists())
        assertEquals(listOf("Kept"), library.list().map { it.name })
        assertFalse(library.delete(removed))
        assertTrue(kept.file.isFile)
    }

    @Test
    fun deleteRefusesFilesOutsideTheFolder() {
        val library = RecordingLibrary(recordingsFolder())
        val outside = temporary.newFile("outside.wav")
        assertFalse(library.delete(RecordingEntry(outside, "outside", 0, 0)))
        assertTrue(outside.exists())
    }

    @Test
    fun nonWavFilesAreIgnored() {
        val folder = recordingsFolder().apply { mkdirs() }
        File(folder, "notes.txt").writeText("not audio")
        File(folder, "save-1.part").writeBytes(ByteArray(100))
        File(folder, "subfolder.wav").mkdirs()
        val library = RecordingLibrary(folder)
        library.saveClip("Clip")

        assertEquals(listOf("Clip"), library.list().map { it.name })
        assertEquals(96_044L, library.totalBytes())
    }

    @Test
    fun listIsNewestFirst() {
        val library = RecordingLibrary(recordingsFolder())
        val older = library.saveClip("Older")
        val newer = library.saveClip("Newer")
        assertTrue(older.file.setLastModified(1_600_000_000_000))
        assertTrue(newer.file.setLastModified(1_700_000_000_000))

        assertEquals(listOf("Newer", "Older"), library.list().map { it.name })
        assertEquals(1_700_000_000_000, library.list().first().modifiedMillis)
    }

    @Test
    fun durationIsZeroForAShortOrForeignFile() {
        val folder = recordingsFolder().apply { mkdirs() }
        File(folder, "short.wav").writeBytes(ByteArray(10))
        File(folder, "foreign.wav").writeBytes(ByteArray(1_000))
        val durations = RecordingLibrary(folder).list().associate { it.name to it.durationSeconds }
        assertEquals(mapOf("short" to 0, "foreign" to 0), durations)
    }

    @Test
    fun fullFolderIsRefusedWithoutLeavingAPartialFile() {
        val folder = recordingsFolder()
        val library = RecordingLibrary(folder, maxTotalBytes = 100_000)
        library.saveClip("One")
        library.saveClip("Two") // 96 044 bytes saved before this one: still under the cap.

        assertThrows(IOException::class.java) { library.saveClip("Three") }
        assertEquals(setOf("One.wav", "Two.wav"), folder.list()!!.toSet())
    }

    @Test
    fun lowStorageIsRefused() {
        val folder = recordingsFolder()
        val library = RecordingLibrary(folder, minFreeBytes = Long.MAX_VALUE)
        assertThrows(IOException::class.java) { library.saveClip("Clip") }
        assertTrue(folder.list()!!.isEmpty())
        assertTrue(library.list().isEmpty())
    }
}
