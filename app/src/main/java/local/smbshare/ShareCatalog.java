package local.smbshare;

import com.hierynomus.msdtyp.AccessMask;
import com.hierynomus.mssmb2.SMB2CreateDisposition;
import com.hierynomus.mssmb2.SMB2ImpersonationLevel;
import com.hierynomus.mssmb2.SMB2ShareAccess;
import com.hierynomus.smbj.session.Session;
import com.hierynomus.smbj.share.NamedPipe;
import com.hierynomus.smbj.share.PipeShare;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * MS-SRVS NetrShareEnum (opnum 15, level 1) over the authenticated session's srvsvc pipe.
 * Only little-endian NDR32, context 0, no separate RPC authentication. Unsupported
 * replies fall back to manual entry. Bound remote counts before allocating anything.
 */
final class ShareCatalog {
 private static final int FRAGMENT=16384, MAX_ENTRIES=512;
 private static final UUID SRVSVC=UUID.fromString("4b324fc8-1670-01d3-1278-5a47bf6ee188");
 private static final UUID NDR=UUID.fromString("8a885d04-1ceb-11c9-9fe8-08002b104860");

 static List<String> folders(Session session) throws IOException {
  try (PipeShare ipc=(PipeShare)session.connectShare("IPC$");
       NamedPipe pipe=ipc.open("srvsvc",SMB2ImpersonationLevel.Impersonation,
        EnumSet.of(AccessMask.GENERIC_READ,AccessMask.GENERIC_WRITE),null,SMB2ShareAccess.ALL,SMB2CreateDisposition.FILE_OPEN,null)) {
   byte[] buf=new byte[FRAGMENT];
   bindAck(frame(buf,exchange(pipe,bind(),buf),12,0));
   Set<String> names=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
   String server=session.getConnection().getConnectionContext().getServerName();
   int resume=0;
   for(int call=1;call<=8;call++){
    int n=exchange(pipe,request(call,resume,server),buf);
    ByteArrayOutputStream result=new ByteArrayOutputStream();
    for(int part=0;part<16;part++){
     ByteBuffer f=frame(buf,n,2,call);
     int flags=f.get(3);
     check(((flags&1)!=0)==(part==0) && f.remaining()>=8 && f.getShort(20)==0);
     result.write(buf,24,n-24);
     if((flags&2)!=0)break;
     check(part<15);
     n=pipe.read(buf);
    }
    int next=page(result.toByteArray(),names);
    if(next==0)return new ArrayList<>(names);
    check(next!=resume);
    resume=next;
   }
   throw new IOException("Too many share pages");
  }
 }

 // macOS accepts separate SMB writes and reads on this pipe even when it
 // rejects the combined FSCTL_PIPE_TRANSCEIVE operation.
 private static int exchange(NamedPipe pipe,byte[] request,byte[] response) throws IOException {
  check(pipe.write(request)==request.length);
  return pipe.read(response);
 }

 private static void check(boolean ok) throws IOException {
  if(!ok)throw new IOException("Unsupported share list");
 }
 private static ByteBuffer header(int size,int type,int call){
  return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
    .putShort((short)5).put((byte)type).put((byte)3).putInt(16).putInt(size).putInt(call);
 }
 private static void syntax(ByteBuffer out,UUID id,int version){
  long high=id.getMostSignificantBits();
  out.putInt((int)(high>>>32)).putShort((short)(high>>>16)).putShort((short)high)
    .putLong(Long.reverseBytes(id.getLeastSignificantBits())).putInt(version);
 }
 static byte[] bind(){
  ByteBuffer b=header(72,11,0);
  b.putShort((short)FRAGMENT).putShort((short)FRAGMENT).putInt(0);
  b.putInt(1).putShort((short)0).putShort((short)1);
  syntax(b,SRVSVC,3);
  syntax(b,NDR,2);
  return b.array();
 }
 // A null ServerName can yield ERROR_INVALID_PARAMETER on macOS.
 // Marshal a non-null NDR conformant-varying UNC string, including its terminator.
 static byte[] request(int call,int resume,String host){
  String server="\\\\"+host+"\0";
  byte[] utf16=server.getBytes(StandardCharsets.UTF_16LE);
  int aligned=(utf16.length+3)&~3;
  int size=60+12+aligned;
  ByteBuffer b=header(size,0,call);
  b.putInt(size-24).putShort((short)0).putShort((short)15);
  b.putInt(0x20000).putInt(server.length()).putInt(0).putInt(server.length()).put(utf16);
  b.position(40+aligned);
  b.putInt(1).putInt(1).putInt(0x20004).putInt(0).putInt(0);
  return b.putInt(-1).putInt(0x20008).putInt(resume).array();
 }
 static ByteBuffer frame(byte[] bytes,int n,int type,int call) throws IOException {
  check(n>=16 && n<=bytes.length);
  ByteBuffer b=ByteBuffer.wrap(bytes,0,n).order(ByteOrder.LITTLE_ENDIAN);
  check(b.getShort()==5 && b.get()==type);
  b.get(); // flags
  check(b.getInt()==16 && b.getInt()==n && b.getInt()==call);
  return b;
 }
 private static void bindAck(ByteBuffer b) throws IOException {
  check(b.remaining()>=10);
  int results=(26+(b.getShort(24)&0xffff)+3)&~3;
  check(results+28<=b.limit() && b.get(results)==1 && b.getShort(results+4)==0);
  ByteBuffer expected=ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN);
  syntax(expected,NDR,2);
  for(int i=0;i<20;i++)check(b.get(results+8+i)==expected.get(i));
 }
 static int page(byte[] data,Set<String> names) throws IOException {
  ByteBuffer b=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
  check(b.remaining()>=20 && b.getInt()==1 && b.getInt()==1 && b.getInt()!=0);
  int count=b.getInt();
  check(count>=0 && count<=MAX_ENTRIES);
  if(b.getInt()!=0){
   check(b.remaining()>=4+count*12 && b.getInt()==count);
   int rows=b.position();
   b.position(rows+count*12);
   // SHARE_INFO_1 has a name pointer, type and remark pointer. Strings are deferred.
   for(int i=0;i<count;i++){
    int pos=rows+i*12;
    check(b.getInt(pos)!=0);
    String name=string(b);
    if(b.getInt(pos+8)!=0)string(b);
    if(Destination.visible(name,b.getInt(pos+4)))names.add(name);
   }
  }else check(count==0);
  check(b.remaining()>=12 && names.size()<=MAX_ENTRIES);
  b.getInt(); // total entries
  int resume=0;
  if(b.getInt()!=0){check(b.remaining()>=8);resume=b.getInt();}
  int status=b.getInt();
  check(!b.hasRemaining() && (status==0 || (status==234 && resume!=0)));
  return status==0?0:resume;
 }
 private static String string(ByteBuffer b) throws IOException {
  check(b.remaining()>=12);
  int max=b.getInt(),offset=b.getInt(),length=b.getInt();
  check(offset==0 && max<=65536 && length>0 && length<=max && length<=b.remaining()/2);
  int end=b.position()+length*2;
  int aligned=(end+3)&~3;
  check(aligned<=b.limit() && b.getShort(end-2)==0);
  String value=new String(b.array(),b.position(),length*2-2,StandardCharsets.UTF_16LE);
  b.position(aligned);
  return value;
 }
}
