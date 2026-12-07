package it.arianna.gestionale;
import android.app.Activity;
import android.content.*;
public class GatewayResultReceiver extends BroadcastReceiver {
 public void onReceive(Context c,Intent i){
 String id=i.getStringExtra("id");if(id==null||!id.matches("[a-f0-9]{32}"))return;
 int n=i.getIntExtra("part",-1),total=i.getIntExtra("total",0);if(n<0||n>=total||total>30)return;
 SharedPreferences p=c.getSharedPreferences("gateway_test",0);
 p.edit().putInt(id+"_part_"+n,getResultCode()==Activity.RESULT_OK?1:-1).putInt(id+"_total",total).commit();
 boolean complete=true,ok=true;for(int j=0;j<total;j++){int x=p.getInt(id+"_part_"+j,0);if(x==0)complete=false;if(x!=1)ok=false;}
 if(complete)p.edit().putString(id+"_result",ok?"sent":"unknown").commit();
 }
}