package local.smbshare;

import static org.junit.Assert.*;
import java.io.IOException;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;

public class ShareCatalogTest {
 private static void string(ByteBuffer b,String value){
  int n=value.length()+1;
  b.putInt(n).putInt(0).putInt(n).put(value.getBytes(StandardCharsets.UTF_16LE)).putShort((short)0);
  while(b.position()%4!=0)b.put((byte)0);
 }
 private static byte[] response(int status,int resume){
  ByteBuffer b=ByteBuffer.allocate(256).order(ByteOrder.LITTLE_ENDIAN);
  b.putInt(1).putInt(1).putInt(8).putInt(3).putInt(9).putInt(3);
  b.putInt(10).putInt(0).putInt(11);
  b.putInt(12).putInt(1).putInt(0);
  b.putInt(13).putInt(0).putInt(0);
  string(b,"测试");string(b,"备注");string(b,"Printer");string(b,"IPC$");
  b.putInt(3).putInt(15).putInt(resume).putInt(status);
  return Arrays.copyOf(b.array(),b.position());
 }
 @Test public void sharedDisksOnlyAndResume() throws Exception {
  Set<String> names=new HashSet<>();
  assertEquals(42,ShareCatalog.page(response(234,42),names));
  assertEquals(0,ShareCatalog.page(response(0,42),names));
  assertEquals(Collections.singleton("测试"),names);
 }
 @Test public void invalidCountsLengthsAndErrorsFallBackSafely(){
  for(int p:new int[]{0,4,12,20,60,68}){
   byte[] r=response(0,0);
   ByteBuffer.wrap(r).order(ByteOrder.LITTLE_ENDIAN).putInt(p,Integer.MAX_VALUE);
   assertThrows(IOException.class,()->ShareCatalog.page(r,new HashSet<>()));
  }
  assertThrows(IOException.class,()->ShareCatalog.page(response(234,0),new HashSet<>()));
  assertThrows(IOException.class,()->ShareCatalog.page(response(5,1),new HashSet<>()));
 }
 @Test public void noPartialResultsFromTruncatedPages(){
  byte[] r=response(0,0);
  for(int i=0;i<r.length;i++){
   byte[] shortPage=Arrays.copyOf(r,i);
   assertThrows(IOException.class,()->ShareCatalog.page(shortPage,new HashSet<>()));
  }
 }
 @Test public void explicitServerNameIncludesTerminatorPaddingAndLevel() {
  for(String host:new String[]{"192.168.1.5","studio.local","mini"}){
   String unc="\\\\"+host+"\0";
   byte[] req=ShareCatalog.request(2,0,host);
   ByteBuffer b=ByteBuffer.wrap(req).order(ByteOrder.LITTLE_ENDIAN);
   assertEquals(req.length,b.getShort(8));
   assertEquals(req.length-24,b.getInt(16));
   assertNotEquals(0,b.getInt(24));
   assertEquals(unc.length(),b.getInt(28));
   assertEquals(0,b.getInt(32));
   assertEquals(unc.length(),b.getInt(36));
   assertEquals(unc,new String(req,40,2*unc.length(),StandardCharsets.UTF_16LE));
   int level=(40+2*unc.length()+3)&~3;
   assertEquals(1,b.getInt(level));
   assertEquals(1,b.getInt(level+4));
   assertEquals(-1,b.getInt(level+20));
  }
 }
 @Test public void validatesFramesAndCalls() throws Exception {
  byte[] r=ShareCatalog.request(4,57,"studio.local");
  ByteBuffer b=ShareCatalog.frame(r,r.length,0,4);
  assertEquals(15,b.getShort(22));
  assertEquals(57,b.getInt(r.length-4));
  assertThrows(IOException.class,()->ShareCatalog.frame(r,r.length,0,3));
  assertThrows(IOException.class,()->ShareCatalog.frame(r,r.length-1,0,4));
  assertThrows(IOException.class,()->ShareCatalog.frame(r,r.length,2,4));
  assertEquals(72,ShareCatalog.bind().length);
 }
}
