package com.ades.reloj;
import android.bluetooth.*; import android.content.Context; import org.robolectric.annotation.*; import org.robolectric.shadow.api.Shadow;
@Implements(BluetoothDevice.class)
public class DevFalso extends org.robolectric.shadows.ShadowBluetoothDevice {
  @Implementation protected BluetoothGatt connectGatt(Context c,boolean a,BluetoothGattCallback cb,int t){ GattFalso.crear(); GattFalso.cb=cb; GattFalso.g=Shadow.newInstanceOf(BluetoothGatt.class); GattFalso.conectar(); return GattFalso.g; }
}
