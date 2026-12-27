package local.smbshare;
import static org.junit.Assert.*;
import org.junit.Test;

public class DestinationTest {
 @Test public void acceptsMacAddressesAndShareLinks() {
  assertEquals("192.168.1.4",Destination.parse(" 192.168.1.4 ").host);
  assertEquals("studio.local",Destination.parse("SMB://Studio.local:445/").host);
  assertEquals("收件箱 + 文稿",Destination.parse("smb://studio.local/收件箱%20+ 文稿/").share);
  assertEquals("Photos",Destination.parse("studio.local/Photos").share);
 }
 @Test public void rejectsAmbiguousOrCredentialBearingLinks() {
  for(String s:new String[]{"","smb://","https://test","smb://a@host/inbox","host:88","host:","host/a/b",
     "host/..","host/a%2Fb","host/a%5Cb","host/?u","host/#x","host/IPC$","host/%00","not a host"})
   assertThrows(s,IllegalArgumentException.class,()->Destination.parse(s));
 }
 @Test public void onlyNormalDiskSharesAreOffered() {
  assertTrue(Destination.visible("手机收件箱",0));
  assertFalse(Destination.visible("IPC$",0));
  assertFalse(Destination.visible("Hidden$",0));
  assertFalse(Destination.visible("Printer",1));
  assertFalse(Destination.visible("Sys",Integer.MIN_VALUE));
  assertFalse(Destination.visible("a\\b",0));
  assertFalse(Destination.visible("a\nb",0));
 }
 @Test public void changedAddressRequiresServiceNameAndPriorIdentity() {
  assertTrue(Destination.canOfferSaved("old","old","old","",""));
  assertTrue(Destination.canOfferSaved("new","Studio","old","Studio","prior"));
  assertFalse(Destination.canOfferSaved("new","Studio","old","Studio",""));
  assertFalse(Destination.canOfferSaved("new","Other","old","Studio","prior"));
  assertFalse(Destination.canOfferSaved("old","Other","old","Studio","prior"));
  assertFalse(Destination.canOfferSaved("new","old","old","old","prior"));
 }
 @Test public void personalFolderIsOnlyASuggestionForMatchingAccounts() {
  assertTrue(Destination.personalCandidate("Studio","studio"));
  assertFalse(Destination.personalCandidate("Other","studio"));
  for(String name:new String[]{"Public","shared","公共","root","guest","Hidden$","Users","PhoneInbox"})
   assertFalse(Destination.personalCandidate(name,name));
 }
 @Test public void tempAndFinalStayInTheSameChosenFolder() {
  assertEquals("手机收件箱\\.tmp",Destination.path(true,".tmp"));
  assertEquals("手机收件箱\\a (1).pdf",Destination.path(true,Names.numbered("a.pdf",1)));
  assertEquals("a.pdf",Destination.path(false,"a.pdf"));
 }
}
