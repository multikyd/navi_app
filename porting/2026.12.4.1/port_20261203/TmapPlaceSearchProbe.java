package com.kisa.portprobe;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import java.lang.reflect.Method;

public final class TmapPlaceSearchProbe extends Instrumentation {
  private volatile Activity home;
  private volatile Activity active;
  private boolean throughResults;

  @Override public void onCreate(Bundle args) {
    super.onCreate(args);
    throughResults=args.getBoolean("native_button", false) || "true".equals(args.getString("native_button"));
    start();
  }

  @Override public void callActivityOnResume(Activity activity) {
    super.callActivityOnResume(activity);
    active=activity;
    if (activity.getClass().getName().endsWith(".TmapNewMainActivity")) home=activity;
  }

  @Override public void onStart() {
    Bundle result = new Bundle();
    try {
      Context context=getTargetContext();
      ClassLoader loader=context.getClassLoader();
      Intent launch=context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
      startActivitySync(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      long deadline=SystemClock.elapsedRealtime()+6000;
      while(home==null&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(100);
      Activity screen=home;
      if(screen==null)throw new IllegalStateException("Tmap home did not open");
      Class<?> search=loader.loadClass("com.kisa.naverroute.NaverPlaceSearch");
      Method pause=loader.loadClass("com.kisa.naverroute.HomeIdleBridge").getMethod("pause",Activity.class);
      Method center=search.getDeclaredMethod("searchCenter",Context.class,boolean.class);
      center.setAccessible(true);
      Method show=search.getMethod("show",Activity.class,String.class);
      String query="서울시청";
      runOnMainSync(()->{
        try {
          pause.invoke(null,screen);
          result.putBoolean("map_center_available",center.invoke(null,screen,false)!=null);
          if(throughResults){
            View entry=findView(screen,"tmap_main_search_bar_textview");
            for(;entry!=null&&!entry.isClickable();entry=entry.getParent() instanceof View?(View)entry.getParent():null){}
            if(entry==null||!entry.performClick())throw new IllegalStateException("Native search did not open");
          }else{
            show.invoke(null,screen,query);
          }
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
      });
      if(throughResults){
        awaitControl("search_edit_text",null,4000,view->{
          EditText input=(EditText)view;
          input.setText(query);
          input.onEditorAction(EditorInfo.IME_ACTION_SEARCH);
        });
        awaitControl(null,"kisa-naver-place-search",8000,view->{
          if(!view.performClick())throw new IllegalStateException("Naver search button did not open");
        });
        result.putBoolean("native_naver_button_pressed",true);
      }
      deadline=SystemClock.elapsedRealtime()+13000;
      while(SystemClock.elapsedRealtime()<deadline) {
        AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        if(find(root,query))result.putBoolean("query_preserved",true);
        if(findResult(root)) {
          result.putBoolean("place_results_visible",true);
          break;
        }
        for(String error:new String[]{"지도 중심을 확인하지 못했습니다.", "내 위치를 확인하지 못했습니다.",
            "장소 검색에 실패했습니다.", "검색 결과가 없습니다.", "인터넷 연결을 확인한 뒤"}) {
          if(find(root,error))result.putString("error",error);
        }
        if(result.containsKey("error"))break;
        SystemClock.sleep(200);
      }
      if(!result.getBoolean("place_results_visible")&&!result.containsKey("error"))
        result.putString("error","No place result within the check");
    } catch(Throwable failure) {
      while(failure.getCause()!=null)failure=failure.getCause();
      result.putString("error",failure.toString());
    }
    finish(result.containsKey("error")?Activity.RESULT_CANCELED:Activity.RESULT_OK,result);
  }

  private interface ControlAction { void run(View view); }

  private void awaitControl(String id,String tag,long timeout,ControlAction action) {
    long deadline=SystemClock.elapsedRealtime()+timeout;
    do {
      boolean[] done={false};
      runOnMainSync(()->{
        Activity activity=active;
        if(activity==null)return;
        View control=id!=null?findView(activity,id):findTag(activity.getWindow().getDecorView(),tag);
        if(control!=null&&control.isShown()){
          action.run(control);
          done[0]=true;
        }
      });
      if(done[0])return;
      SystemClock.sleep(150);
    }while(SystemClock.elapsedRealtime()<deadline);
    throw new IllegalStateException("Search control unavailable: "+(id!=null?id:tag));
  }

  private static View findView(Activity activity,String id) {
    return activity.findViewById(activity.getResources().getIdentifier(id,"id",activity.getPackageName()));
  }

  private static View findTag(View view,String tag) {
    if(tag.equals(view.getTag()))return view;
    if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){
      View child=findTag(((ViewGroup)view).getChildAt(i),tag);
      if(child!=null)return child;
    }
    return null;
  }

  private static boolean find(AccessibilityNodeInfo node,String text) {
    if(node==null)return false;
    if(node.getText()!=null&&node.getText().toString().contains(text))return true;
    for(int i=0;i<node.getChildCount();i++)if(find(node.getChild(i),text))return true;
    return false;
  }

  private static boolean findResult(AccessibilityNodeInfo node) {
    if(node==null)return false;
    if(node.getText()!=null&&node.getText().toString().matches("검색 결과 [1-9][0-9]*곳"))return true;
    for(int i=0;i<node.getChildCount();i++)if(findResult(node.getChild(i)))return true;
    return false;
  }
}
