package local.smbshare;
final class TransferPolicy {
 static final long LIMIT=32L*1024*1024;
 static boolean quickReturn(boolean directShare,boolean success,boolean canNotify,long elapsedMs){
  return directShare&&success&&canNotify&&elapsedMs>=0&&elapsedMs<=3000;
 }
 static boolean needsPage(long[] sizes){
  long total=0;
  for(long size:sizes){if(size<0||size>=LIMIT-total)return true;total+=size;}
  return false;
 }
}
