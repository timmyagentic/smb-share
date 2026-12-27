package local.smbshare;

import java.net.URI;
import java.util.Locale;

/** The share is a single tree name. Only our opt-in inbox lives below it. */
final class Destination {
 static final String INBOX = "手机收件箱";
 final String host, share;
 Destination(String host, String share) { this.host = host; this.share = share; }

 static Destination parse(String input) {
  String address = input.trim();
  if (!address.regionMatches(true, 0, "smb://", 0, 6)) address = "smb://" + address;
  URI uri = URI.create(address.replace(" ", "%20"));
  String host = uri.getHost();
  if (host == null || host.contains(":") || uri.getUserInfo() != null ||
      uri.getQuery() != null || uri.getFragment() != null ||
      (uri.getPort() != -1 && uri.getPort() != 445) || uri.getRawAuthority().endsWith(":"))
   throw new IllegalArgumentException();
  String path = uri.getPath();
  if (path.startsWith("/")) path = path.substring(1);
  if (path.endsWith("/")) path = path.substring(0, path.length()-1);
  if (!path.isEmpty() && !validShare(path)) throw new IllegalArgumentException();
  return new Destination(host.toLowerCase(Locale.ROOT), path);
 }

 static boolean validShare(String name) {
  return name != null && !name.trim().isEmpty() && !name.equals(".") && !name.equals("..")
    && !name.equalsIgnoreCase("IPC$") && !name.equalsIgnoreCase("ADMIN$")
    && !name.matches(".*[\\\\/:\\p{Cntrl}\\p{Cf}].*") && !name.contains("\n") && !name.contains("\r");
 }

 static boolean visible(String name, int type) {
  return type == 0 && validShare(name) && !name.endsWith("$");
 }

 // A rediscovered name is only a hint. A changed address requires an explicit
 // login action and a matching, previously recorded server GUID before authentication.
 static boolean canOfferSaved(String host, String device, String oldHost, String oldDevice, String id) {
  if (oldHost.isEmpty()) return false;
  if (host.equals(oldHost)) return device.equals(host) || oldDevice.isEmpty() ||
    oldDevice.equals(oldHost) || oldDevice.equals(device);
  return !id.isEmpty() && !oldDevice.isEmpty() && !oldDevice.equals(oldHost) && oldDevice.equals(device);
 }

 static boolean personalCandidate(String name,String account) {
  if(!visible(name,0)||!name.equalsIgnoreCase(account))return false;
  return !name.matches("(?iu)public|shared|users|homes?|guest|admin|root|公共|共享|用户|访客|PhoneInbox|手机收件箱");
 }

 static String path(boolean inbox, String file) {
  return inbox ? INBOX + "\\" + file : file;
 }

 static String label(String share, boolean inbox) {
  return inbox ? share + " / " + INBOX : share;
 }
}
