package it.arianna.gestionale;
import android.content.*;
import org.json.*;
import java.util.*;
public final class WaQueue {
 static SharedPreferences prefs(Context c){return c.getSharedPreferences("gateway_wa_fifo",0);}
 static synchronized void migrate(Context c){
  SharedPreferences old=c.getSharedPreferences("gateway_wa",0);
  String id=old.getString("id",""),phone=old.getString("phone",""),message=old.getString("message","");
  if(id.matches("[a-f0-9]{32}")&&!phone.isEmpty()&&add(c,id,phone,message,0))old.edit().clear().commit();
 }
 static synchronized boolean add(Context c,String id,String phone,String message,long created){
  if(!id.matches("[a-f0-9]{32}")||!phone.matches("\\+39[0-9]{8,11}"))return false;
  SharedPreferences p=prefs(c);if(p.contains(id))return true;
  try{return p.edit().putString(id,new JSONObject().put("id",id).put("phone",phone).put("message",message).put("created",created).put("done",false).toString()).commit();}catch(Exception e){return false;}
 }
 static synchronized ArrayList<JSONObject> pending(Context c){
  ArrayList<JSONObject> list=new ArrayList<>();
  for(Map.Entry<String,?> entry:prefs(c).getAll().entrySet())try{JSONObject j=new JSONObject((String)entry.getValue());if(!j.optBoolean("done"))list.add(j);}catch(Exception ignored){}
  list.sort(Comparator.comparingLong((JSONObject j)->j.optLong("created")).thenComparing(j->j.optString("id")));return list;
 }
 static synchronized boolean done(Context c,String id){
  try{SharedPreferences p=prefs(c);JSONObject j=new JSONObject(p.getString(id,""));j.put("done",true);j.remove("message");j.remove("phone");return p.edit().putString(id,j.toString()).commit();}catch(Exception e){return false;}
 }
}