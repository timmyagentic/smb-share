package local.smbshare;
import org.junit.Test;
import static org.junit.Assert.*;

public class MacSetupCodeTest {
 private String code(String host,String user){
  return "smbshare://setup?host="+host+"&user="+user+"&share=PhoneInbox";
 }
 @Test public void localHandoffOnly(){
  assertEquals("studio",MacSetupCode.parse(code("192.168.1.4","studio")).user);
  assertEquals("测试 User",MacSetupCode.parse(code("10.1.2.3","%E6%B5%8B%E8%AF%95%20User")).user);
  assertEquals("172.31.2.4",MacSetupCode.parse(code("172.31.2.4","studio")).host);
 }
 @Test public void rejectsOtherNetworksAndInjectedFields(){
  for(String host:new String[]{"127.0.0.1","169.254.0.1","8.8.8.8","172.32.1.1","10.0.0.300","10.001.1.1","10...1","test.local","10.1.1.1:4444"})
   assertNull(MacSetupCode.parse(code(host,"studio")));
  for(String user:new String[]{"","%","a%0Ab","a%2Fb","x&pass=x","admin%00","%20test"})
   assertNull(MacSetupCode.parse(code("192.168.1.5",user)));
  assertNull(MacSetupCode.parse(code("192.168.1.5","studio")+"&send=true"));
  assertNull(MacSetupCode.parse(code("192.168.1.5","studio").replace("PhoneInbox","Public")));
 }
}
