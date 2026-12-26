package com.polymatic.meshify

import android.bluetooth.BluetoothGattCharacteristic
import com.polymatic.meshify.mesh.nusWriteType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BleMeshClientTest {
    @Test
    fun usesAcknowledgedWritesForMeshCoreEsp32AndRp2040() {
        assertEquals(
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
            nusWriteType(BluetoothGattCharacteristic.PROPERTY_WRITE),
        )
    }

    @Test
    fun supportsPeersThatAdvertiseOnlyUnacknowledgedWrites() {
        assertEquals(
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE,
            nusWriteType(BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE),
        )
    }

    @Test
    fun rejectsReadOnlyCharacteristics() {
        assertNull(nusWriteType(BluetoothGattCharacteristic.PROPERTY_READ))
    }
}
