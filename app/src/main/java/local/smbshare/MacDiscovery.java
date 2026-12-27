package local.smbshare;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.util.*;

/** One foreground discovery session. Older Android versions allow just one outstanding resolve. */
final class MacDiscovery implements NsdManager.DiscoveryListener {
 interface Listener {
  void changed(Map<String,String> devices);
  void unavailable();
 }
 private final Handler main = new Handler(Looper.getMainLooper());
 private final NsdManager nsd;
 private final Listener listener;
 private final Queue<NsdServiceInfo> pending = new ArrayDeque<>();
 private final Set<NsdServiceInfo> present = new HashSet<>();
 private final Map<NsdServiceInfo,String> resolved = new LinkedHashMap<>();
 private WifiManager.MulticastLock lock;
 private boolean stopped, resolving;

 MacDiscovery(Context context, Listener listener) {
  nsd = context.getSystemService(NsdManager.class);
  this.listener = listener;
  try {
   if (Build.VERSION.SDK_INT <= 33) {
    WifiManager wifi = context.getApplicationContext().getSystemService(WifiManager.class);
    if (wifi != null) {
     lock = wifi.createMulticastLock("smbshare:setup");
     lock.acquire();
    }
   }
   nsd.discoverServices("_smb._tcp.",NsdManager.PROTOCOL_DNS_SD,this);
  } catch (RuntimeException e) { main.post(this::failed); }
 }

 void stop() {
  if (stopped) return;
  stopped = true;
  main.removeCallbacksAndMessages(null);
  try { nsd.stopServiceDiscovery(this); } catch (RuntimeException ignored) {}
  if (lock != null && lock.isHeld()) lock.release();
 }
 private void failed() {
  if (stopped) return;
  stop();
  listener.unavailable();
 }
 @Override public void onStartDiscoveryFailed(String type,int code) { main.post(this::failed); }
 @Override public void onDiscoveryStarted(String type) {}
 @Override public void onDiscoveryStopped(String type) {}
 @Override public void onStopDiscoveryFailed(String type,int code) {}
 @Override public void onServiceFound(NsdServiceInfo service) {
  main.post(()->{
   if (stopped || present.size() >= 64) return;
   for (NsdServiceInfo old:present) if (sameService(service,old)) return;
   present.add(service);
   pending.add(service);
   resolveNext();
  });
 }
 @Override public void onServiceLost(NsdServiceInfo service) {
  main.post(()->{
   if (stopped) return;
   pending.removeIf(found -> sameService(service,found));
   present.removeIf(found -> sameService(service,found));
   resolved.keySet().removeIf(found -> sameService(service,found));
   emit();
  });
 }
 private boolean sameService(NsdServiceInfo a,NsdServiceInfo b) {
  return Objects.equals(a.getServiceName(),b.getServiceName()) &&
    (Build.VERSION.SDK_INT < 33 || Objects.equals(a.getNetwork(),b.getNetwork()));
 }
 private void emit() {
  Map<String,String> devices = new LinkedHashMap<>();
  for (Map.Entry<NsdServiceInfo,String> entry:resolved.entrySet())
   devices.put(entry.getValue(),entry.getKey().getServiceName());
  listener.changed(devices);
 }
 private void resolveNext() {
  if (stopped || resolving) return;
  while (!pending.isEmpty() && !present.contains(pending.peek())) pending.remove();
  if (pending.isEmpty()) return;
  NsdServiceInfo found = pending.remove();
  resolving = true;
  try {
   nsd.resolveService(found,new NsdManager.ResolveListener(){
    @Override public void onResolveFailed(NsdServiceInfo ignored,int code) { main.post(()->complete(found,null)); }
    @Override public void onServiceResolved(NsdServiceInfo info) { main.post(()->complete(found,info)); }
   });
  } catch (RuntimeException e) { complete(found,null); }
 }
 private void complete(NsdServiceInfo found,NsdServiceInfo info) {
  if (stopped) return;
  resolving = false;
  if (present.contains(found) && info != null && info.getPort()==445) {
   List<InetAddress> addresses = Build.VERSION.SDK_INT>=34 ? info.getHostAddresses() : Collections.singletonList(info.getHost());
   for (InetAddress addr:addresses) {
    if (addr instanceof Inet4Address && addr.isSiteLocalAddress()) {
     resolved.put(found,addr.getHostAddress());
     emit();
     break;
    }
   }
  }
  resolveNext();
 }
}
