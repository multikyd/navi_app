package com.kisa.foregroundprobe;
import android.app.*;
import android.content.*;
import android.os.*;
import java.io.*;
import java.lang.reflect.*;

public final class ForegroundSwitchProbe extends Instrumentation {
  @Override public void onCreate(Bundle args){super.onCreate(args);start();}
  void shell(String command)throws Exception{
    try(ParcelFileDescriptor descriptor=getUiAutomation().executeShellCommand(command);
        InputStream input=new FileInputStream(descriptor.getFileDescriptor())){
      byte[] buffer=new byte[4096];while(input.read(buffer)!=-1){}
    }
  }
  @Override public void onStart(){
    Bundle result=new Bundle();
    try{
      String own=getTargetContext().getPackageName();
      boolean tmap=own.equals("com.skt.tmap.ku");
      String peer=tmap?"com.nhn.android.nmap":"com.skt.tmap.ku";
      String ownActivity=tmap?"com.skt.tmap.ku/com.skt.tmap.activity.TmapIntroActivity":
                              "com.nhn.android.nmap/com.naver.map.LaunchActivity";
      String peerActivity=tmap?"com.nhn.android.nmap/com.naver.map.LaunchActivity":
                               "com.skt.tmap.ku/com.skt.tmap.activity.TmapIntroActivity";
      shell("am start -n "+ownActivity);
      Thread.sleep(2500);
      ClassLoader loader=getTargetContext().getClassLoader();
      Class<?> state=loader.loadClass("com.kisa.transport.NaviAppState");
      Method foreground=state.getMethod("isForeground");
      if(!(Boolean)foreground.invoke(null))throw new AssertionError("Own app did not become foreground");
      shell("am start -n "+peerActivity);
      Thread.sleep(2000);
      if((Boolean)foreground.invoke(null))throw new AssertionError("Background app retained foreground=true");
      Class<?> policy=loader.loadClass(tmap?"com.kisa.naverroute.DualNavigation":"com.kisa.naver.CompanionMode");
      Method muted=policy.getMethod(tmap?"mute":"shouldMuteAudio");
      if(!(Boolean)muted.invoke(null))throw new AssertionError("Background audio policy allowed guidance");
      shell("am start -n "+ownActivity);
      Thread.sleep(2000);
      if(!(Boolean)foreground.invoke(null))throw new AssertionError("Returning foreground app not detected");
      if((Boolean)muted.invoke(null))throw new AssertionError("Returning foreground audio remained muted");
      result.putString("result","PASS "+own+" foreground -> background/muted -> foreground/unmuted");
      finish(Activity.RESULT_OK,result);
    }catch(Throwable error){
      result.putString("error",error.toString());
      finish(Activity.RESULT_CANCELED,result);
    }
  }
}
