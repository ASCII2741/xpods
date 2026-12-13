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

package io.github.ascii2741.xpods.bluetooth

import com.google.protobuf.CodedOutputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import io.github.ascii2741.xpods.bluetooth.AACPManager.Companion.ControlCommandIdentifiers
import io.github.ascii2741.xpods.bluetooth.AACPManager.Companion.StemPressBudType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AACPManagerTest {
    @Test
    fun classifiesOnlySensorReportsAndAudioAsStreamPackets() {
        val ack = frame("080510014a020814".hexToByteArray())
        val descriptor = frame(encode {
            writeInt32(1, 5)
            writeByteArray(5, encode { writeInt32(1, 20); writeByteArray(2, byteArrayOf(1, 2)) })
        })
        val heartRate = frame(encode { writeInt32(1, 5); writeByteArray(7, heartRateCommand()) })
        val motion = frame(encode {
            writeInt32(1, 5)
            writeByteArray(7, encode { writeInt32(1, 16); writeByteArray(3, ByteArray(9 + 47).also { it[9] = 4 }) })
        })
        val audio = "0400040058000100".hexToByteArray() + ByteArray(20)
        val microphoneControl = "040004005800000009000001820000000496".hexToByteArray()
        val startHeadTracking = byteArrayOf(4, 0, 4, 0) + AACPManager().createStartHeadTrackingPacket()

        assertFalse(AACPManager.isStreamPacket(ack))
        assertFalse(AACPManager.isStreamPacket(descriptor))
        assertTrue(AACPManager.isStreamPacket(heartRate))
        assertTrue(AACPManager.isStreamPacket(motion))
        assertTrue(AACPManager.isStreamPacket(audio))
        assertFalse(AACPManager.isStreamPacket(microphoneControl))
        assertFalse(AACPManager.isStreamPacket(startHeadTracking))
        assertFalse(AACPManager.isStreamPacket("0400040006000000".hexToByteArray()))
        assertFalse(AACPManager.isStreamPacket(ByteArray(0)))
    }

    @Test
    fun keepsUnknownControlCommands() {
        val manager = AACPManager()

        manager.receivePacket(control(0x7E, 0x05))

        val unknown = manager.unknownControlCommands
        assertEquals(setOf(0x7E.toByte()), unknown.keys)
        assertArrayEquals(byteArrayOf(0x05), unknown[0x7E.toByte()])
        // A copy: callers cannot change the stored value.
        unknown[0x7E.toByte()]!![0] = 0x09
        assertArrayEquals(byteArrayOf(0x05), manager.unknownControlCommands[0x7E.toByte()])
    }

    @Test
    fun storesTheUplinkEqControlOfThePro3() {
        val manager = AACPManager()

        manager.receivePacket(control(0x3E, 0x02))

        val status = manager.getControlCommandStatus(ControlCommandIdentifiers.UPLINK_EQ_BUD)
        assertNotNull(status)
        assertArrayEquals(byteArrayOf(0x02), status!!.value)
        assertTrue(manager.unknownControlCommands.isEmpty())
    }

    @Test
    fun readsThePrimaryBud() {
        val manager = AACPManager()

        manager.receivePacket("04000400080001000100".hexToByteArray())
        assertEquals(StemPressBudType.LEFT, manager.primaryBud)

        manager.receivePacket("04000400080002000100".hexToByteArray())
        assertEquals(StemPressBudType.RIGHT, manager.primaryBud)
    }

    @Test
    fun publishesAdvertisedCapabilities() {
        val manager = AACPManager()
        var heard: AdvertisedCapabilities? = null
        manager.capabilitiesListener = { heard = it }

        manager.receivePacket(
            "04000400020003260123012101".hexToByteArray()
        )

        val capabilities = manager.advertisedCapabilities
        assertNotNull(capabilities)
        assertSame(capabilities, heard)
        assertTrue(capabilities!!.complete)
        assertEquals(true, capabilities.supports(AdvertisedCapabilities.HEART_RATE_MONITOR))
        assertEquals(false, capabilities.supports(AdvertisedCapabilities.PREFERENCE_EQ))
    }

    @Test
    fun recordsRtBuddyAcknowledgementsAndDescriptors() {
        val manager = AACPManager()

        manager.receivePacket(frame("08052a0208134a020814".hexToByteArray()))

        assertEquals(setOf(0x14), manager.rtBuddyAckServices)
        assertEquals(setOf(0x13), manager.rtBuddyDescriptorServices)
    }

    @Test
    fun disconnectClearsProtocolState() {
        val manager = AACPManager()
        manager.receivePacket("04000400080001000100".hexToByteArray())
        manager.receivePacket("040004000200012601".hexToByteArray())
        manager.receivePacket(control(0x7E, 0x05))
        manager.receivePacket(frame("08052a0208134a020814".hexToByteArray()))

        manager.disconnected()

        assertNull(manager.primaryBud)
        assertNull(manager.advertisedCapabilities)
        assertTrue(manager.unknownControlCommands.isEmpty())
        assertTrue(manager.rtBuddyAckServices.isEmpty())
        assertTrue(manager.rtBuddyDescriptorServices.isEmpty())
    }

    @Test
    fun malformedPacketsDoNotThrow() {
        val manager = AACPManager()

        manager.receivePacket("01000400850001000300000000000000".hexToByteArray())
        manager.receivePacket("03000400".hexToByteArray())
        manager.receivePacket("040004003100".hexToByteArray())
        manager.receivePacket("04000400310001".hexToByteArray())
        manager.receivePacket("04000400".hexToByteArray())
        manager.receivePacket("0400040011000102".hexToByteArray())   // smart routing, too short
        manager.receivePacket("04000400090000".hexToByteArray())     // control command, too short
        manager.receivePacket("040004000800".hexToByteArray())       // bud role without a value
        manager.receivePacket("0400040055000101".hexToByteArray())   // unknown opcode
        manager.receivePacket(ByteArray(0))
    }

    @Test
    fun parserExceptionsAreContained() {
        val manager = AACPManager()
        val callback = RecordingCallback()
        manager.setPacketCallback(callback)

        // Connected devices with no count byte: the parser throws inside receivePacket.
        manager.receivePacket("040004002E0001".hexToByteArray())
        // The manager keeps working afterwards.
        manager.receivePacket("0400040055000101".hexToByteArray())

        assertEquals(1, callback.unknown.size)
    }

    @Test
    fun failedSendRestoresThePreviousValue() {
        val manager = AACPManager()
        val heard = mutableListOf<ByteArray>()
        manager.registerControlCommandListener(ControlCommandIdentifiers.LISTENING_MODE, listener(heard))
        manager.receivePacket(control(0x0D, 0x03))

        val sent = manager.sendControlCommand(ControlCommandIdentifiers.LISTENING_MODE.value, 2)

        assertFalse(sent)
        assertArrayEquals(
            byteArrayOf(0x03),
            manager.getControlCommandStatus(ControlCommandIdentifiers.LISTENING_MODE)!!.value
        )
        assertArrayEquals(byteArrayOf(0x03), heard.last())
    }

    @Test
    fun failedSendWithoutAPreviousValueLeavesNoValue() {
        val manager = AACPManager()
        val heard = mutableListOf<ByteArray>()
        manager.registerControlCommandListener(ControlCommandIdentifiers.LISTENING_MODE, listener(heard))
        var sentPackets = 0
        manager.sentPacketListener = { sentPackets++ }

        val sent = manager.sendControlCommand(ControlCommandIdentifiers.LISTENING_MODE.value, 2)

        assertFalse(sent)
        assertNull(manager.getControlCommandStatus(ControlCommandIdentifiers.LISTENING_MODE))
        assertEquals(0, heard.last().size)
        assertEquals(0, sentPackets)
    }

    @Test
    fun failedSendForEveryOverloadRestoresTheValue() {
        val manager = AACPManager()
        val id = ControlCommandIdentifiers.CONVERSATION_DETECT_CONFIG
        manager.receivePacket(control(id.value.toInt(), 0x01))

        assertFalse(manager.sendControlCommand(id.value, false))
        assertFalse(manager.sendControlCommand(id.value, 0x02.toByte()))
        assertFalse(manager.sendControlCommand(id.value, byteArrayOf(0x02)))
        assertFalse(manager.sendControlCommand(id.value, 2))

        assertArrayEquals(byteArrayOf(0x01), manager.getControlCommandStatus(id)!!.value)
    }

    @Test
    fun aListenerFailureDoesNotEscape() {
        val manager = AACPManager()
        manager.registerControlCommandListener(
            ControlCommandIdentifiers.LISTENING_MODE,
            object : AACPManager.ControlCommandListener {
                override fun onControlCommandReceived(controlCommand: AACPManager.ControlCommand) {
                    check(controlCommand.value.size > 5) { "listener failure" }
                }
            }
        )

        manager.receivePacket(control(0x0D, 0x02))
        assertFalse(manager.sendControlCommand(ControlCommandIdentifiers.LISTENING_MODE.value, 3))
    }

    @Test
    fun repeatedControlValueNotifiesOnce() {
        val manager = AACPManager()
        val heard = mutableListOf<ByteArray>()
        manager.registerControlCommandListener(ControlCommandIdentifiers.LISTENING_MODE, listener(heard))

        manager.receivePacket(control(0x0D, 0x02))
        manager.receivePacket(control(0x0D, 0x02))

        assertEquals(1, heard.size)
        assertArrayEquals(byteArrayOf(0x02), heard.single())
    }

    @Test
    fun unknownAudioSourceTypeIsKept() {
        val manager = AACPManager()
        val packet = ("04000400" + "0E00" + "010203040506" + "09").hexToByteArray()
        val (_, type) = manager.parseAudioSourceResponse(packet)
        assertEquals(AACPManager.Companion.AudioSourceType.UNKNOWN, type)
    }

    private fun listener(heard: MutableList<ByteArray>) = object : AACPManager.ControlCommandListener {
        override fun onControlCommandReceived(controlCommand: AACPManager.ControlCommand) {
            heard += controlCommand.value
        }
    }

    private fun control(identifier: Int, value: Int) =
        byteArrayOf(0x04, 0x00, 0x04, 0x00, 0x09, 0x00, identifier.toByte(), value.toByte(), 0x00, 0x00, 0x00)

    private fun heartRateCommand() = encode {
        writeInt32(1, 20)
        writeByteArray(3, byteArrayOf(0, 72, 185.toByte(), 4) + ByteArray(11) + "100000".hexToByteArray())
    }

    private fun encode(write: CodedOutputStream.() -> Unit): ByteArray {
        val bytes = ByteArrayOutputStream()
        CodedOutputStream.newInstance(bytes).apply(write).flush()
        return bytes.toByteArray()
    }

    private fun frame(message: ByteArray): ByteArray =
        byteArrayOf(0x04, 0x00, 0x04, 0x00, 0x17, 0x00) +
            ByteBuffer.allocate(6).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(RtBuddyFrame.SENSOR_DATA_WX)
                .putShort(message.size.toShort())
                .array() +
            message

    private class RecordingCallback : AACPManager.PacketCallback {
        val unknown = mutableListOf<ByteArray>()
        override fun onBatteryInfoReceived(batteryInfo: ByteArray) = Unit
        override fun onEarDetectionReceived(earDetection: ByteArray) = Unit
        override fun onConversationAwarenessReceived(conversationAwareness: ByteArray) = Unit
        override fun onControlCommandReceived(controlCommand: ByteArray) = Unit
        override fun onDeviceInformationReceived(deviceInformation: AACPManager.Companion.AirPodsInformation) = Unit
        override fun onHeadTrackingReceived(headTracking: ByteArray) = Unit
        override fun onUnknownPacketReceived(packet: ByteArray) {
            unknown += packet
        }
        override fun onProximityKeysReceived(proximityKeys: ByteArray) = Unit
        override fun onStemPressReceived(stemPress: ByteArray) = Unit
        override fun onAudioSourceReceived(audioSource: ByteArray) = Unit
        override fun onOwnershipChangeReceived(owns: Boolean) = Unit
        override fun onConnectedDevicesReceived(connectedDevices: List<AACPManager.Companion.ConnectedDevice>) = Unit
        override fun onOwnershipToFalseRequest(sender: String, reasonReverseTapped: Boolean) = Unit
        override fun onShowNearbyUI(sender: String) = Unit
        override fun onHeadphoneAccommodationReceived(eqData: FloatArray) = Unit
        override fun onCustomEqReceived(customEq: io.github.ascii2741.xpods.data.CustomEq) = Unit
        override fun onCapabilitiesReceived(capabilities: List<io.github.ascii2741.xpods.data.Capability>) = Unit
    }
}
