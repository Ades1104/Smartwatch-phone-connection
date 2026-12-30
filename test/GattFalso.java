package com.ades.reloj;
import android.bluetooth.*; import java.util.*; import java.util.concurrent.*;
import org.robolectric.annotation.*; import org.robolectric.shadow.api.Shadow;
@Implements(BluetoothGatt.class)
public class GattFalso {
  static final List<String> avisos=new CopyOnWriteArrayList<>(); static final List<Integer> canales=new CopyOnWriteArrayList<>();
  static BluetoothGattCallback cb; static BluetoothGatt g; static volatile int conexiones; static final Set<String> servicios=ConcurrentHashMap.newKeySet();
  static ExecutorService ex=Executors.newSingleThreadExecutor(); static final Proto.Lector lector=new Proto.Lector();
  static List<BluetoothGattService> ss=new ArrayList<>();
  static BluetoothGattCharacteristic ch(BluetoothGattService s,String u,int p){BluetoothGattCharacteristic c=new BluetoothGattCharacteristic(UUID.fromString(u),p,17);c.addDescriptor(new BluetoothGattDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"),17));s.addCharacteristic(c);return c;}
  static BluetoothGattCharacteristic tx,bat;
  static void crear(){ ss.clear(); BluetoothGattService n=new BluetoothGattService(UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9f"),0); ch(n,"6e400002-b5a3-f393-e0a9-e50e24dcca9f",12); tx=ch(n,"6e400003-b5a3-f393-e0a9-e50e24dcca9f",16);
    BluetoothGattService b=new BluetoothGattService(UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb"),0); bat=ch(b,"00002a19-0000-1000-8000-00805f9b34fb",18); ss.add(n); ss.add(b); }
  static void conectar(){ conexiones++; ex.submit(()->cb.onConnectionStateChange(g,0,2)); }
  static void cortar(){ ex.submit(()->cb.onConnectionStateChange(g,8,0)); }
  static void emitir(byte[] f){ for(int i=0;i<f.length;i+=20){ tx.setValue(Arrays.copyOfRange(f,i,Math.min(f.length,i+20))); cb.onCharacteristicChanged(g,tx);} }
  @Implementation protected boolean discoverServices(){ ex.submit(()->cb.onServicesDiscovered(g,0)); return true; }
  @Implementation protected boolean requestMtu(int m){ ex.submit(()->cb.onMtuChanged(g,23,0)); return true; }
  @Implementation protected BluetoothGattService getService(UUID u){ for(BluetoothGattService s:ss) if(s.getUuid().equals(u)) return s; return null; }
  @Implementation protected boolean setCharacteristicNotification(BluetoothGattCharacteristic c,boolean b){return true;}
  @Implementation protected boolean writeDescriptor(BluetoothGattDescriptor d){ ex.submit(()->cb.onDescriptorWrite(g,d,0)); return true; }
  @Implementation protected boolean readCharacteristic(BluetoothGattCharacteristic c){ ex.submit(()->{c.setValue(new byte[]{76});cb.onCharacteristicRead(g,c,0);}); return true; }
  @Implementation protected boolean writeCharacteristic(BluetoothGattCharacteristic c){ servicios.add(c.getUuid().toString()); byte[] v=c.getValue().clone(); if(v.length>20) throw new IllegalStateException("trozo grande");
    ex.submit(()->{ cb.onCharacteristicWrite(g,c,0); for(Proto.Trama t:lector.meter(v)) if(!t.ack){ emitir(Proto.ack(t.cat,t.sub));
      if(t.cat==0xF3) emitir(Proto.trama(0xF3,0,"V1.3P25_360x360".getBytes()));
      if(t.cat==2&&t.sub==0x12){canales.add((int)t.datos[0]);avisos.add(new String(t.datos,3,t.datos.length-3,java.nio.charset.StandardCharsets.UTF_8));} } }); return true; }
  @Implementation protected void disconnect(){} @Implementation protected void close(){}
}
