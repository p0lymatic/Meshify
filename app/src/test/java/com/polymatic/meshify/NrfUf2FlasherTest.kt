package com.polymatic.meshify

import com.polymatic.meshify.firmware.NrfUf2Flasher
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.ByteBuffer
import java.nio.ByteOrder

class NrfUf2FlasherTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun acceptsCompleteNrf52840Image() {
        val image = folder.newFile().apply { writeBytes(block(0xADA52840.toInt(), 0) + block(0xADA52840.toInt(), 1)) }
        NrfUf2Flasher.validate(image)
    }

    @Test
    fun rejectsForeignFamilyAndDuplicateBlock() {
        val foreign = folder.newFile().apply { writeBytes(block(0xE48BFF56.toInt(), 0) + block(0xE48BFF56.toInt(), 1)) }
        val duplicate = folder.newFile().apply { writeBytes(block(0xADA52840.toInt(), 0) + block(0xADA52840.toInt(), 0)) }
        assertThrows(IllegalArgumentException::class.java) { NrfUf2Flasher.validate(foreign) }
        assertThrows(IllegalArgumentException::class.java) { NrfUf2Flasher.validate(duplicate) }
    }

    @Test
    fun checksNrf52833TargetAndOverlappingAddresses() {
        val first = block(0x621E937A, 0)
        val second = block(0x621E937A, 1)
        val image = folder.newFile().apply { writeBytes(second + first) }
        val chip = NrfUf2Flasher.validate(image)
        NrfUf2Flasher.checkTarget(chip, "UF2 Bootloader\nModel: nRF52833")
        assertThrows(IllegalArgumentException::class.java) {
            NrfUf2Flasher.checkTarget(chip, "UF2 Bootloader\nBoard-ID: RAK-nRF52840")
        }
        ByteBuffer.wrap(second).order(ByteOrder.LITTLE_ENDIAN).putInt(12, 0x26080)
        image.writeBytes(first + second)
        assertThrows(IllegalArgumentException::class.java) { NrfUf2Flasher.validate(image) }
    }

    private fun block(family: Int, number: Int): ByteArray = ByteBuffer.allocate(512).order(ByteOrder.LITTLE_ENDIAN).apply {
        putInt(0x0A324655)
        putInt(0x9E5D5157.toInt())
        putInt(0x2000)
        putInt(0x26000 + 256 * number)
        putInt(256)
        putInt(number)
        putInt(2)
        putInt(family)
        putInt(508, 0x0AB16F30)
    }.array()
}
