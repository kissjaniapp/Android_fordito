package hu.kissjani.hangfordito;
import android.Manifest;
import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.speech.*;
import android.speech.tts.*;
import android.widget.*;
import android.view.*;
import java.util.*;
import com.google.mlkit.nl.translate.*;
import com.google.mlkit.common.model.DownloadConditions;

public class MainActivity extends Activity {
 boolean en, reverse, continuous, aloud, offline, active, busy, ready, talking, visible;
 boolean conversation;
 float speed;
 int generation;
 SpeechRecognizer recognizer;
 TextToSpeech tts;
 Translator translator;
 TextView status, original, translated;
 Button mic, direction;
 SpeechRecognizer modelRecognizer;
 boolean preparingTranslation, resumeAfterMicPermission;
 LinearLayout root;
 android.content.SharedPreferences prefs;
 Handler handler=new Handler(Looper.getMainLooper());
 String last="", lastSource="";
 boolean lastReverse;
 String tr(String hu,String eng){return en?eng:hu;}
 @Override public void onCreate(Bundle b){super.onCreate(b);
 prefs=getSharedPreferences("settings",0);
 en=prefs.getBoolean("en",false); reverse=prefs.getBoolean("reverse",false);
 continuous=prefs.getBoolean("continuous",false); aloud=prefs.getBoolean("aloud",true);
 offline=prefs.getBoolean("offline",false); speed=prefs.getFloat("speed",1f);
 conversation=prefs.getBoolean("conversation",false);
 tts=new TextToSpeech(this,s->{ready=s==TextToSpeech.SUCCESS;});
 tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
 public void onStart(String id){}
 public void onDone(String id){runOnUiThread(()->finishSpeech(id));}
 public void onError(String id){runOnUiThread(()->finishSpeech(id));}
 });
 screen();
 }
 void save(){prefs.edit().putBoolean("en",en).putBoolean("reverse",reverse).putBoolean("continuous",continuous).putBoolean("aloud",aloud).putBoolean("offline",offline).putBoolean("conversation",conversation).putFloat("speed",speed).apply();}
 int dp(int n){return (int)(n*getResources().getDisplayMetrics().density);}
 TextView label(String s,int size){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setPadding(dp(8),dp(10),dp(8),dp(10));root.addView(v);return v;}
 Button button(String s,Runnable r){Button v=new Button(this);v.setAllCaps(false);v.setText(s);root.addView(v);v.setOnClickListener(w->r.run());return v;}
 void screen(){
 ScrollView scroll=new ScrollView(this);root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(20),dp(32),dp(20),dp(24));scroll.addView(root);setContentView(scroll);
 label(tr("AI Hangfordító","AI Voice Translator"),28);
 button(tr("Beállítások","Settings"),()->settings());
 direction=button(dir(),()->{stop();reverse=!reverse;save();direction.setText(dir());});
 button(tr("Fordítási nyelvi csomag letöltése","Download translation pack"),this::prepareTranslation);
 button(tr("Beszédfelismerési csomag","Speech recognition pack"),this::downloadSpeechPack);
 label(tr("Felismert beszéd","Recognized speech"),16);original=label(lastSource,22);
 label(tr("Fordítás","Translation"),16);translated=label(last,24);
 mic=button(tr("🎙 Beszéd indítása","🎙 Start listening"),()->{if(active||busy||talking)stop();else begin();});
 button(tr("Szöveg beírása és fordítása","Type and translate"),this::typeText);
 button(tr("Fordítás felolvasása","Read translation aloud"),()->{if(!last.isEmpty()){stop();speak(last,lastReverse);}});
 if(conversation)button(tr("Másik beszélő","Other speaker"),()->{stop();reverse=!reverse;save();direction.setText(dir());begin();});
 button(tr("Előzmények","History"),()->new AlertDialog.Builder(this).setTitle(tr("Előzmények","History")).setMessage(prefs.getString("history","")).setPositiveButton("OK",null).setNeutralButton(tr("Törlés","Clear"),(d,w)->prefs.edit().remove("history").apply()).show());
 status=label(tr("Készen áll","Ready"),16);
 label(tr("A beszédfelismerő és a fordító két külön csomagot használ. A beszédfelismerő internetet is használhat.","Speech recognition and translation use separate packs. Speech recognition may use the internet."),14);
 }
 String dir(){return reverse?tr("Magyar → Angol","Hungarian → English"):tr("Angol → Magyar","English → Hungarian");}
 void settings(){stop();LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(20),dp(8),dp(20),dp(8));
 Switch language=new Switch(this);language.setText(tr("English kezelőfelület","English interface"));language.setChecked(en);box.addView(language);
 Switch cont=new Switch(this);cont.setText(tr("Folyamatos fordítás","Continuous translation"));cont.setChecked(continuous);box.addView(cont);
 Switch conv=new Switch(this);conv.setText(tr("Beszélgetés mód (kézi nyelvváltás)","Conversation (manual language switching)"));conv.setChecked(conversation);box.addView(conv);
 Switch voice=new Switch(this);voice.setText(tr("Automatikus felolvasás","Automatic speech output"));voice.setChecked(aloud);box.addView(voice);
 Switch local=new Switch(this);local.setText(tr("Csak helyi beszédfelismerés (ha elérhető)","On-device speech recognition only (if available)"));local.setChecked(offline);box.addView(local);
 TextView speedLabel=new TextView(this);speedLabel.setText(tr("Felolvasás sebessége","Speech speed"));box.addView(speedLabel);
 SeekBar bar=new SeekBar(this);bar.setMax(8);bar.setProgress(Math.round((speed-.6f)*10));box.addView(bar);
 new AlertDialog.Builder(this).setTitle(tr("Beállítások","Settings")).setView(box).setPositiveButton(tr("Mentés","Save"),(d,w)->{en=language.isChecked();continuous=cont.isChecked();conversation=conv.isChecked();aloud=voice.isChecked();offline=local.isChecked();speed=.6f+bar.getProgress()/10f;save();screen();}).setNegativeButton(tr("Mégse","Cancel"),null).show();
 }
 void begin(){if(!visible||preparingTranslation)return;if(modelRecognizer!=null)stop();if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},1);return;}active=true;listen();}
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==1&&g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED){if(visible)begin();else resumeAfterMicPermission=true;}}
 void listen(){if(!active||!visible)return;final int token=++generation;
 if(recognizer!=null){recognizer.destroy();recognizer=null;}
 try {recognizer=createRecognizer();}catch(RuntimeException e){fail(tr("Nem sikerült elindítani a beszédfelismerőt.","Could not start speech recognition."));return;}
 if(recognizer==null){speechProblem(SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,offline);return;}
 final Intent i=speechIntent();
 final boolean localOnly=offline;
 recognizer.setRecognitionListener(new RecognitionListener(){
 public void onReadyForSpeech(Bundle p){if(token==generation)status.setText(tr("Figyelek…","Listening…"));}
 public void onBeginningOfSpeech(){} public void onRmsChanged(float v){} public void onBufferReceived(byte[] b){} public void onEndOfSpeech(){}
 public void onError(int e){if(token!=generation)return;if(continuous&&(e==SpeechRecognizer.ERROR_NO_MATCH||e==SpeechRecognizer.ERROR_SPEECH_TIMEOUT)){handler.postDelayed(()->{if(token==generation)listen();},500);}else if(e==SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE||e==SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED) speechProblem(e,localOnly);else fail(tr("Beszédfelismerési hiba: ","Speech recognition error: ")+e);}
 public void onResults(Bundle b){if(token!=generation)return;ArrayList<String> a=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);if(a==null||a.isEmpty()){fail(tr("Nem hallottam beszédet.","No speech detected."));return;}convert(a.get(0),token);}
 public void onPartialResults(Bundle b){if(token!=generation)return;ArrayList<String> a=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);if(a!=null&&!a.isEmpty())original.setText(a.get(0));}
 public void onEvent(int e,Bundle b){}
 });

 mic.setText(tr("Leállítás","Stop"));status.setText(tr("Indítás…","Starting…"));try{recognizer.startListening(i);}catch(Exception e){fail(e.toString());}
 }
 Intent speechIntent(){
  Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
  i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
  i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,reverse?"hu-HU":"en-US");
  i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true);
  i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,offline);
  return i;
 }
 SpeechRecognizer createRecognizer(){
  if(offline){
   if(Build.VERSION.SDK_INT>=31&&SpeechRecognizer.isOnDeviceRecognitionAvailable(this))return SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
  }else if(SpeechRecognizer.isRecognitionAvailable(this))return SpeechRecognizer.createSpeechRecognizer(this);
  return null;
 }
 String spokenLanguage(){return reverse?tr("magyar","Hungarian"):tr("angol","English");}
 void speechProblem(int code,boolean localOnly){
  String message=code==SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
   ?tr("A(z) "+spokenLanguage()+" beszédfelismerési csomag még nem érhető el (13). Ez nem a fordítási csomag.","The "+spokenLanguage()+" speech recognition pack is unavailable (13). It is separate from the translation pack.")
   :tr("A jelenlegi beszédfelismerő nem tudja használni ezt a nyelvet.","Current speech recognizer cannot use this language.");
  fail(message);
  if(!visible)return;
  AlertDialog.Builder d=new AlertDialog.Builder(this).setTitle(tr("Beszédfelismerés","Speech recognition"))
   .setMessage(message).setNegativeButton(tr("Bezárás","Close"),null)
   .setNeutralButton(tr("Szöveg beírása","Type text"),(a,b)->typeText());
  if(localOnly)d.setPositiveButton(tr("Hálózati mód bekapcsolása","Enable network mode"),(a,b)->{
   offline=false;save();status.setText(tr("Hálózati mód bekapcsolva. Indítsd újra a beszédet.","Network mode enabled. Start listening again."));
  });
  else if(code==SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)d.setPositiveButton(tr("Csomag letöltése","Download pack"),(a,b)->downloadSpeechPack());
  d.show();
 }
 void downloadSpeechPack(){
  stop();
  if(Build.VERSION.SDK_INT<33){status.setText(tr("Ezen az Android-verzión a rendszer beszédfelismerőjének beállításaiban tölthetsz le nyelvet.","On this Android version, download speech languages in your system speech recognition settings."));return;}
  try{
   modelRecognizer=createRecognizer();
   if(modelRecognizer==null){speechProblem(SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,offline);return;}
   int token=generation;
   Intent i=speechIntent();
   status.setText(tr("Beszédcsomag kérése: "+spokenLanguage(),"Requesting speech pack: "+spokenLanguage()));
   if(Build.VERSION.SDK_INT>=34){
    modelRecognizer.triggerModelDownload(i,getMainExecutor(),new ModelDownloadListener(){
     public void onProgress(int percent){if(token==generation)status.setText(tr("Beszédcsomag letöltése: ","Downloading speech pack: ")+percent+"%");}
     public void onSuccess(){finishSpeechPack(token,tr("Beszédcsomag kész. Most indítsd a beszédet.","Speech pack ready. Start listening now."));}
     public void onScheduled(){finishSpeechPack(token,tr("Az Android későbbre ütemezte a beszédcsomag letöltését.","Android scheduled the speech pack download for later."));}
     public void onError(int code){finishSpeechPack(token,tr("A beszédmotor nem igazolta a letöltést ("+code+"). Nézd meg a telefon beszédfelismerő-beállításait.","The speech service did not confirm the download ("+code+"). Check your phone's speech recognition settings."));}
    });
   }else{
    modelRecognizer.triggerModelDownload(i);
    status.setText(tr("A letöltést az Android kezeli. Később próbáld újra a mikrofont.","Android handles the download. Try the microphone again later."));
   }
   handler.postDelayed(()->{if(token==generation&&modelRecognizer!=null)finishSpeechPack(token,tr("Nincs visszajelzés a beszédcsomagról. Próbáld újra a mikrofont, vagy nézd meg a beszédfelismerő beállításait.","No speech pack update. Retry the microphone or check your speech recognition settings."));},120000);
  }catch(RuntimeException e){finishSpeechPack(generation,tr("Nem indult el a beszédcsomag letöltése. Próbáld a telefon beszédfelismerő-beállításaiban.","Could not request the download. Try your phone's speech recognition settings."));}
 }
 void finishSpeechPack(int token,String message){
  if(token!=generation)return;
  if(modelRecognizer!=null){modelRecognizer.destroy();modelRecognizer=null;}
  status.setText(message);
 }
 Translator translationClient(boolean rev){
  return Translation.getClient(new TranslatorOptions.Builder()
   .setSourceLanguage(rev?TranslateLanguage.HUNGARIAN:TranslateLanguage.ENGLISH)
   .setTargetLanguage(rev?TranslateLanguage.ENGLISH:TranslateLanguage.HUNGARIAN).build());
 }
 void prepareTranslation(){
  if(preparingTranslation)return;
  stop();preparingTranslation=true;
  final int token=generation;
  Translator t=translationClient(reverse);
  translator=t;
  status.setText(tr("Angol–magyar fordítási csomag letöltése…","Downloading the English–Hungarian translation pack…"));
  t.downloadModelIfNeeded(new DownloadConditions.Builder().build())
   .addOnCompleteListener(task->{
    if(token!=generation||translator!=t)return;
    translator=null;t.close();preparingTranslation=false;
    status.setText(task.isSuccessful()
     ?tr("A fordítási csomag kész, mindkét irány használható.","Translation pack ready in both directions.")
     :tr("Nem sikerült letölteni a fordítási csomagot. Ellenőrizd a netet és a szabad helyet, majd próbáld újra.","Could not download the translation pack. Check your connection and free storage, then retry."));
   });
 }
 void typeText(){
  stop();EditText input=new EditText(this);
  input.setHint(tr("Fordítandó szöveg","Text to translate"));
  new AlertDialog.Builder(this).setTitle(dir()).setView(input)
   .setPositiveButton(tr("Fordítás","Translate"),(d,w)->{
    String value=input.getText().toString().trim();if(!value.isEmpty())convert(value,++generation);
   }).setNegativeButton(tr("Mégse","Cancel"),null).show();
 }
 void convert(String s,int token){busy=true;lastSource=s;original.setText(s);status.setText(tr("Fordítás / modell előkészítése…","Translating / preparing model…"));
 final boolean rev=reverse;Translator t=translationClient(rev);translator=t;
 t.downloadModelIfNeeded(new DownloadConditions.Builder().build()).addOnSuccessListener(v->{if(token!=generation){t.close();return;}t.translate(s).addOnSuccessListener(result->{t.close();if(token!=generation)return;translator=null;busy=false;last=result;lastReverse=rev;translated.setText(result);String h=prefs.getString("history","")+s+" → "+result+"\n";prefs.edit().putString("history",h.substring(Math.max(0,h.length()-30000))).apply();if(aloud)speak(result,rev);else next();}).addOnFailureListener(e->{t.close();if(token==generation){translator=null;fail(tr("Fordítási hiba","Translation error"));}});}).addOnFailureListener(e->{t.close();if(token==generation){translator=null;fail(tr("A modell letöltése sikertelen.","Model download failed."));}});
 }
 void speak(String s,boolean rev){if(!ready||tts.setLanguage(Locale.forLanguageTag(rev?"en-US":"hu-HU"))<0){status.setText(tr("A felolvasó hang nem érhető el.","Speech voice unavailable."));next();return;}talking=true;tts.setSpeechRate(speed);if(tts.speak(s,TextToSpeech.QUEUE_FLUSH,null,""+generation)==TextToSpeech.ERROR){talking=false;next();}}
 void finishSpeech(String id){if(id.equals(""+generation)){talking=false;next();}}
 void next(){if(active&&continuous){int t=generation;handler.postDelayed(()->{if(t==generation)listen();},350);}else{active=false;mic.setText(tr("🎙 Beszéd indítása","🎙 Start listening"));status.setText(tr("Készen áll","Ready"));}}
 void fail(String s){stop();status.setText(s);}
 void stop(){generation++;active=false;busy=false;talking=false;preparingTranslation=false;if(modelRecognizer!=null){modelRecognizer.destroy();modelRecognizer=null;}if(recognizer!=null){recognizer.destroy();recognizer=null;}if(translator!=null){translator.close();translator=null;}if(tts!=null)tts.stop();if(mic!=null)mic.setText(tr("🎙 Beszéd indítása","🎙 Start listening"));if(status!=null)status.setText(tr("Készen áll","Ready"));}
 @Override protected void onResume(){super.onResume();visible=true;if(resumeAfterMicPermission){resumeAfterMicPermission=false;begin();}}
 @Override protected void onPause(){visible=false;if(modelRecognizer==null&&!preparingTranslation)stop();super.onPause();}
 @Override protected void onDestroy(){stop();if(tts!=null)tts.shutdown();super.onDestroy();}
}