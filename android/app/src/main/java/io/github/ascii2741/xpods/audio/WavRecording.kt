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

import java.io.Closeable
import java.io.File
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.Channels
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardOpenOption

/** Mono PCM16. The private temporary file is unlinked on Android when opened. */
internal class WavRecording(cacheDir: File) : Closeable, PcmSink {
    private val pcm = FileChannel.open(
        Files.createTempFile(cacheDir.toPath(), "airpods-", ".pcm"),
        StandardOpenOption.READ, StandardOpenOption.WRITE, StandardOpenOption.DELETE_ON_CLOSE
    )
    private var rate = 0
    private var bytes = 0L
    val hasAudio get() = bytes != 0L
    val seconds get() = if (rate == 0) 0 else (bytes / (rate * 2)).toInt()

    override fun write(data: ByteBuffer, sampleRate: Int) {
        require(sampleRate > 0 && (rate == 0 || sampleRate == rate))
        require(bytes + data.remaining() <= 0xffff_ffffL - 36)
        rate = sampleRate
        while (data.hasRemaining()) bytes += pcm.write(data)
    }

    fun export(destination: OutputStream) {
        check(hasAudio)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt((bytes + 36).toInt())
            .put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(1) // PCM, mono
            .putInt(rate).putInt(rate * 2)
            .putShort(2).putShort(16) // bytes per sample, bits per sample
            .put("data".toByteArray()).putInt(bytes.toInt())
        destination.write(header.array())
        pcm.position(0)
        Channels.newInputStream(pcm).copyTo(destination)
    }

    override fun close() = pcm.close()
}
