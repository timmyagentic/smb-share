package local.smbshare;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.text.SpannableString;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.os.Build;
import android.text.InputType;
import android.view.*;
import android.widget.*;

/** Native layouts shared by setup, home and transfer. No network or credential state lives in the views. */
final class ShareUi {
 static final int INK=0xff18382e, MUTED=0xff496359, GREEN=0xff12634c, PALE=0xffe2f1e7, WHITE=0xffffffff;
 final Activity activity;
 final LinearLayout root;
 final ScrollView scroll;

 ShareUi(Activity activity) {
  this.activity=activity;
  scroll=new ScrollView(activity);
  scroll.setBackgroundColor(0xfff5f8f4);
  scroll.setFillViewport(true);
  root=column(null);
  root.setPadding(dp(22),dp(8),dp(22),dp(28));
  scroll.addView(root);
  scroll.setOnApplyWindowInsetsListener((v,in)->{
   if(Build.VERSION.SDK_INT>=30){
    android.graphics.Insets x=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.ime());
    v.setPadding(x.left,x.top,x.right,x.bottom);
   }else v.setPadding(in.getSystemWindowInsetLeft(),in.getSystemWindowInsetTop(),in.getSystemWindowInsetRight(),in.getSystemWindowInsetBottom());
   return in;
  });
  activity.setContentView(scroll);
 }
 ShareUi(Activity activity, String step, String title, int count, Runnable back) {
  this(activity);
  LinearLayout bar=column(root);
  bar.setOrientation(LinearLayout.HORIZONTAL);
  bar.setGravity(Gravity.CENTER_VERTICAL);
  TextView nav=text(bar,back==null?"稍后":"‹  返回",15,GREEN,true);
  nav.setMinHeight(dp(48));
  nav.setGravity(Gravity.CENTER_VERTICAL);
  nav.setMinWidth(dp(88));
  nav.setOnClickListener(v->{if(back==null)activity.finish();else back.run();});
  TextView marker=text(bar,step,14,MUTED,true);
  marker.setGravity(Gravity.END);
  marker.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
  TextView heading=text(root,title,29,INK,true);
  heading.setAccessibilityHeading(true);
  if(count>0) text(root,"待发送 "+count+" 个文件",14,GREEN,true);
 }

 int dp(int value){return Math.round(activity.getResources().getDisplayMetrics().density*value);}
 LinearLayout column(LinearLayout parent){
  LinearLayout box=new LinearLayout(activity);
  box.setOrientation(LinearLayout.VERTICAL);
  if(parent!=null)parent.addView(box,new LinearLayout.LayoutParams(-1,-2));
  return box;
 }
 GradientDrawable background(int color){
  GradientDrawable bg=new GradientDrawable();
  bg.setCornerRadius(dp(14));bg.setColor(color);
  return bg;
 }
 LinearLayout card(){
  LinearLayout box=column(root);
  box.setBackground(background(WHITE));
  box.setPadding(dp(16),dp(10),dp(16),dp(12));
  ((LinearLayout.LayoutParams)box.getLayoutParams()).topMargin=dp(14);
  return box;
 }
 TextView text(LinearLayout parent,String value,int size,int color,boolean bold){
  TextView v=new TextView(activity);
  v.setText(value);v.setTextColor(color);v.setTextSize(size);
  v.setLineSpacing(dp(2),1);v.setPadding(0,dp(5),0,dp(5));
  if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);
  parent.addView(v);
  return v;
 }
 TextView note(String value){return text(root,value,15,MUTED,false);}
 Button button(LinearLayout parent,String label,boolean primary,Runnable action){
  Button b=new Button(activity);
  b.setText(label);b.setTextSize(16);b.setAllCaps(false);
  b.setTextColor(primary?WHITE:GREEN);
  b.setTypeface(Typeface.DEFAULT_BOLD);
  b.setBackground(new RippleDrawable(ColorStateList.valueOf(primary?0x35ffffff:0x2412634c),background(primary?GREEN:PALE),null));
  b.setStateListAnimator(null);
  b.setMinHeight(dp(52));b.setPadding(dp(12),dp(10),dp(12),dp(10));
  b.setOnClickListener(v->action.run());
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(10);
  parent.addView(b,lp);
  return b;
 }
 Button link(LinearLayout parent,String label,Runnable action){
  Button b=button(parent,label,false,action);
  b.setMinHeight(dp(48));b.setTextSize(15);
  b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x1612634c),background(0x00000000),background(WHITE)));
  ((LinearLayout.LayoutParams)b.getLayoutParams()).topMargin=0;
  return b;
 }
 Button device(LinearLayout parent,String name,String ip,String tag,Runnable action){
  Button b=button(parent,name,false,action);
  b.setBackground(new RippleDrawable(ColorStateList.valueOf(PALE),background(WHITE),null));
  b.setPadding(dp(18),dp(16),dp(18),dp(16));
  b.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
  b.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_mac,0,R.drawable.ic_next,0);
  b.setCompoundDrawablePadding(dp(14));
  b.setTextColor(INK);b.setTextSize(17);
  if(!name.equals(ip)||!tag.isEmpty()){
   String address=name.equals(ip)?tag:ip+(tag.isEmpty()?"":"  ·  "+tag);
   SpannableString label=new SpannableString(name+"\n"+address);
   label.setSpan(new AbsoluteSizeSpan(14,true),name.length()+1,label.length(),0);
   label.setSpan(new ForegroundColorSpan(MUTED),name.length()+1,label.length(),0);
   b.setText(label);
   if(!tag.isEmpty()&&parent!=root){
    parent.removeView(b);parent.addView(b,0);
   }
  }
  return b;
 }
 LinearLayout actions(){
  LinearLayout row=column(root);row.setOrientation(LinearLayout.HORIZONTAL);
  return row;
 }
 void split(View v){
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
  lp.topMargin=dp(8);v.setLayoutParams(lp);
 }
 void space(float weight){
  root.addView(new Space(activity),new LinearLayout.LayoutParams(1,0,weight));
 }
 TextView center(LinearLayout box,String label,int size,int color,boolean bold){
  TextView t=text(box,label,size,color,bold);
  t.setLayoutParams(new LinearLayout.LayoutParams(-1,-2));
  t.setGravity(Gravity.CENTER);
  return t;
 }
 void gap(int size){root.addView(new Space(activity),new LinearLayout.LayoutParams(1,dp(size)));}
 EditText field(String label,String hint,String value,boolean password){
  LinearLayout box=card();
  TextView title=text(box,label,14,MUTED,true);
  EditText edit=new EditText(activity);
  edit.setId(View.generateViewId());title.setLabelFor(edit.getId());
  edit.setSaveEnabled(false);
  edit.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
  edit.setSingleLine();
  edit.setInputType(InputType.TYPE_CLASS_TEXT|(password?InputType.TYPE_TEXT_VARIATION_PASSWORD:InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));
  edit.setTextSize(17);edit.setMinHeight(dp(48));edit.setTextColor(INK);edit.setHintTextColor(MUTED);
  edit.setHint(hint);edit.setText(value);edit.setSelection(value.length());
  box.addView(edit,new LinearLayout.LayoutParams(-1,-2));
  return edit;
 }
 CheckBox check(String label,boolean checked){
  CheckBox c=new CheckBox(activity);c.setText(label);c.setChecked(checked);
  c.setTextSize(15);c.setTextColor(INK);c.setMinHeight(dp(48));
  root.addView(c,new LinearLayout.LayoutParams(-1,-2));return c;
 }
 void setInputsEnabled(boolean enabled){
  // Keep navigation available. Do not allow switching the selected destination
  // while the worker is validating the one that will receive the files.
  for(int i=1;i<root.getChildCount();i++)enable(root.getChildAt(i),enabled);
 }
 private void enable(View v,boolean enabled){
  v.setEnabled(enabled);
  if(v instanceof Button)v.setAlpha(enabled?1f:0.56f);
  if(v instanceof ViewGroup){
   ViewGroup group=(ViewGroup)v;
   for(int i=0;i<group.getChildCount();i++)enable(group.getChildAt(i),enabled);
  }
 }
 void help(String title,String content){
  LinearLayout box=card();
  box.setPadding(dp(16),dp(4),dp(16),dp(4));
  TextView heading=text(box,activity.getString(R.string.expand,title),16,GREEN,true);
  heading.setMinHeight(dp(48));heading.setGravity(Gravity.CENTER_VERTICAL);
  TextView body=text(box,content,15,INK,false);body.setVisibility(View.GONE);
  box.setFocusable(true);
  box.setOnClickListener(v->{
   boolean open=body.getVisibility()!=View.VISIBLE;
   body.setVisibility(open?View.VISIBLE:View.GONE);heading.setText(activity.getString(open?R.string.collapse:R.string.expand,title));
   if(open)scroll.post(()->scroll.smoothScrollTo(0,box.getTop()));
  });
 }
}
