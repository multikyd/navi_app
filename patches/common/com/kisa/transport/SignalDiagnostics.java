package com.kisa.transport;
import android.content.Context;import android.os.SystemClock;import org.json.*;import java.io.*;import java.nio.charset.StandardCharsets;import java.util.concurrent.*;
/** Bounded local evidence of original vs locally updated signals; no signal synthesis. */
public final class SignalDiagnostics {
 static Context context;static String source;static long last,lastNative;static String status="";
 static final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(4),r->{Thread t=new Thread(r,"NaviSignalTrace");t.setDaemon(true);return t;},new ThreadPoolExecutor.DiscardPolicy());
 public static void init(Context c,String id){context=c.getApplicationContext();source=id;}
 public static synchronized void observeNative(JSONObject signal){
  if(context==null)return;
  long now=SystemClock.elapsedRealtime();
  if(now-lastNative<1000)return;
  lastNative=now;
  try{writeDirections("native_directions",signal);}catch(JSONException ignored){}
 }
 public static void observeServer(Object signal,Double lat,Double lon){
  if(context==null||signal==null)return;
  try{
   JSONObject data=new JSONObject().put("lat",lat).put("lon",lon).put("states",directions(signal,"getState"));
   writeDirections("server_directions",data);
  }catch(Exception error){
   android.util.Log.w("KisaSignalPanel","Tmap server signal snapshot failed",error);
  }
 }
 static JSONArray directions(Object signal,String colorGetter)throws Exception{
  JSONArray states=new JSONArray();
  Iterable<?> rows=(Iterable<?>)signal.getClass().getMethod("getStates").invoke(signal);
  if(rows==null)return states;
  for(Object row:rows){
   if(row==null)continue;
   Class<?> rowType=row.getClass();
   states.put(new JSONObject()
     .put("movement",rowType.getMethod("getMovement").invoke(row))
     .put("lightState",rowType.getMethod(colorGetter).invoke(row))
     .put("remainTime",rowType.getMethod("getRemainTime").invoke(row)));
  }
  return states;
 }
 private static void writeDirections(String stage,JSONObject signal)throws JSONException{
  JSONObject event=new JSONObject().put("timestamp_ms",System.currentTimeMillis())
    .put("source","tmap").put("event",stage).put("native_signal",signal);
  byte[] bytes=(event.toString()+"\n").getBytes(StandardCharsets.UTF_8);
  worker.execute(()->write(bytes));
 }
 public static synchronized void observe(JSONObject packet){if(context==null)return;JSONObject signal=packet.optJSONObject("ssinf");
  try{if(signal!=null&&"tmap".equals(source))signal=SignalPanel.detailSignal(signal);
   if(signal==null){signal=packet.optJSONObject("sinf");if(signal!=null&&"tmap".equals(source))signal=SignalPanel.basicSignal(signal);}
  }catch(JSONException ignored){return;}JSONObject update=packet.optJSONObject("signal_update");if(signal==null&&update==null)return;
  long now=SystemClock.elapsedRealtime();String state=update==null?"source_event":update.optString("status","local_update");if(now-last<2000&&state.equals(status))return;last=now;status=state;
  try{JSONObject event=new JSONObject().put("timestamp_ms",System.currentTimeMillis()).put("source",source).put("event",state);if(update!=null)event.put("signal_update",new JSONObject(update.toString()));if(signal!=null){JSONObject values=new JSONObject();for(String key:new String[]{"distance","straight","straight_remain_time","left","left_remain_time","right","right_remain_time","uturn","uturn_remain_time"})if(signal.has(key))values.put(key,signal.opt(key));event.put("signal",values);}final byte[] bytes=(event.toString()+"\n").getBytes(StandardCharsets.UTF_8);worker.execute(()->write(bytes));}catch(Exception ignored){}
 }
 static void write(byte[] bytes){try{File root=new File(context.getExternalFilesDir(null),"navi_signal_trace");if(!root.isDirectory()&&!root.mkdirs())return;File current=new File(root,"signals-0.jsonl");if(current.length()>2*1024*1024){File old=new File(root,"signals-1.jsonl");if(old.exists())old.delete();current.renameTo(old);}try(OutputStream out=new FileOutputStream(current,true)){out.write(bytes);}}catch(Exception ignored){}}
}
