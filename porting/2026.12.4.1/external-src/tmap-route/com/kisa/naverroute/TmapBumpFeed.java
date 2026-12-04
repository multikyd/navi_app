package com.kisa.naverroute;

import android.content.Context;
import android.os.SystemClock;
import android.util.Log;
import org.json.*;
import java.lang.reflect.*;
import java.net.*;
import java.util.*;

/** Original Tmap SDI only, captured before the Naver tile merger. Loopback read-only. */
public final class TmapBumpFeed {
  static volatile String packet="";
  static boolean initialized;
  static long lastError;
  public static synchronized void init(Context c){
    if(initialized)return;initialized=true;
    Thread t=new Thread(TmapBumpFeed::serve,"TmapNativeBumps");t.setDaemon(true);t.start();
  }
  static Object field(Object o,String n)throws Exception{return o.getClass().getField(n).get(o);}
  static double num(Object o,String n)throws Exception{return ((Number)field(o,n)).doubleValue();}
  static boolean valid(double a,double b){return Double.isFinite(a)&&Double.isFinite(b)&&a>=33&&a<=39&&b>=124&&b<=132;}
  static void add(JSONArray rows,Object o,String prefix,String coord,Set<String> seen)throws Exception{
    if((int)num(o,prefix+"Type")!=22)return;
    int id=(int)num(o,prefix+"ID");
    if((id&0xff000000)==0x6e000000)return; // Never feed Naver-imported points back to Naver.
    double d=num(o,prefix+"Dist"),a=num(o,coord+"Lat"),b=num(o,coord+"Lon");
    if(!Double.isFinite(d)||d<=0||d>800||!valid(a,b))return;
    String key=Math.round(a*1000000)+":"+Math.round(b*1000000);
    if(seen.add(key))rows.put(new JSONObject().put("id",id).put("lat",a).put("lon",b).put("distance",d).put("source","tmap-native"));
  }
  public static void capture(Object rg){try{
    if(rg==null)return;
    init(null); // Safe-driving can begin without opening a route preview first.
    // Restore a reused RGData object before inspecting its supplemental slot.
    Class<?> merge=rg.getClass().getClassLoader().loadClass("com.kisa.navermerge.BumpMerger");
    merge.getMethod("restore",rg.getClass()).invoke(null,rg);
    double a=num(rg,"vpPosPointLat"),b=num(rg,"vpPosPointLon");
    if(!valid(a,b)){packet="";return;}
    JSONArray rows=new JSONArray();Set<String> seen=new HashSet<>();
    if(Boolean.TRUE.equals(field(rg,"bSDIPlus")))add(rows,rg,"nSdiPlus","vpSdiPlusPoint",seen);
    Object infos=field(rg,"sdiInfo");if(infos!=null)for(int i=0;i<Array.getLength(infos);i++){Object row=Array.get(infos,i);if(row!=null)add(rows,row,"nSdi","vpSdiPoint",seen);if(rows.length()>=32)break;}
    Object manager=rg.getClass().getClassLoader().loadClass("com.skt.tmap.engine.navigation.NavigationManager").getMethod("getInstance").invoke(null);
    String mode=String.valueOf(RouteRequest.get(manager,"getDriveMode"));
    packet=new JSONObject().put("version",1).put("source","tmap-native").put("elapsed_ms",SystemClock.elapsedRealtime()).put("mode",mode)
      .put("lat",a).put("lon",b).put("heading",num(rg,"nPosAngle")).put("speed",num(rg,"nPosSpeed")).put("bumps",rows).toString();
  }catch(Throwable e){packet="";long now=SystemClock.elapsedRealtime();if(now-lastError>10000){lastError=now;Log.w("TmapNativeBumps","capture failed; no supplemental points",e);}}}
  static void serve(){while(true){try(ServerSocket server=new ServerSocket()){
    server.setReuseAddress(true);server.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"),18317),2);
    while(true)try(Socket s=server.accept()){s.setSoTimeout(500);s.getOutputStream().write((packet+"\n").getBytes("UTF-8"));s.getOutputStream().flush();}catch(Exception ignored){}
  }catch(Exception e){Log.w("TmapNativeBumps","loopback retry",e);try{Thread.sleep(3000);}catch(InterruptedException stopped){return;}}}}
  private TmapBumpFeed(){}
}
