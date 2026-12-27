package local.smbshare;
import android.app.*;import android.content.*;import android.net.Uri;import android.os.*;import android.view.*;import android.widget.*;import static local.smbshare.ShareUi.*;import java.util.*;
public class MainActivity extends Activity {
 final ArrayList<Uri> files=new ArrayList<>();String batch=UUID.randomUUID().toString();
 TextView status,summary,folder,detail;
 String selectionNames="";
 ProgressBar progress;
 Button primary,secondary,connect;
 boolean registered=false,autoPending=false;
 final BroadcastReceiver receiver=new BroadcastReceiver(){public void onReceive(Context c,Intent i){refresh();maybeAutoUpload();}};
 @Override public void onCreate(Bundle b){
  super.onCreate(b);
  if(b==null){
   String action=getIntent().getAction();
   if(!Intent.ACTION_VIEW.equals(action))readIntent(getIntent());
   autoPending=!files.isEmpty()&&(Intent.ACTION_SEND.equals(action)||Intent.ACTION_SEND_MULTIPLE.equals(action));
  }else{
   ArrayList<Uri> restored=b.getParcelableArrayList("files");if(restored!=null)files.addAll(restored);
   batch=b.getString("batch",batch);autoPending=b.getBoolean("autoPending",false);
  }
  build();
  if(b!=null&&!autoPending&&!files.isEmpty())previewSelection();
  if(b==null&&Intent.ACTION_VIEW.equals(getIntent().getAction())){
   String code=getIntent().getDataString();
   if(MacSetupCode.parse(code)==null)Toast.makeText(this,"配置码无效，请选 Mac",Toast.LENGTH_LONG).show();
   else if(UploadService.running)Toast.makeText(this,"传完再扫码",Toast.LENGTH_LONG).show();
   else startActivityForResult(new Intent(this,ConnectActivity.class).putExtra("macCode",code),9);
  }else if(b==null&&!Vault.prefs(this).contains("secret"))settings();
 }
 @Override protected void onSaveInstanceState(Bundle state){
  super.onSaveInstanceState(state);state.putParcelableArrayList("files",files);state.putString("batch",batch);state.putBoolean("autoPending",autoPending);
 }
 @Override protected void onPostResume(){super.onPostResume();maybeAutoUpload();}
 void maybeAutoUpload(){
  if(autoPending&&!files.isEmpty()&&Vault.prefs(this).contains("secret")&&!UploadService.running){
   autoPending=false;startUpload();
  }
 }
 void readIntent(Intent i){
  files.clear();batch=UUID.randomUUID().toString();
  if(Intent.ACTION_SEND.equals(i.getAction()))add(i.getParcelableExtra(Intent.EXTRA_STREAM));
  if(Intent.ACTION_SEND_MULTIPLE.equals(i.getAction())){ArrayList<Uri> list=i.getParcelableArrayListExtra(Intent.EXTRA_STREAM);if(list!=null)for(Uri u:list)add(u);}
  if(files.isEmpty()&&i.getClipData()!=null)for(int n=0;n<i.getClipData().getItemCount();n++)add(i.getClipData().getItemAt(n).getUri());
  if(!files.isEmpty()&&!UploadService.running){UploadService.message="";UploadService.detail="";UploadService.percent=0;}
 }
 void add(Uri u){if(u!=null&&"content".equals(u.getScheme())&&!files.contains(u))files.add(u);}
 void build(){
  ShareUi ui=new ShareUi(this);
  LinearLayout bar=ui.actions();
  bar.setGravity(Gravity.CENTER_VERTICAL);
  TextView title=ui.text(bar,"SMB 分享",22,INK,true);
  title.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
  connect=ui.link(bar,"设置",this::settings);
  connect.setLayoutParams(new LinearLayout.LayoutParams(-2,-2));
  ui.space(2);
  LinearLayout target=ui.card();
  target.setPadding(ui.dp(16),ui.dp(36),ui.dp(16),ui.dp(30));
  ImageView mac=new ImageView(this);
  mac.setImageResource(R.drawable.ic_mac);mac.setBackground(ui.background(PALE));
  mac.setScaleType(ImageView.ScaleType.FIT_CENTER);
  mac.setPadding(ui.dp(20),ui.dp(20),ui.dp(20),ui.dp(20));
  LinearLayout.LayoutParams icon=new LinearLayout.LayoutParams(ui.dp(92),ui.dp(92));
  icon.gravity=Gravity.CENTER_HORIZONTAL;icon.bottomMargin=ui.dp(15);
  target.addView(mac,icon);
  summary=ui.center(target,"",23,INK,true);
  folder=ui.center(target,"",16,MUTED,false);
  ui.gap(14);
  status=ui.center(ui.root,"",18,GREEN,true);
  detail=ui.center(ui.root,"",15,MUTED,false);
  progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
  ui.root.addView(progress,new LinearLayout.LayoutParams(-1,ui.dp(12)));
  ui.space(3);
  primary=ui.button(ui.root,"",true,()->{});
  secondary=ui.button(ui.root,"",false,this::choose);
  refresh();
 }
 void choose(){
  if(UploadService.running)return;
  Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE)
      .putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
  startActivityForResult(i,8);
 }
 // Never block the UI or the automatic share path on a document provider.
 private void previewSelection(){
  selectionNames="";
  if(files.isEmpty())return;
  String selection=batch;
  ArrayList<Uri> first=new ArrayList<>(files.subList(0,Math.min(3,files.size())));
  new Thread(()->{
   ArrayList<String> labels=new ArrayList<>();
   for(Uri file:first){
    String column=android.provider.OpenableColumns.DISPLAY_NAME;
    try(android.database.Cursor cursor=getContentResolver().query(file,new String[]{column},null,null,null)){
     if(cursor==null||!cursor.moveToFirst())continue;
     String name=cursor.getString(cursor.getColumnIndexOrThrow(column));
     if(name!=null&&!name.trim().isEmpty())labels.add(Names.safe(name));
    }catch(RuntimeException unavailable){/* Keep the count when a provider omits metadata. */}
   }
   runOnUiThread(()->{
    if(!isDestroyed()&&!isFinishing()&&selection.equals(batch)){
     selectionNames=String.join("\n",labels);refresh();
    }
   });
  },"smb-selection").start();
 }
 void refresh(){
  if(summary==null)return;
  SharedPreferences prefs=Vault.prefs(this);
  boolean ready=prefs.contains("secret"),running=UploadService.running;
  String target=Destination.label(prefs.getString("share",""),prefs.getBoolean("inbox",false));
  summary.setText(ready?prefs.getString("device",prefs.getString("host","")):"未连接");
  folder.setText(ready?target:"请选择 Mac");
  String message=UploadService.message;
  boolean failed=UploadService.FAILED.equals(message);
  UploadService.Snapshot own=UploadService.snapshot(batch);
  boolean selected=!files.isEmpty()&&!(own!=null&&own.finished&&own.percent==100);
  boolean preview=selected&&!running&&(message.isEmpty()||own==null);
  boolean single=files.size()==1&&!selectionNames.isEmpty();
  String heading=preview?(single?selectionNames:"已选 "+files.size()+" 个文件"):message;
  status.setText(heading);status.setTextColor(failed?0xffa12f1c:GREEN);
  status.setVisibility(heading.isEmpty()?View.GONE:View.VISIBLE);
  String body=preview?(single?"":selectionNames):message.isEmpty()?"":UploadService.detail;
  detail.setText(body);
  detail.setVisibility(body.isEmpty()?View.GONE:View.VISIBLE);
  progress.setVisibility(running?View.VISIBLE:View.GONE);
  progress.setIndeterminate(running&&UploadService.percent==0);
  progress.setProgress(UploadService.percent);
  String action=running?"取消":!ready?"连接":!selected?"选文件":failed?"重试":"发送";
  primary.setEnabled(true);primary.setText(action);
  primary.setOnClickListener(v->{
   if(running){if(UploadService.running){UploadService.cancelled=true;status.setText("取消中…");}return;}
   if(!ready)settings();else if(selected)startUpload();else choose();
  });
  secondary.setVisibility(!running&&(!ready||selected)?View.VISIBLE:View.GONE);
  secondary.setText(selected?"重选":"选文件");
  connect.setVisibility(!running&&ready?View.VISIBLE:View.GONE);
  connect.setText(failed&&selected?"修改连接":"设置");
 }
 // Older Android uses a signature permission instead of API 33 receiver flags.
 @android.annotation.SuppressLint("UnspecifiedRegisterReceiverFlag")
 @Override protected void onStart(){super.onStart();if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,new IntentFilter(UploadService.UPDATE),Context.RECEIVER_NOT_EXPORTED);else registerReceiver(receiver,new IntentFilter(UploadService.UPDATE),"local.smbshare.INTERNAL",null);registered=true;refresh();}
 @Override protected void onStop(){if(registered){unregisterReceiver(receiver);registered=false;}super.onStop();}
 @Override protected void onActivityResult(int req,int result,Intent data){
  super.onActivityResult(req,result,data);
  if(req==9){
   autoPending=result==RESULT_OK&&data!=null&&data.getBooleanExtra("send",false)&&!files.isEmpty();
   if(result==RESULT_OK){UploadService.message="";UploadService.detail="";UploadService.percent=0;}
   refresh();
  }else if(req==8&&result==RESULT_OK&&data!=null){
   autoPending=false;files.clear();batch=UUID.randomUUID().toString();add(data.getData());
   if(data.getClipData()!=null)for(int n=0;n<data.getClipData().getItemCount();n++)add(data.getClipData().getItemAt(n).getUri());
   UploadService.message="";previewSelection();refresh();
   if(!Vault.prefs(this).contains("secret"))settings();
  }
 }
 void settings(){
  if(UploadService.running){Toast.makeText(this,"传完再设置",Toast.LENGTH_SHORT).show();return;}
  UploadService.Snapshot own=UploadService.snapshot(batch);
  boolean pending=!files.isEmpty()&&(autoPending||!Vault.prefs(this).contains("secret")||
     own!=null&&own.finished&&UploadService.FAILED.equals(own.message));
  autoPending=false;
  startActivityForResult(new Intent(this,ConnectActivity.class).putExtra("pending",pending?files.size():0),9);
 }
 void startUpload(){
  if(files.isEmpty()||UploadService.running)return;
  autoPending=false;
  if(!Vault.prefs(this).contains("secret")){settings();return;}
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},9);
  Intent request=UploadService.request(this,files,batch);
  if(ShareActivity.needsPage(this,files)){
   Intent page=new Intent(this,TransferActivity.class).putParcelableArrayListExtra("uris",files).putExtra("batch",batch).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
   page.setClipData(request.getClipData());startActivity(page);
  }else startForegroundService(request);
  primary.setEnabled(false);
 }
}
