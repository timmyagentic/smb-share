package local.smbshare;

import android.app.Activity;
import android.content.*;
import android.os.*;
import android.text.method.PasswordTransformationMethod;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import static local.smbshare.ShareUi.*;

/** Only a verified destination can leave setup. The caller retains the original share intent. */
public final class ConnectActivity extends Activity {
 private final ExecutorService io=Executors.newSingleThreadExecutor();
 private ShareUi ui;
 private SharedPreferences saved;
 private MacDiscovery discovery;
 private LinearLayout devices;
 private TextView search;
 private Runnable back;
 private int pending;
 private String host="",device="",suggestion="",user="",password="",serverId="";
 private boolean busy,started,offerSaved,fromCode;
 private Button lastDevice;
 private int generation;

 @Override protected void onCreate(Bundle state){
  super.onCreate(state);
  saved=Vault.prefs(this);
  pending=getIntent().getIntExtra("pending",0);
  if(Build.VERSION.SDK_INT>=33)getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::navigateBack);
  MacSetupCode code=MacSetupCode.parse(getIntent().getStringExtra("macCode"));
  if(code==null)findMac();else importCode(code);
 }
 private void importCode(MacSetupCode code){
  // Imported hints always require new authentication, even on a familiar IP.
  fromCode=true;offerSaved=false;host=code.host;device=code.host;
  suggestion="PhoneInbox";user=code.user;serverId="";
  login();
 }
 @Override protected void onStart(){super.onStart();started=true;startDiscovery();}
 @Override protected void onStop(){started=false;stopDiscovery();super.onStop();}
 @Override protected void onDestroy(){generation++;password="";io.shutdownNow();super.onDestroy();}
 @android.annotation.SuppressLint("GestureBackNavigation") // API 33+ uses the native dispatcher registered above.
 @Override public void onBackPressed(){navigateBack();}
 private void navigateBack(){if(back==null)finish();else back.run();}
 private void hideKeys(){
  View focus=getCurrentFocus();
  if(focus!=null)getSystemService(InputMethodManager.class).hideSoftInputFromWindow(focus.getWindowToken(),0);
 }
 private void page(String step,String title,Runnable previous){
  hideKeys();stopDiscovery();devices=null;generation++;busy=false;back=previous;
  ui=new ShareUi(this,step,title,pending,previous);
  getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
 }
 private void stopDiscovery(){if(discovery!=null){discovery.stop();discovery=null;}}
 private void startDiscovery(){
  if(!started||devices==null||discovery!=null)return;
  devices.removeAllViews();
  search.setText("正在查找…  请连接同一网络");
  if(lastDevice!=null)lastDevice.setVisibility(View.VISIBLE);
  discovery=new MacDiscovery(this,new MacDiscovery.Listener(){
   @Override public void changed(Map<String,String> found){
    devices.removeAllViews();
    search.setText(found.isEmpty()?"正在查找…  请连接同一网络":"仅选择可信设备");
    boolean rediscovered=false;
    for(Map.Entry<String,String> item:found.entrySet()){
     String ip=item.getKey(),name=item.getValue().replaceAll("[\\p{Cntrl}\\p{Cf}]","").trim();
     String label=name.isEmpty()?ip:name;
     boolean previous=known(ip,label);
     rediscovered|=previous;
     String tag=previous?(ip.equals(saved.getString("host",""))?"上次":"新地址"):"";
     ui.device(devices,label,ip,tag,()->select(ip,label,""));
    }
    if(lastDevice!=null)lastDevice.setVisibility(rediscovered?View.GONE:View.VISIBLE);
   }
   @Override public void unavailable(){
    search.setText(R.string.discovery_unavailable);
   }
  });
 }
 private void findMac(){
  password="";user="";serverId="";fromCode=false;
  page("1 / 3","选择 Mac",null);

  if(saved.contains("secret")){
   String ip=saved.getString("host","");
   String label=saved.getString("device",ip);
   lastDevice=ui.device(ui.root,label,ip,"上次",()->select(ip,label,""));
  }
  search=ui.text(ui.root,"",15,MUTED,false);
  devices=ui.column(ui.root);
  startDiscovery();
  LinearLayout row=ui.actions();
  ui.split(ui.link(row,"手动添加",this::manual));
  ui.split(ui.link(row,"刷新",()->{stopDiscovery();startDiscovery();}));
  ui.help("开启共享","Mac 系统设置 → 通用 → 共享。\n打开文件共享 → ⓘ → 选项，启用 SMB 并勾选账户。\n也可在 Mac 打开 smb.timmyagentic.si/#how，选择助手或终端。");
  ui.help("找不到 Mac？","唤醒 Mac，连接同一可信网络。检查局域网权限，避开访客 Wi-Fi。仍找不到可手动添加。");
 }
 private void manual(){
  page("1 / 3","手动添加",this::findMac);
  EditText field=ui.field("地址或配置码","如 smb://192.168.1.8","",false);
  ui.note("请勿粘贴密码");
  ui.button(ui.root,"下一步",true,()->{
   try{
    String input=field.getText().toString().trim();
    MacSetupCode code=MacSetupCode.parse(input);
    if(code!=null){importCode(code);return;}
    Destination d=Destination.parse(input);
    select(d.host,d.host,d.share);
   }catch(IllegalArgumentException e){field.setError("地址无效，仅支持一个共享名和端口 445");}
  });
  ui.help("查看地址","Mac 系统设置 → 通用 → 共享 → 文件共享旁的 ⓘ。支持 IP、主机名或含共享名的地址。");
 }
 private boolean known(String address,String name){
  return saved.contains("secret") && Destination.canOfferSaved(address,name,saved.getString("host",""),
    saved.getString("device",""),saved.getString("serverId",""));
 }
 private void select(String address,String name,String share){
  host=address;device=name;suggestion=share;user="";password="";serverId="";
  offerSaved=known(host,device);
  if(offerSaved){
   user=saved.getString("user","");
   if(suggestion.isEmpty())suggestion=saved.getString("share","");
  }
  login();
 }
 private String caption(){return device.equals(host)?host:device+"  ·  "+host;}
 private void login(){
  password="";
  page("2 / 3","登录 Mac",this::findMac);
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  ui.text(ui.root,caption(),16,GREEN,true);
  if(fromCode)ui.note("请与 Mac 助手核对地址和账户。");

  EditText username=ui.field("账户","姓名或账户名",user,false);
  boolean moved=offerSaved&&!host.equals(saved.getString("host",""));
  if(moved)ui.note("地址已变。复用账户前，请在 Mac 核对新地址。");
  EditText secret=ui.field("密码",offerSaved?"留空沿用原密码":"Mac 登录密码","",true);
  ui.check("显示密码",false).setOnCheckedChangeListener((v,yes)->{
   int cursor=secret.getSelectionStart();
   secret.setTransformationMethod(yes?null:PasswordTransformationMethod.getInstance());
   secret.setSelection(Math.max(cursor,0));
  });
  TextView feedback=ui.note("密码仅在本机加密保存");
  ui.button(ui.root,moved?"确认地址并登录":"登录",true,()->{
   if(busy)return;
   user=username.getText().toString().trim();
   String entered=secret.getText().toString();
   if(user.isEmpty()){username.setError("请输入账户");return;}
   boolean reuse=entered.isEmpty()&&offerSaved&&user.equals(saved.getString("user",""));
   if(entered.isEmpty()&&!reuse){secret.setError("请输入密码");return;}
   String expected=reuse?saved.getString("serverId",""):"";
   String address=host,account=user;
   secret.setText("");
   work(feedback,"登录中…",false,()->{
    String pass=reuse?Vault.password(this):entered;
    SmbAccess.Catalog result=SmbAccess.browse(address,expected,account,pass);
    return ()->{password=pass;serverId=result.id;folders(result);};
   });
  });
  ui.help("登录帮助","访达按 ⇧⌘H，窗口顶部是账户名。用电脑登录密码，勿填 Apple 账户密码。");
 }
 private void folders(SmbAccess.Catalog catalog){
  page("3 / 3","接收位置",this::login);
  ui.text(ui.root,device+"  ·  "+user,15,MUTED,false);
  if(catalog.unavailable)ui.note("无法读取列表，请填写共享名。");
  else if(catalog.names.isEmpty())ui.note("暂无共享，请在 Mac 添加后刷新。");
  RadioGroup choices=new RadioGroup(this);
  RadioButton personal=null;
  choices.setBackground(ui.background(WHITE));
  choices.setPadding(ui.dp(12),ui.dp(4),ui.dp(12),ui.dp(4));
  LinearLayout.LayoutParams listParams=new LinearLayout.LayoutParams(-1,-2);
  listParams.topMargin=ui.dp(12);
  ui.root.addView(choices,listParams);
  for(String name:catalog.names){
   RadioButton row=new RadioButton(this);
   row.setId(View.generateViewId());row.setText(name);row.setTextSize(17);
   row.setMinHeight(ui.dp(54));row.setPadding(ui.dp(8),0,0,0);row.setTextColor(INK);
   choices.addView(row,new LinearLayout.LayoutParams(-1,-2));
   // Never infer a public folder or a home directory as the default.
   if(Destination.personalCandidate(name,user))personal=row;
   boolean dedicated=suggestion.isEmpty() && (name.equalsIgnoreCase("PhoneInbox")||
      name.equals(Destination.INBOX)&&catalog.names.size()==1);
   if(dedicated || name.equalsIgnoreCase(suggestion))choices.check(row.getId());
  }
  boolean manual=catalog.names.isEmpty()||(!suggestion.isEmpty()&&choices.getCheckedRadioButtonId()==-1);
  EditText custom=ui.field("共享名称","如 手机收件箱",manual?suggestion:"",false);
  View input=(View)custom.getParent();
  input.setVisibility(manual?View.VISIBLE:View.GONE);
  if(manual)choices.setVisibility(View.GONE);
  LinearLayout tools=ui.actions();
  Button toggle=ui.link(tools,manual?"列表":"手动输入",()->{});
  ui.split(toggle);
  if(catalog.names.isEmpty())toggle.setVisibility(View.GONE);
  else{
   toggle.setOnClickListener(v->{
    boolean show=input.getVisibility()!=View.VISIBLE;
    input.setVisibility(show?View.VISIBLE:View.GONE);choices.setVisibility(show?View.GONE:View.VISIBLE);
    toggle.setText(show?"列表":"手动输入");
   });
  }
  boolean previous=offerSaved&&saved.getBoolean("inbox",false);
  CheckBox inbox=ui.check("存入子目录「手机收件箱」",previous);
  if(personal!=null&&!manual&&choices.getCheckedRadioButtonId()==-1){
   RadioButton candidate=personal;
   ui.button(ui.root,"选「"+candidate.getText()+"」并建收件箱",false,()->{
    choices.setVisibility(View.VISIBLE);input.setVisibility(View.GONE);
    toggle.setText(R.string.manual_share);
    choices.check(candidate.getId());inbox.setChecked(true);
   });
   ui.note("请确认这是你的个人目录。");
  }
  TextView feedback=ui.note("请选择私人目录。验证时会清理测试文件。");
  ui.button(ui.root,pending>0?"发送":"保存",true,()->{
   if(busy)return;
   RadioButton selected=choices.findViewById(choices.getCheckedRadioButtonId());
   String share=input.getVisibility()==View.VISIBLE?custom.getText().toString().trim():
     selected==null?"":selected.getText().toString();
   if(!Destination.validShare(share)){feedback.setText("请选择或输入共享名");return;}
   boolean child=inbox.isChecked();
   String address=host,account=user,pass=password,id=serverId;
   work(feedback,"验证中 · "+Destination.label(share,child)+"…",true,()->{
    SmbAccess.verify(address,id,account,pass,share,child);
    return ()->save(share,child,feedback);
   });
  });
  ui.split(ui.link(tools,"刷新",()->{
   String address=host,account=user,pass=password,id=serverId;
   work(feedback,"刷新中…",false,()->{
    SmbAccess.Catalog result=SmbAccess.browse(address,id,account,pass);
    return ()->folders(result);
   });
  }));
  ui.help("如何添加？","Mac 文件共享 → ⓘ → ＋。添加文件夹，给自己「读与写」权限，再刷新。勾选子目录会自动创建手机收件箱。");
 }
 private void save(String share,boolean child,TextView feedback){
  if(UploadService.running){feedback.setText("传输中，稍后再保存");return;}
  try {
   Vault.save(this,host,share,user,password,device,serverId,child);
   password="";
   setResult(RESULT_OK,new Intent().putExtra("send",pending>0));
   finish();
  }catch(Exception e){feedback.setText("保存失败，解锁手机后重试");}
 }
 private void work(TextView status,String message,boolean folder,Callable<Runnable> job){
  if(busy)return;
  busy=true;hideKeys();ui.setInputsEnabled(false);
  int ticket=generation;
  status.setTextColor(MUTED);
  status.setText(message);
  io.execute(()->{
   try{
    Runnable update=job.call();
    runOnUiThread(()->{if(ticket==generation&&!isFinishing()){busy=false;ui.setInputsEnabled(true);update.run();}});
   }catch(Exception e){
    runOnUiThread(()->{
     if(ticket!=generation||isFinishing())return;
     busy=false;ui.setInputsEnabled(true);
     status.setText(SmbAccess.explain(e,folder));
     status.setTextColor(0xffa12f1c);
    });
   }
  });
 }
}
