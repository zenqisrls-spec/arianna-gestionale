package it.arianna.gestionale;
import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import android.net.Uri;
import android.telephony.SmsManager;
import org.json.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.*;
public class GatewayService extends Service {
 ScheduledExecutorService executor; String url,key; volatile boolean running;
 public IBinder onBind(Intent i){return null;}
 public int onStartCommand(Intent i,int flags,int id){
 if(running)return START_STICKY;
 android.content.SharedPreferences cfg=getSharedPreferences("gateway_config",0);
 url=cfg.getString("url","");key=cfg.getString("token","");if(!cfg.getBoolean("enabled",false)||!url.equals("https://snappy-darkslateblue-porpoise-64.hostingersite.com/gateway_test.php")||!key.matches("[a-f0-9]{64}")){stopSelf();return START_NOT_STICKY;}
 WaQueue.migrate(this); NotificationManager nm=getSystemService(NotificationManager.class);
 nm.createNotificationChannel(new NotificationChannel("gateway","Gateway TEST",NotificationManager.IMPORTANCE_LOW));
 if(Build.VERSION.SDK_INT>=34)startForeground(42,note("Avvio"),ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);else startForeground(42,note("Avvio"));
 running=true;executor=Executors.newSingleThreadScheduledExecutor();executor.scheduleWithFixedDelay(()->{try{poll();}catch(Exception e){show("Errore gateway: "+(e instanceof java.net.SocketTimeoutException?"timeout":e instanceof IOException && e.getMessage()!=null && e.getMessage().matches("HTTP [0-9]{3}")?e.getMessage():"connessione o esito incerto"));}},0,15,TimeUnit.SECONDS);return START_STICKY;
 }
 Notification note(String msg){return new Notification.Builder(this,"gateway").setContentTitle("Arianna Gateway TEST").setContentText(msg).setSmallIcon(android.R.drawable.stat_notify_sync).setOngoing(true).setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,GatewayActivity.class),PendingIntent.FLAG_IMMUTABLE)).build();}
 void show(String msg){NotificationManager nm=getSystemService(NotificationManager.class);nm.notify(42,note(msg));int count=WaQueue.pending(this).size();if(count>0){nm.createNotificationChannel(new NotificationChannel("gateway_wa_tasks","WhatsApp in attesa",NotificationManager.IMPORTANCE_HIGH));Intent i=new Intent(this,GatewayActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("open_wa",true);PendingIntent action=PendingIntent.getActivity(this,43,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);nm.notify(43,new Notification.Builder(this,"gateway_wa_tasks").setSmallIcon(android.R.drawable.stat_notify_chat).setContentTitle("WhatsApp: "+count+" in attesa").setContentText("Tocca per aprire il prossimo messaggio").setContentIntent(action).setOnlyAlertOnce(true).setOngoing(true).build());}else nm.cancel(43);}
 JSONObject post(JSONObject j)throws Exception{HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();try{c.setInstanceFollowRedirects(false);c.setConnectTimeout(10000);c.setReadTimeout(10000);c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Authorization","Bearer "+key);c.setRequestProperty("Content-Type","application/json");try(OutputStream o=c.getOutputStream()){o.write(j.toString().getBytes(StandardCharsets.UTF_8));}if(c.getResponseCode()!=200)throw new IOException("HTTP "+c.getResponseCode());try(InputStream in=c.getInputStream()){ByteArrayOutputStream o=new ByteArrayOutputStream();byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){o.write(buf,0,n);if(o.size()>65536)throw new IOException("response too large");}return new JSONObject(o.toString("UTF-8"));}}finally{c.disconnect();}}
 void report(String id,String state)throws Exception{post(new JSONObject().put("op","report").put("id",id).put("state",state));}
 void poll()throws Exception{
 if(!running)return;
 android.content.SharedPreferences results=getSharedPreferences("gateway_test",0);for(java.util.Map.Entry<String,?> entry:results.getAll().entrySet()){String k=entry.getKey();if(k.matches("[a-f0-9]{32}_result")){report(k.substring(0,32),(String)entry.getValue());results.edit().remove(k).commit();}}
 JSONObject job=post(new JSONObject().put("op","poll")).optJSONObject("job");if(job==null){WaAutomation.kick();show(!WaQueue.pending(this).isEmpty()?"Connesso — WhatsApp da confermare nell’app":"Connesso — in attesa di test");return;}
 String id=job.getString("id"),phone=job.getString("phone"),message=job.getString("message");
 if(!id.matches("[a-f0-9]{32}")||!phone.matches("\\+39[0-9]{8,11}")||message.length()>480){report(id,"failed");return;}
 android.content.SharedPreferences prefs=getSharedPreferences("gateway_test",0);
 if(prefs.contains(id)){report(id,"unknown");return;}
 if(!prefs.edit().putString(id,"claimed").commit()){report(id,"failed");return;}
 if(!job.getString("channel").equals("sms")){if(!WaQueue.add(this,id,phone,message,job.optLong("created",System.currentTimeMillis()/1000))){report(id,"unknown");return;}report(id,"wa_ready");WaAutomation.kick();show("WhatsApp: in coda");return;}
 SmsManager sm=SmsManager.getDefault();ArrayList<String> parts=sm.divideMessage(message);
 ArrayList<PendingIntent> sent=new ArrayList<>();
 for(int n=0;n<parts.size();n++){Intent cb=new Intent(this,GatewayResultReceiver.class).setData(Uri.parse("ariannagateway://"+id+"/"+n)).putExtra("id",id).putExtra("part",n).putExtra("total",parts.size());sent.add(PendingIntent.getBroadcast(this,0,cb,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_ONE_SHOT));}
 prefs.edit().putString("url",url).apply();
 // Report submitted before handing off: uncertain sends are never automatically repeated.
 report(id,"submitted");try{sm.sendMultipartTextMessage(phone,null,parts,sent,null);show("SMS affidato alla SIM");}catch(Exception e){report(id,"unknown");show("SMS: esito incerto, non reinviare");}
 }
 public void onDestroy(){running=false;if(executor!=null)executor.shutdownNow();getSystemService(NotificationManager.class).cancel(43);super.onDestroy();}
}