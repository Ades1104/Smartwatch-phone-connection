package com.ades.reloj;
import static org.junit.Assert.*;
import java.util.*;
import org.junit.Test;
public class ProtoTest {
  static String h(byte[] b){StringBuilder s=new StringBuilder();for(byte x:b)s.append(String.format("%02X ",x));return s.toString().trim();}
  @Test public void vectoresReales(){
    assertEquals("DF 00 0D 1E 03 01 00 00 08 68 72 79 66 69 6E 65 31",h(Proto.saludo()));
    assertEquals("DF 00 06 04 02 01 1A 00 01 01",h(Proto.trama(2,0x1A,(byte)1)));
    byte[] r={(byte)0xFD,0,5,0x17,3,0,0,0x11,1}; List<Proto.Trama> l=new Proto.Lector().meter(r);
    assertEquals(1,l.size()); assertTrue(l.get(0).ack); assertEquals(3,l.get(0).cat); assertEquals(1,l.get(0).estado);
  }
  @Test public void fragmentosYBasura(){
    Proto.Lector q=new Proto.Lector(); byte[] a=Proto.aviso(8,"Hola"); int n=0;
    q.meter(new byte[]{1,2,3}); for(byte b:a) n+=q.meter(new byte[]{b}).size(); assertEquals(1,n);
  }
  @Test public void hora(){ byte[] b=Proto.hora(2026,12,29,23,45,30);
    int y=(b[9]&0xFF)>>2, m=(b[9]&3)<<2|(b[10]&0xFF)>>6, d=(b[10]&0x3E)>>1, H=(b[10]&1)<<4|(b[11]&0xFF)>>4, M=(b[11]&15)<<2|(b[12]&0xFF)>>6, S=b[12]&63;
    assertEquals("26 12 29 23 45 30",y+" "+m+" "+d+" "+H+" "+M+" "+S); }
  @Test public void textos(){
    assertEquals("Mamá: Qué tal ñ",Proto.componer("WhatsApp",true,"Mamá ❤️","Qué tal 😂 ñ"));
    assertEquals("Gmail: Juan: Tarea",Proto.componer("Gmail",false,"Juan","Tarea"));
    assertEquals("TikTok: Nuevo comentario",Proto.componer("TikTok",false,"TikTok","Nuevo comentario"));
    assertEquals("Ana: (emoji)",Proto.componer("WhatsApp",true,"Ana","😂😂"));
    assertTrue(Proto.esResumen("📩 2 mensajes nuevos")); assertTrue(Proto.esResumen("5 mensajes de 2 chats"));
    assertFalse(Proto.esResumen("tengo 2 mensajes nuevos")); 
    String largo=String.join("",Collections.nCopies(300,"ñ")); assertTrue(Proto.aviso(8,largo).length<=9+3+180);
  }
}
