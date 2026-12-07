package it.arianna.gestionale;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.*;
import android.telephony.SmsManager;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import java.util.UUID;

public class GatewayActivity extends Activity {
 EditText phone,body,endpoint,token; String activeWaId=""; TextView status; Button sms,wa;
 static final String SENT="it.arianna.gateway.SENT", DELIVERED="it.arianna.gateway.DELIVERED";
 BroadcastReceiver receiver=new BroadcastReceiver(){public void onReceive(Context c,Intent i){
  String id=i.getStringExtra("id"); int part=i.getIntExtra("part",0), total=i.getIntExtra("total",1);
  String result=(getResultCode()==Activity.RESULT_OK?(SENT.equals(i.getAction())?"Spedito alla rete":"Consegna segnalata dalla rete"):"Errore codice "+getResultCode());
  status.append("\n"+result+" — "+(part+1)+"/"+total+" ["+id+"]");
 }};
 public void onCreate(Bundle b){super.onCreate(b);
  LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(24,56,24,24);
  TextView title=new TextView(this);title.setText("Arianna Messaging Gateway — TEST 0.6");title.setTextSize(24);l.addView(title);
  TextView info=new TextView(this);info.setText("SMS dalla SIM. WhatsApp automatico sperimentale, solo a schermo sbloccato e numero verificabile.");l.addView(info);
  phone=new EditText(this);phone.setHint("+39...");phone.setInputType(3);l.addView(phone);
  body=new EditText(this);body.setHint("Messaggio di prova");body.setText("Test Arianna Gateway");l.addView(body);
  sms=new Button(this);sms.setText("Invia SMS di prova");l.addView(sms);sms.setOnClickListener(v->confirmSms());
  wa=new Button(this);wa.setText("Apri WhatsApp Business");l.addView(wa);wa.setOnClickListener(v->openWa());
  endpoint=new EditText(this);endpoint.setSingleLine(true);endpoint.setText("https://snappy-darkslateblue-porpoise-64.hostingersite.com/gateway_test.php");l.addView(endpoint);
 token=new EditText(this);token.setHint("Token dispositivo");token.setInputType(129);token.setText(getSharedPreferences("gateway_config",0).getString("token",""));l.addView(token); if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},8);
 Button start=new Button(this);start.setText("Avvia coda remota TEST");l.addView(start);start.setOnClickListener(v->{if(checkSelfPermission(Manifest.permission.SEND_SMS)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.SEND_SMS},7);return;}try{String url=endpoint.getText().toString().trim(),key=token.getText().toString().trim();if(!url.equals("https://snappy-darkslateblue-porpoise-64.hostingersite.com/gateway_test.php")||!key.matches("[a-f0-9]{64}"))throw new IllegalArgumentException("URL o token non valido");getSharedPreferences("gateway_config",0).edit().putString("token",key).putString("url",url).putBoolean("enabled",true).commit();Intent i=new Intent(this,GatewayService.class).putExtra("url",url).putExtra("token",key);startForegroundService(i);status.setText("Gateway avviato: controlla la notifica Android.");}catch(Exception e){status.setText(e.getMessage());}});
 Button stop=new Button(this);stop.setText("Ferma coda remota");l.addView(stop);stop.setOnClickListener(v->{getSharedPreferences("gateway_config",0).edit().putBoolean("enabled",false).commit();stopService(new Intent(this,GatewayService.class));status.setText("Gateway fermato");});
 CheckBox auto=new CheckBox(this);auto.setText("Invio automatico WhatsApp (sperimentale)");auto.setChecked(getSharedPreferences("gateway_config",0).getBoolean("wa_auto",false));l.addView(auto);
 auto.setOnCheckedChangeListener((v,on)->{getSharedPreferences("gateway_config",0).edit().putBoolean("wa_auto",on).commit();if(on){new AlertDialog.Builder(this).setTitle("Invio automatico WhatsApp").setMessage("Consenti ad Arianna di aprire la chat e premere Invia per i messaggi in coda, solo se numero e testo coincidono. Non è un'integrazione ufficiale WhatsApp. Gli esiti incerti non sono reinviati.").setNegativeButton("Annulla",(d,w)->auto.setChecked(false)).setPositiveButton("Impostazioni",(d,w)->startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))).show();}});
 Button access=new Button(this);access.setText("Impostazioni accessibilità WhatsApp");l.addView(access);access.setOnClickListener(v->startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)));
 Button contacts=new Button(this);contacts.setText("Consenti verifica contatti (facoltativo)");l.addView(contacts);contacts.setOnClickListener(v->requestPermissions(new String[]{Manifest.permission.READ_CONTACTS},9));
 Button diagnostic=new Button(this);diagnostic.setText("Ultimo esito WhatsApp");l.addView(diagnostic);diagnostic.setOnClickListener(v->{android.content.SharedPreferences d=getSharedPreferences("wa_diagnostic",0);status.setText(d.getString("state","Nessun esito")+" — "+d.getString("last","Nessuna diagnostica"));});
 WaQueue.migrate(this); Button pending=new Button(this);pending.setText("Apri prossimo WhatsApp in attesa");l.addView(pending);pending.setOnClickListener(v->nextWa()); Button done=new Button(this);done.setText("Conferma WhatsApp inviato manualmente");l.addView(done);done.setOnClickListener(v->{if(activeWaId.isEmpty()){status.setText("Apri prima il messaggio dalla coda.");return;}String id=activeWaId;new AlertDialog.Builder(this).setTitle("Conferma invio").setMessage("Hai verificato personalmente che il messaggio è stato inviato nella chat corretta?").setNegativeButton("No",null).setPositiveButton("Sì",(d,w)->{if(WaQueue.done(this,id)){activeWaId="";status.setText("Confermato manualmente. WhatsApp residui: "+WaQueue.pending(this).size());}else status.setText("Salvataggio non riuscito");}).show();}); status=new TextView(this);l.addView(status);ScrollView sc=new ScrollView(this);sc.addView(l);setContentView(sc);
  IntentFilter f=new IntentFilter();f.addAction(SENT);f.addAction(DELIVERED);
  if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,f,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(receiver,f);
  if(getIntent().getBooleanExtra("open_wa",false))nextWa();
 }
 protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);if(i.getBooleanExtra("open_wa",false))nextWa();}
 void nextWa(){java.util.ArrayList<org.json.JSONObject> q=WaQueue.pending(this);if(q.isEmpty()){status.setText("Nessun WhatsApp in attesa");return;}org.json.JSONObject j=q.get(0);activeWaId=j.optString("id");phone.setText(j.optString("phone"));body.setText(j.optString("message"));openWa();}
 String number(){String n=phone.getText().toString().replaceAll("[\\s()-]","");if(!n.matches("\\+[1-9][0-9]{7,14}"))throw new IllegalArgumentException("Inserisci il numero con prefisso internazionale, es. +39");return n;}
 String message(){String m=body.getText().toString();if(m.trim().isEmpty()||m.length()>1000)throw new IllegalArgumentException("Testo obbligatorio, massimo 1000 caratteri");return m;}
 void confirmSms(){try{String n=number(),m=message();new AlertDialog.Builder(this).setTitle("Conferma SMS").setMessage("Inviare al numero "+n+"? Possibili costi SIM.").setNegativeButton("Annulla",null).setPositiveButton("Invia",(d,w)->send(n,m)).show();}catch(Exception e){status.setText(e.getMessage());}}
 void send(String n,String m){if(checkSelfPermission(Manifest.permission.SEND_SMS)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.SEND_SMS},7);status.setText("Dopo il consenso premi nuovamente Invia.");return;}try{
 SmsManager manager=SmsManager.getDefault();ArrayList<String> parts=manager.divideMessage(m);ArrayList<PendingIntent> sent=new ArrayList<>(),delivered=new ArrayList<>();String id=UUID.randomUUID().toString().substring(0,8);
 for(int j=0;j<parts.size();j++){sent.add(pi(SENT,id,j,parts.size()));delivered.add(pi(DELIVERED,id,j,parts.size()));}
 status.setText("Richiesta alla SIM: "+id+" — attendere esito, non reinviare.");
 manager.sendMultipartTextMessage(n,null,parts,sent,delivered);
 }catch(Exception e){status.append("\nErrore: "+e.getMessage());}}
 PendingIntent pi(String action,String id,int j,int total){Intent i=new Intent(action).setPackage(getPackageName()).setData(Uri.parse("ariannagateway://"+id+"/"+j+"/"+action)).putExtra("id",id).putExtra("part",j).putExtra("total",total);return PendingIntent.getBroadcast(this,0,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_ONE_SHOT);}
 void openWa(){try{String n=number(),m=message();Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse("https://wa.me/"+n.substring(1)+"?text="+Uri.encode(m)));i.setPackage("com.whatsapp.w4b");startActivity(i);status.setText("Chat aperta: conferma manualmente. Invio non verificato.");}catch(Exception e){status.setText("WhatsApp Business non disponibile o dati non validi: "+e.getMessage());}}
 protected void onDestroy(){unregisterReceiver(receiver);super.onDestroy();}
}