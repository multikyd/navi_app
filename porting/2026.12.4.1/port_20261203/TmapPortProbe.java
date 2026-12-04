package com.kisa.portprobe;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONObject;

public final class TmapPortProbe extends Instrumentation {
  private volatile Activity currentPreview;

  @Override public void onCreate(Bundle args) {
    super.onCreate(args);
    start();
  }

  @Override public void callActivityOnResume(Activity activity) {
    super.callActivityOnResume(activity);
    if(activity.getClass().getName().endsWith(".TmapRoutePreviewActivity"))currentPreview=activity;
  }

  private static Object field(Object value,String name)throws Exception {
    Class<?> type = value instanceof Class ? (Class<?>)value : value.getClass();
    Field field=type.getDeclaredField(name);
    field.setAccessible(true);
    return field.get(value instanceof Class ? null : value);
  }

  @Override public void onStart() {
    Bundle result=new Bundle();
    Activity preview=null;
    try {
      Context context=getTargetContext();
      ClassLoader loader=context.getClassLoader();
      Class<?> search=loader.loadClass("com.kisa.naverroute.NaverPlaceSearch");
      Method make=search.getDeclaredMethod("destinationIntent",Context.class,JSONObject.class);
      make.setAccessible(true);
      JSONObject place=new JSONObject().put("name","서울시청").put("lat",37.5662952).put("lon",126.9779451);
      Intent intent=(Intent)make.invoke(null,context,place);
      preview=startActivitySync(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      result.putString("preview",preview.getClass().getName());
      Activity initial=preview;
      Class<?> bridge=loader.loadClass("com.kisa.naverroute.PreviewBridge");
      Map<?,?> sessions=(Map<?,?>)field(bridge,"SESSIONS");
      Method interaction=bridge.getMethod("interaction",Activity.class);
      Set<String> plans=new LinkedHashSet<>();
      long deadline=SystemClock.elapsedRealtime()+12000;
      while (SystemClock.elapsedRealtime()<deadline) {
        runOnMainSync(()->{
          try {
            Activity active=currentPreview==null?initial:currentPreview;
            if(active.isFinishing()||active.isDestroyed())return;
            Object activityModel=active.getClass().getMethod("V").invoke(active);
            Object model=activityModel;
            if(sessions.containsKey(model)||!sessions.isEmpty()) {
              result.putBoolean("preview_session",true);
              if(!sessions.containsKey(model))model=sessions.keySet().iterator().next();
              Object session=sessions.get(model);
              if(session!=null) {
                String error=String.valueOf(field(session,"error"));
                if(!error.isEmpty())result.putString("naver_query_status",error);
              }
            }
            for (Object candidate:new Object[]{activityModel,model}) {
              Object counter=field(candidate,"v1");
              counter.getClass().getMethod("setValue",Object.class).invoke(counter,false);
            }
            interaction.invoke(null,active);
            Object flow=field(model,"i1");
            Object list=flow.getClass().getMethod("getValue").invoke(flow);
            if(list instanceof List)for(Object item:(List<?>)list) {
              String plan=String.valueOf(item.getClass().getMethod("getRoutePlanType").invoke(item));
              boolean ready=item.getClass().getMethod("getRouteResult").invoke(item)!=null;
              plans.add(plan+"="+ready);
              if("Naver_Recommend".equals(plan)) {
                result.putBoolean("naver_card",true);
                if(ready)result.putBoolean("naver_route",true);
              } else if(ready)result.putBoolean("tmap_route",true);
            }
            result.putBoolean("preview_finishing",active.isFinishing());
          } catch(Exception e){result.putString("error",e.toString());}
        });
        if(result.containsKey("error")||result.getBoolean("tmap_route")&&result.getBoolean("naver_route"))break;
        SystemClock.sleep(150);
      }
      for(String name:new String[]{"preview_session","tmap_route","naver_card","naver_route"})
        result.putBoolean(name,result.getBoolean(name));
      result.putString("route_states",plans.toString());
    }catch(Throwable failure){
      while(failure.getCause()!=null)failure=failure.getCause();
      result.putString("error",failure.toString());
    }finally {
      Activity current=preview;
      runOnMainSync(()->{
        Activity latest=currentPreview;
        if(latest!=null&&!latest.isFinishing())latest.finish();
        if(current!=null&&current!=latest&&!current.isFinishing())current.finish();
      });
    }
    finish(result.containsKey("error")?Activity.RESULT_CANCELED:Activity.RESULT_OK,result);
  }
}
