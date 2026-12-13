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

import java.nio.ByteBuffer

/**
 * Receives decoded mono PCM16 audio in native (little-endian) byte order.
 *
 * [data] spans exactly the valid samples and is only valid during the call: consume or copy it
 * before returning. Called on the decoding thread, never on the main thread.
 */
internal fun interface PcmSink {
    fun write(data: ByteBuffer, sampleRate: Int)
}
