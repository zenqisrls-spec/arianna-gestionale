package it.arianna.gestionale;
import android.accessibilityservice.AccessibilityService;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.view.accessibility.*;
import android.app.KeyguardManager;
import org.json.JSONObject;
import java.util.List;

public class WaAutomation extends AccessibilityService {
 static volatile WaAutomation instance;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private JSONObject active;
 private long deadline;
 private static final String PKG="com.whatsapp.w4b";
 @Override public void onServiceConnected(){instance=this;}
 @Override public void onInterrupt(){finish("unknown");}
 @Override public void onDestroy(){finish("unknown");instance=null;super.onDestroy();}
 public static void kick(){WaAutomation s=instance;if(s!=null)s.handler.post(s::startNext);}
 private boolean enabled(){return getSharedPreferences("gateway_config",0).getBoolean("wa_auto",false)&&getSharedPreferences("gateway_config",0).getBoolean("enabled",false);}
 private void startNext(){
  if(active!=null||!enabled())return;
  PowerManager pm=getSystemService(PowerManager.class);
  KeyguardManager km=getSystemService(KeyguardManager.class);
  if(!pm.isInteractive()||km.isKeyguardLocked())return;
  for(JSONObject j:WaQueue.pending(this)){
   String id=j.optString("id"),phone=j.optString("phone"),message=j.optString("message");
   if(!id.matches("[a-f0-9]{32}")||!phone.matches("\\+39[0-9]{8,11}")||message.trim().isEmpty())continue;
   android.content.SharedPreferences p=getSharedPreferences("wa_auto_attempt",0);
   if(p.contains(id))continue;
   if(!p.edit().putString(id,"armed").commit())return;
   active=j;deadline=SystemClock.elapsedRealtime()+20000;
   try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://wa.me/"+phone.substring(1)+"?text="+Uri.encode(message))).setPackage(PKG).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));handler.postDelayed(this::inspect,500);handler.postDelayed(()->{if(active!=null&&SystemClock.elapsedRealtime()>=deadline)finish("unknown");},21000);}catch(Exception e){finish("unknown");}
   return;
  }
 }
 @Override public void onAccessibilityEvent(AccessibilityEvent e){if(active!=null)inspect();}
 private void inspect(){
  if(active==null)return;
  if(!enabled()||SystemClock.elapsedRealtime()>deadline){finish("unknown");return;}
  AccessibilityNodeInfo root=getRootInActiveWindow();
  if(root==null||!PKG.contentEquals(root.getPackageName()))return;
  String phone=active.optString("phone").replaceAll("[^0-9]","");
  List<AccessibilityNodeInfo> titles=root.findAccessibilityNodeInfosByViewId(PKG+":id/conversation_contact_name");
  boolean match=false;
  for(AccessibilityNodeInfo n:titles){CharSequence t=n.getText();if(t!=null&&t.toString().replaceAll("[^0-9]","").equals(phone))match=true;}
  if(!match)return;
  List<AccessibilityNodeInfo> inputs=root.findAccessibilityNodeInfosByViewId(PKG+":id/entry");
  if(inputs.size()!=1||inputs.get(0).getText()==null||!active.optString("message").contentEquals(inputs.get(0).getText()))return;
  List<AccessibilityNodeInfo> buttons=root.findAccessibilityNodeInfosByViewId(PKG+":id/send");
  if(buttons.size()!=1||!buttons.get(0).isVisibleToUser()||!buttons.get(0).isEnabled()||!buttons.get(0).isClickable())return;
  String id=active.optString("id");
  if(!getSharedPreferences("wa_auto_attempt",0).edit().putString(id,"click_attempted").commit()){finish("unknown");return;}
  JSONObject job=active;active=null;
  boolean clicked=false;try{clicked=buttons.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK);}catch(Exception ignored){}
  active=job;
  finish(clicked?"submitted":"unknown");
 }
 private void finish(String state){
  if(active==null)return;
  String id=active.optString("id");active=null;
  getSharedPreferences("wa_auto_attempt",0).edit().putString(id,state).commit();
  getSharedPreferences("gateway_test",0).edit().putString(id+"_result",state).commit();
  // Never re-send an uncertain message. Keep the queue item for operator review.
  if(state.equals("submitted"))WaQueue.done(this,id);
 }
}
