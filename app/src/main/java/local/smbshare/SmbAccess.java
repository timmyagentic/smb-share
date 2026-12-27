package local.smbshare;

import com.hierynomus.msdtyp.AccessMask;
import com.hierynomus.msfscc.FileAttributes;
import com.hierynomus.mssmb2.*;
import com.hierynomus.smbj.*;
import com.hierynomus.smbj.auth.AuthenticationContext;
import com.hierynomus.smbj.connection.Connection;
import com.hierynomus.smbj.session.Session;
import com.hierynomus.smbj.share.DiskShare;
import com.hierynomus.smbj.share.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.TimeUnit;

final class SmbAccess {
 static SMBClient client(int timeout) {
  return new SMBClient(SmbConfig.builder().withTimeout(timeout, TimeUnit.SECONDS)
    .withSoTimeout(timeout, TimeUnit.SECONDS).withSecurityProvider(new AndroidSecurityProvider())
    .withTransportLayerFactory(new WriteTransportFactory()).build());
 }

 static class DifferentServer extends IOException {}
 static class InvalidAccount extends IOException {}
 static class CleanupFailed extends IOException {}

 static String serverId(Connection c) {
  UUID id = c.getConnectionContext().getServerGuid();
  return id == null || id.equals(new UUID(0,0)) ? "" : id.toString();
 }

 // A GUID detects accidental address reuse. It is not a trusted certificate.
 static Session login(Connection c, String expected, String user, String password) throws IOException {
  if (!expected.isEmpty() && !expected.equals(serverId(c))) throw new DifferentServer();
  char[] secret = password.toCharArray();
  try {
   Session session = c.authenticate(new AuthenticationContext(user,secret,""));
   if (session.isGuest() || session.isAnonymous()) throw new InvalidAccount();
   return session;
  } finally { Arrays.fill(secret,'\0'); }
 }

 static final class Catalog {
  final String id;
  final List<String> names;
  final boolean unavailable;
  Catalog(String id, List<String> names, boolean unavailable) {
   this.id = id; this.names = names; this.unavailable = unavailable;
  }
 }

 static Catalog browse(String host, String expected, String user, String password) throws IOException {
  try (SMBClient client = client(8); Connection c = client.connect(host);
       Session s = login(c,expected,user,password)) {
   try {
    return new Catalog(serverId(c),ShareCatalog.folders(s),false);
   } catch (IOException | RuntimeException unsupported) {
    // Some servers permit connecting by name but do not expose SRVSVC.
    return new Catalog(serverId(c),Collections.emptyList(),true);
   }
  }
 }

 static File create(DiskShare disk, String path) {
  return disk.openFile(path,EnumSet.of(AccessMask.GENERIC_WRITE,AccessMask.DELETE),
   EnumSet.of(FileAttributes.FILE_ATTRIBUTE_NORMAL),SMB2ShareAccess.ALL,SMB2CreateDisposition.FILE_CREATE,
   EnumSet.of(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE));
 }

 static void verify(String host, String id, String user, String password, String share, boolean inbox) throws IOException {
  try (SMBClient client = client(8); Connection c = client.connect(host);
       Session s = login(c,id,user,password); DiskShare disk = (DiskShare)s.connectShare(share)) {
   if (inbox) {
    try { disk.mkdir(Destination.INBOX); }
    catch (SMBApiException e) {
     if (e.getStatusCode() != 0xC0000035L || !disk.folderExists(Destination.INBOX)) throw e;
    }
   }
   // The uploader requires create, write, rename without overwrite and cleanup rights.
   String path = Destination.path(inbox, ".smbshare-" + UUID.randomUUID() + ".part");
   File probe = create(disk,path);
   try (File file = probe) {
    if (file.write(new byte[]{1},0) != 1) throw new IOException();
    file.rename(path + ".check",false);
    path += ".check";
   } finally {
    try { disk.rm(path); }
    catch (RuntimeException e) { throw new CleanupFailed(); }
   }
  }
 }

 static String explain(Exception e, boolean folder) {
  for (Throwable t = e; t != null; t = t.getCause()) {
   if (t instanceof DifferentServer) return "设备已变，请核对 Mac 后重新登录。";
   if (t instanceof CleanupFailed) return "清理失败，请检查 .smbshare- 测试文件和删除权限。";
   if (t instanceof InvalidAccount || t instanceof SMBApiException &&
       ((SMBApiException)t).getStatusCode() == 0xC000006DL)
    return "请核对账户、密码和 SMB 授权。";
   if (t instanceof SMBApiException) {
    final long code = ((SMBApiException)t).getStatusCode();
    if (code == 0xC00000CCL || code == 0xC0000034L || code == 0xC000003AL || code == 0xC000000FL)
     return "找不到文件夹，请核对共享名。";
    if (code == 0xC000007FL) return "Mac 空间不足。";
    return folder ? "无法写入。请授予「读与写」权限，或换目录。"
      : "登录失败，请检查 SMB 账户授权。";
   }
  }
  return "请唤醒 Mac，检查网络和文件共享。";
 }
}
