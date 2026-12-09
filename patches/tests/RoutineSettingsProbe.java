package com.kisa.foregroundprobe;
import android.app.*;
import android.content.*;
import android.os.*;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;

public final class RoutineSettingsProbe extends Instrumentation {
  @Override public void onCreate(Bundle args){super.onCreate(args);start();}
  Object field(Class<?> cls,String name,Object object)throws Exception{
    Field f=cls.getDeclaredField(name);f.setAccessible(true);return f.get(object);
  }
  Object call(Class<?> cls,String name,Class<?>[] types,Object... args)throws Exception{
    Method m=cls.getDeclaredMethod(name,types);m.setAccessible(true);return m.invoke(null,args);
  }
  @Override public void onStart(){
    Bundle report=new Bundle();SharedPreferences prefs=null;boolean existed=false,enabled=true;int resultCode=Activity.RESULT_OK;
    try{
      try(ParcelFileDescriptor d=getUiAutomation().executeShellCommand("am start -n com.skt.tmap.ku/com.skt.tmap.activity.TmapIntroActivity");
          InputStream in=new FileInputStream(d.getFileDescriptor())){while(in.read()!=-1){}}
      Thread.sleep(2500);
      ClassLoader loader=getTargetContext().getClassLoader();
      Class<?> state=loader.loadClass("com.kisa.transport.NaviAppState");
      Activity activity=(Activity)field(state,"resumedActivity",null);
      if(activity==null)throw new AssertionError("Tmap foreground Activity unavailable");
      Class<?> routine=loader.loadClass("com.kisa.naverroute.RoutineBridge");
      call(routine,"init",new Class<?>[]{Context.class},activity);
      prefs=(SharedPreferences)call(routine,"prefs",new Class<?>[]{});
      existed=prefs.contains("enabled");enabled=prefs.getBoolean("enabled",true);
      if(!prefs.edit().putBoolean("enabled",false).commit())throw new AssertionError("Unable to save enabled=false");
      if((Boolean)call(routine,"tick",new Class<?>[]{Activity.class},activity))
        throw new AssertionError("Disabled routine still proposed a destination");
      if((Boolean)call(routine,"waitingForPosition",new Class<?>[]{Activity.class},activity))
        throw new AssertionError("Disabled routine still blocked home idle countdown");
      Thread.sleep(2000);
      Object model=field(routine,"MODEL",null);Class<?> type=model.getClass();
      Object home=type.getField("home").get(model),office=type.getField("office").get(model);
      report.putBoolean("enabled_original",enabled);
      report.putBoolean("home_registered",home!=null);report.putBoolean("office_registered",office!=null);
      report.putBoolean("disabled_proposal_and_wait_blocked",true);
      if(home!=null&&office!=null){
        Object sample=type.getConstructor().newInstance();
        type.getField("home").set(sample,home);type.getField("office").set(sample,office);
        Calendar time=Calendar.getInstance(TimeZone.getTimeZone("Asia/Seoul"));
        time.set(2026,11,10,8,20,0);time.set(Calendar.MILLISECOND,0);
        Object candidate=type.getMethod("predict",home.getClass(),long.class).invoke(sample,home,time.getTimeInMillis());
        report.putBoolean("registered_commute_prediction",candidate!=null);
      }
      report.putString("result","PASS persisted off setting; prediction gate verified; original preference restored");

    }catch(Throwable error){
      report.putString("error",error.toString());resultCode=Activity.RESULT_CANCELED;
    }finally{
      if(prefs!=null){SharedPreferences.Editor edit=prefs.edit();if(existed)edit.putBoolean("enabled",enabled);else edit.remove("enabled");if(!edit.commit()){report.putString("restore_error","Preference restoration failed");resultCode=Activity.RESULT_CANCELED;}}
    }
    finish(resultCode,report);
  }
}
