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

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files

/** A saved recording. [name] is the file name without the `.wav` extension. */
data class RecordingEntry(val file: File, val name: String, val durationSeconds: Int, val modifiedMillis: Long)

/**
 * WAV recordings kept in app-private storage (`files/recordings`, excluded from backup and
 * device transfer). Every call does blocking file I/O: never call it on the main thread.
 *
 * [minFreeBytes] and [maxTotalBytes] only exist so tests can exercise the storage checks.
 */
internal class RecordingLibrary(
    private val directory: File,
    private val minFreeBytes: Long = MIN_FREE_BYTES,
    private val maxTotalBytes: Long = MAX_TOTAL_BYTES
) {
    constructor(context: Context) : this(File(context.filesDir, DIRECTORY_NAME))

    /** Saved `.wav` files, newest first. Other files (including unfinished saves) are ignored. */
    fun list(): List<RecordingEntry> =
        recordingFiles().mapNotNull(::entryFor).sortedWith(NEWEST_FIRST)

    /** Size of all saved recordings in bytes. */
    fun totalBytes(): Long = recordingFiles().sumOf { it.length() }

    /**
     * Copies the clip; the caller still owns and closes the WavRecording. Throws IOException when
     * space is short (less than [minFreeBytes] free, or more than [maxTotalBytes] already saved)
     * or the write fails; nothing partly written is left behind.
     */
    fun save(clip: WavRecording, name: String): RecordingEntry {
        check(clip.hasAudio) { "The clip has no audio" }
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Cannot create the recordings folder")
        removeStaleParts()
        if (directory.usableSpace < minFreeBytes) throw IOException("Not enough free storage")
        if (totalBytes() > maxTotalBytes) throw IOException("The recordings folder is full")

        // Written under a temporary name so a crash or a full disk never leaves a broken .wav.
        val part = File.createTempFile(PART_PREFIX, PART_SUFFIX, directory)
        try {
            FileOutputStream(part).use { file ->
                val output = file.buffered(BUFFER_BYTES)
                clip.export(output)
                output.flush()
                file.fd.sync()
            }
            val target = uniqueFile(cleanName(name), except = null)
            // Without REPLACE_EXISTING this fails instead of overwriting a file created meanwhile.
            Files.move(part.toPath(), target.toPath())
            return entryFor(target) ?: throw IOException("The saved recording disappeared")
        } catch (e: Throwable) {
            part.delete()
            throw e
        }
    }

    /**
     * Renames the file and keeps the `.wav` extension. Throws IllegalArgumentException for a blank
     * name or one with a path separator; a name already in use gets a ` (2)` style suffix.
     */
    fun rename(entry: RecordingEntry, name: String): RecordingEntry {
        require(name.isNotBlank()) { "The name is blank" }
        require(name.none { it == '/' || it == '\\' }) { "The name contains a path separator" }
        val source = entry.file
        require(isRecording(source)) { "Not a saved recording" }
        val target = uniqueFile(cleanName(name), except = source)
        if (target == source) return entry
        Files.move(source.toPath(), target.toPath())
        return entry.copy(file = target, name = target.nameWithoutExtension, modifiedMillis = target.lastModified())
    }

    fun delete(entry: RecordingEntry): Boolean = isRecording(entry.file) && entry.file.delete()

    private fun recordingFiles(): List<File> =
        directory.listFiles { file -> file.isFile && file.extension.equals(EXTENSION, ignoreCase = true) }
            ?.toList()
            .orEmpty()

    private fun entryFor(file: File): RecordingEntry? {
        val modified = file.lastModified()
        if (modified == 0L && !file.exists()) return null
        return RecordingEntry(file, file.nameWithoutExtension, durationSeconds(file), modified)
    }

    private fun isRecording(file: File): Boolean = try {
        file.extension.equals(EXTENSION, ignoreCase = true) &&
            file.parentFile?.canonicalFile == directory.canonicalFile
    } catch (_: IOException) {
        false
    }

    private fun uniqueFile(base: String, except: File?): File {
        for (number in 1..MAX_SUFFIX) {
            val candidate = File(directory, if (number == 1) "$base.$EXTENSION" else "$base ($number).$EXTENSION")
            if (candidate == except || !candidate.exists()) return candidate
        }
        throw IOException("Too many recordings with this name")
    }

    /** Deletes unfinished saves left behind by a crash; a save in progress is never this old. */
    private fun removeStaleParts() {
        val cutoff = System.currentTimeMillis() - STALE_PART_MS
        directory.listFiles { file -> file.isFile && file.name.endsWith(PART_SUFFIX) && file.lastModified() < cutoff }
            ?.forEach { it.delete() }
    }

    companion object {
        const val DIRECTORY_NAME = "recordings"
        const val MIN_FREE_BYTES = 50L * 1024 * 1024
        const val MAX_TOTAL_BYTES = 2L * 1024 * 1024 * 1024

        private const val EXTENSION = "wav"
        private const val DEFAULT_NAME = "Recording"
        private const val PART_PREFIX = "save-"
        private const val PART_SUFFIX = ".part"
        private const val STALE_PART_MS = 60L * 60 * 1000
        private const val BUFFER_BYTES = 64 * 1024
        private const val MAX_SUFFIX = 999
        /** File names are limited to 255 bytes; leave room for the suffix and the extension. */
        private const val MAX_NAME_BYTES = 200
        private const val WAV_HEADER_BYTES = 44L
        private const val BYTE_RATE_OFFSET = 28
        private const val FORBIDDEN = "/\\:*?\"<>|"

        private val NEWEST_FIRST =
            compareByDescending<RecordingEntry> { it.modifiedMillis }.thenBy { it.name }

        /** Seconds of audio: (file length - 44) / the byte rate at header offset 28; 0 when unreadable. */
        internal fun durationSeconds(file: File): Int = try {
            val length = file.length()
            if (length < WAV_HEADER_BYTES) {
                0
            } else {
                val header = ByteArray(BYTE_RATE_OFFSET + 4)
                RandomAccessFile(file, "r").use { it.readFully(header) }
                val riff = String(header, 0, 4, Charsets.US_ASCII) == "RIFF" &&
                    String(header, 8, 4, Charsets.US_ASCII) == "WAVE"
                val byteRate = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN).getInt(BYTE_RATE_OFFSET)
                if (!riff || byteRate <= 0) 0 else ((length - WAV_HEADER_BYTES) / byteRate).toInt()
            }
        } catch (_: IOException) {
            0
        }

        /** A safe file name without extension: no separators, control or reserved characters, no leading dots. */
        internal fun cleanName(name: String): String {
            var base = name.trim()
            if (base.endsWith(".$EXTENSION", ignoreCase = true)) base = base.dropLast(EXTENSION.length + 1)
            val replaced = buildString(base.length) {
                for (c in base) append(if (c in FORBIDDEN || c.isISOControl()) '_' else c)
            }
            return replaced.trim().trim('.').trim().limitUtf8(MAX_NAME_BYTES).trim().ifEmpty { DEFAULT_NAME }
        }

        private fun String.limitUtf8(maxBytes: Int): String {
            var bytes = 0
            var end = 0
            while (end < length) {
                val codePoint = codePointAt(end)
                val size = when {
                    codePoint < 0x80 -> 1
                    codePoint < 0x800 -> 2
                    codePoint < 0x10000 -> 3
                    else -> 4
                }
                if (bytes + size > maxBytes) break
                bytes += size
                end += Character.charCount(codePoint)
            }
            return substring(0, end)
        }
    }
}
