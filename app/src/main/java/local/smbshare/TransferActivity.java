package local.smbshare;

import android.app.*;
import android.content.*;
import static local.smbshare.ShareUi.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;

/** Visible companion to the service. It never restarts a transfer on recreation. */
public class TransferActivity extends Activity {
 String batch;
 private boolean directShare;
 private long startedAt;
 private final Runnable returnToSender=()->{
  if(!isFinishing()&&hasWindowFocus()&&canNotify())finish();
 };
 private boolean canNotify(){
  NotificationManager manager=getSystemService(NotificationManager.class);
  NotificationChannel channel=manager.getNotificationChannel("result");
  return manager.areNotificationsEnabled()&&channel!=null&&channel.getImportance()!=NotificationManager.IMPORTANCE_NONE;
 }
 TextView title,percentage,detail,notice;
 ProgressBar progress;
 FrameLayout dial;
 Ring ring;
 Button cancel,close;
 boolean registered,failedToStart;
 final BroadcastReceiver receiver=new BroadcastReceiver(){public void onReceive(Context c,Intent i){refresh();}};
 @Override public void onCreate(Bundle saved){
  super.onCreate(saved);
  batch=getIntent().getStringExtra("batch");
  failedToStart=saved!=null&&saved.getBoolean("failedToStart");
  if(saved!=null&&UploadService.snapshot(batch)==null&&!UploadService.running)failedToStart=true;
  build();
  if(saved==null){
   ArrayList<Uri> files=getIntent().getParcelableArrayListExtra("uris");
   if(files!=null&&!files.isEmpty()&&batch!=null&&UploadService.snapshot(batch)==null){
    directShare=getIntent().getBooleanExtra("directShare",false);
    startedAt=SystemClock.elapsedRealtime();
    try{startForegroundService(UploadService.request(this,files,batch));}
    catch(RuntimeException e){failedToStart=true;}
   }
  }
  if(Build.VERSION.SDK_INT>=33)getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,()->handleBack());
  refresh();
 }
 @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putBoolean("failedToStart",failedToStart);}
 void build(){
  ShareUi ui=new ShareUi(this);
  ui.gap(16);
  ui.text(ui.root,"SMB 分享",22,INK,true);
  ui.space(2);
  dial=new FrameLayout(this);
  LinearLayout.LayoutParams frame=new LinearLayout.LayoutParams(ui.dp(208),ui.dp(208));
  frame.gravity=Gravity.CENTER_HORIZONTAL;
  ui.root.addView(dial,frame);
  ring=new Ring(this);dial.addView(ring);
  percentage=new TextView(this);
  percentage.setTextColor(GREEN);percentage.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
  percentage.setGravity(Gravity.CENTER);
  percentage.setAutoSizeTextTypeUniformWithConfiguration(18,46,1,android.util.TypedValue.COMPLEX_UNIT_SP);
  dial.addView(percentage,new FrameLayout.LayoutParams(ui.dp(176),ui.dp(116),Gravity.CENTER));
  progress=new ProgressBar(this);
  dial.addView(progress,new FrameLayout.LayoutParams(ui.dp(52),ui.dp(52),Gravity.CENTER));
  ui.gap(22);
  title=ui.center(ui.root,"",23,INK,true);
  detail=ui.center(ui.root,"",16,MUTED,false);
  ui.space(3);
  notice=ui.center(ui.root,"",15,MUTED,false);
  cancel=ui.button(ui.root,"取消",false,()->new AlertDialog.Builder(this)
    .setTitle("取消发送？").setMessage("已传文件会保留。")
    .setNegativeButton("继续",null).setPositiveButton("取消发送",(d,w)->{
     UploadService.Snapshot s=UploadService.snapshot(batch);
     if(s!=null&&s.active){UploadService.cancelled=true;cancel.setEnabled(false);cancel.setText("取消中…");}
    }).show());
  close=ui.button(ui.root,"完成",true,this::finish);
 }
 private static final class Ring extends View {
  private final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
  private int value;
  Ring(Context c){
   super(c);
   paint.setStyle(android.graphics.Paint.Style.STROKE);
   paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
  }
  void setPercent(int next){if(value!=next){value=next;invalidate();}}
  @Override protected void onDraw(android.graphics.Canvas canvas){
   float center=getWidth()/2f, radius=center*.93f;
   paint.setStrokeWidth(center*.1f);
   paint.setColor(0xffdbeae1);
   canvas.drawCircle(center,center,radius,paint);
   paint.setColor(GREEN);
   canvas.drawArc(center-radius,center-radius,center+radius,center+radius,-90,3.6f*value,false,paint);
  }
 }
 void refresh(){
  UploadService.Snapshot s=UploadService.snapshot(batch);
  boolean missing=s==null;
  boolean finished=failedToStart||(s!=null&&s.finished)||(missing&&!UploadService.running&&getIntent().getParcelableArrayListExtra("uris")==null);
  boolean success=s!=null&&s.finished&&s.percent==100;
  // Only close the original visible progress page, never a notification revisit.
  if(finished&&directShare){
   directShare=false;
   if(TransferPolicy.quickReturn(true,success,canNotify(),SystemClock.elapsedRealtime()-startedAt))
    close.postDelayed(returnToSender,600);
  }
  if(finished)getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  else getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  title.setText(failedToStart?"无法发送":missing?(finished?"无记录":"准备中…"):s.message);
  title.setTextColor(finished&&!success?0xffa12f1c:INK);
  detail.setText(failedToStart||missing?"":s.detail);
  detail.setVisibility(detail.length()==0?View.GONE:View.VISIBLE);
  dial.setVisibility(finished&&!success?View.GONE:View.VISIBLE);
  boolean active=s!=null&&s.percent>0;
  progress.setVisibility(active?View.GONE:View.VISIBLE);
  ring.setPercent(active?s.percent:0);
  percentage.setVisibility(active?View.VISIBLE:View.GONE);
  percentage.setText(s==null?"":s.percent+"%");
  notice.setVisibility(success?View.GONE:View.VISIBLE);
  notice.setText(finished?"请重新分享文件":"请勿锁屏或切换应用");
  cancel.setVisibility(!finished&&s!=null&&s.active?View.VISIBLE:View.GONE);
  close.setVisibility(finished?View.VISIBLE:View.GONE);close.setText(success?"完成":"返回");
 }
 @android.annotation.SuppressLint("UnspecifiedRegisterReceiverFlag")
 @Override protected void onStart(){super.onStart();if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,new IntentFilter(UploadService.UPDATE),Context.RECEIVER_NOT_EXPORTED);else registerReceiver(receiver,new IntentFilter(UploadService.UPDATE),"local.smbshare.INTERNAL",null);registered=true;refresh();}
 @Override protected void onPause(){
  directShare=false;
  close.removeCallbacks(returnToSender);
  super.onPause();
 }
 @Override protected void onStop(){if(registered){unregisterReceiver(receiver);registered=false;}super.onStop();}
 @android.annotation.SuppressLint("GestureBackNavigation") // API 33+ uses the native dispatcher registered above.
 @Override public void onBackPressed(){handleBack();}
 void handleBack(){
  UploadService.Snapshot s=UploadService.snapshot(batch);
  if(!failedToStart&&(s==null||!s.finished))new AlertDialog.Builder(this).setTitle("离开传输页？").setMessage("离开可能中断传输。").setNegativeButton("继续",null).setPositiveButton("离开",(d,w)->finish()).show();
  else finish();
 }
}
