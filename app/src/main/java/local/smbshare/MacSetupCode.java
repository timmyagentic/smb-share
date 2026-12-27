package local.smbshare;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Optional local QR handoff. A code can fill a form, never authorize a connection. */
final class MacSetupCode {
 private static final Pattern CODE=Pattern.compile(
   "smbshare://setup[?]host=([0-9.]{7,15})&user=([^&#?]{1,384})&share=PhoneInbox");
 final String host,user;
 private MacSetupCode(String host,String user){this.host=host;this.user=user;}

 static MacSetupCode parse(String raw){
  if(raw==null||raw.length()>512)return null;
  Matcher m=CODE.matcher(raw);
  if(!m.matches())return null;
  String host=m.group(1);
  String[] octets=host.split("[.]",-1);
  if(octets.length!=4)return null;
  for(String s:octets){
   if(s.isEmpty()||s.length()>3||s.length()>1&&s.charAt(0)=='0'||Integer.parseInt(s)>255)return null;
  }
  int second=Integer.parseInt(octets[1]);
  if(!octets[0].equals("10")&&!(octets[0].equals("172")&&second>=16&&second<=31)
     &&!host.startsWith("192.168."))return null;
  try{
   String user=URLDecoder.decode(m.group(2).replace("+","%2B"),"UTF-8");
   if(!user.matches("[\\p{L}\\p{M}0-9_+.@ -]{1,128}")||!user.equals(user.trim()))return null;
   return new MacSetupCode(host,user);
  }catch(IllegalArgumentException|UnsupportedEncodingException e){return null;}
 }
}
