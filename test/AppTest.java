package com.ades.reloj;
import static org.junit.Assert.*;
import android.Manifest; import android.app.*; import android.bluetooth.*; import android.content.*; import android.graphics.*; import android.os.*; import android.service.notification.StatusBarNotification; import android.view.View;
import java.io.*; import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=34,shadows={GattFalso.class,DevFalso.class},qualifiers="es-w390dp-h1900dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class AppTest {
  Application c; 
  static void espera(java.util.function.BooleanSupplier b) throws Exception { for(int i=0;i<150&&!b.getAsBoolean();i++) Thread.sleep(100); assertTrue(Estado.registro(),b.getAsBoolean()); }
  void foto(Activity a,String n) throws Exception { ShadowLooper.idleMainLooper(); View v=a.getWindow().getDecorView(); int w=780,h=3800; v.measure(View.MeasureSpec.makeMeasureSpec(w,1<<30),View.MeasureSpec.makeMeasureSpec(h,1<<30)); v.layout(0,0,w,h); Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888); v.draw(new Canvas(b)); try(FileOutputStream o=new FileOutputStream(new File(System.getProperty("java.io.tmpdir"),n))){b.compress(Bitmap.CompressFormat.PNG,90,o);} }
  StatusBarNotification sbn(String p,int id,String t,String x,String grande,int flags){ Notification.Builder b=new Notification.Builder(c,"x").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(t).setContentText(x); if(grande!=null)b.setStyle(new Notification.BigTextStyle().bigText(grande)); return env(p,id,b.build(),flags);}
  StatusBarNotification env(String p,int id,Notification n,int f){ n.flags|=f; return new StatusBarNotification(p,p,id,null,1,1,0,n,android.os.Process.myUserHandle(),System.currentTimeMillis()); }
  @Test public void todo() throws Exception {
    c=RuntimeEnvironment.getApplication();
    ActivityController0 z=null;
    MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get(); foto(a,"ui1.png");
    Shadows.shadowOf(c).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT,Manifest.permission.BLUETOOTH_SCAN,Manifest.permission.POST_NOTIFICATIONS);
    BluetoothAdapter ad=((BluetoothManager)c.getSystemService(Context.BLUETOOTH_SERVICE)).getAdapter(); Shadows.shadowOf(ad).setEnabled(true); Shadows.shadowOf(ad).setState(BluetoothAdapter.STATE_ON);
    Conf.p(c).edit().putString("mac","00:11:22:33:44:55").putString("nombre","P25").putBoolean("activo",true).commit();
    org.robolectric.android.controller.ServiceController<WatchService> s=Robolectric.buildService(WatchService.class).create().startCommand(0,1);
    espera(()->Estado.estado==Estado.CONECTADO); assertEquals(76,Estado.bateria); assertEquals("V1.3P25_360x360",Estado.firmware);
    Listener l=Robolectric.buildService(Listener.class).create().get();
    Person yo=new Person.Builder().setName("Yo").build(), ma=new Person.Builder().setName("Mamá").build();
    Notification.MessagingStyle ms=new Notification.MessagingStyle(yo).addMessage("Hola",1,ma).addMessage("Qué tal 😂",2,ma);
    Notification w=new Notification.Builder(c,"x").setSmallIcon(android.R.drawable.ic_dialog_info).setStyle(ms).setContentTitle("Mamá").build();
    l.onNotificationPosted(env("com.whatsapp",1,w,0)); l.onNotificationPosted(env("com.whatsapp",1,w,0));
    ms.addMessage("ya voy",3,(Person)null); l.onNotificationPosted(env("com.whatsapp",1,new Notification.Builder(c,"x").setSmallIcon(android.R.drawable.ic_dialog_info).setStyle(ms).setContentTitle("Mamá").build(),0));
    l.onNotificationPosted(sbn("com.whatsapp",2,"WhatsApp","2 mensajes nuevos",null,Notification.FLAG_GROUP_SUMMARY));
    l.onNotificationPosted(sbn("com.whatsapp",3,"Mamá","📩 2 mensajes nuevos",null,0));
    l.onNotificationPosted(sbn("com.instagram.android",4,"ana_22","te envió un mensaje",null,0));
    l.onNotificationPosted(sbn("com.google.android.gm",5,"Juan Pérez","Tarea","Tarea\nAdjunto el informe",0));
    l.onNotificationPosted(sbn("com.zhiliaoapp.musically",6,"TikTok","A Luis le gustó tu video",null,0));
    l.onNotificationPosted(sbn("com.banco.app",7,"Banco","Tu clave es 1234",null,0));
    espera(()->GattFalso.avisos.size()>=4); Thread.sleep(500);
    System.out.println("AVISOS "+GattFalso.avisos+" "+GattFalso.canales); System.out.println("CANALES "+GattFalso.servicios);
    assertEquals(java.util.Arrays.asList("Mamá: Qué tal","ana_22: te envió un mensaje","Gmail: Juan Pérez: Tarea Adjunto el informe","TikTok: A Luis le gustó tu video"),GattFalso.avisos);
    assertEquals(java.util.Collections.singleton("6e400002-b5a3-f393-e0a9-e50e24dcca9f"),GattFalso.servicios);
    assertFalse(Estado.registro().contains("Tarea"));
    foto(a,"ui2.png");
    int n=GattFalso.conexiones; GattFalso.cortar(); espera(()->GattFalso.conexiones>n&&Estado.estado==Estado.CONECTADO);
    System.out.println(Estado.registro()); s.destroy(); assertEquals(Estado.APAGADO,Estado.estado);
  }
  static class ActivityController0{}
}
