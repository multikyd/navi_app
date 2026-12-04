package com.kisa.naverroute;
import android.app.Activity;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.*;
import android.text.style.*;
import android.util.Log;
import java.lang.ref.WeakReference;
import java.util.*;

/** Shows the remaining idle time and uses the existing foreground-home safety button. */
public final class HomeIdleBridge {
 static final Handler MAIN=new Handler(Looper.getMainLooper());
 static final Map<Activity,Idle> ENTRIES=new WeakHashMap<>();
 static final long DELAY=15000;
 static final String BADGE_TAG="kisa_home_idle_countdown";
 public static void resume(Activity a){
  Idle idle=ENTRIES.get(a);
  if(idle==null){idle=new Idle(a);ENTRIES.put(a,idle);}
  MAIN.removeCallbacks(idle);idle.deadline=SystemClock.elapsedRealtime()+DELAY;MAIN.post(idle);
 }
 public static void pause(Activity a){RoutineBridge.pause(a);Idle idle=ENTRIES.remove(a);if(idle!=null){MAIN.removeCallbacks(idle);idle.hide();}}
 public static void interaction(Activity a){RoutineBridge.cancel(a,true);if(ENTRIES.containsKey(a))resume(a);}
 public static void focus(Activity a,boolean focused){if(focused)resume(a);else pause(a);}
 static View view(Activity a,String name){int id=a.getResources().getIdentifier(name,"id",a.getPackageName());return id==0?null:a.findViewById(id);}
 static boolean selectedHome(Activity a,View tab)throws Exception{Object vm=RouteRequest.get(a,"c0"),flow=RouteRequest.field(vm.getClass(),"i").get(vm),selected=RouteRequest.get(flow,"getValue");return selected!=null&&((Number)RouteRequest.get(selected,"c")).intValue()==tab.getId();}
 static int dp(Activity a,int value){return Math.round(value*a.getResources().getDisplayMetrics().density);}
 static final class Idle implements Runnable {
  final WeakReference<Activity> ref;
  WeakReference<TextView> badge=new WeakReference<>(null);
  long deadline;int displayed=-1;
  Idle(Activity a){ref=new WeakReference<>(a);}
  void hide(){TextView label=badge.get();if(label!=null&&label.getParent() instanceof ViewGroup)((ViewGroup)label.getParent()).removeView(label);badge.clear();displayed=-1;}
  void show(Activity a,View tab,int seconds){
   View content=a.findViewById(android.R.id.content);if(!(content instanceof FrameLayout)||content.getWidth()==0||!tab.isShown())return;
   FrameLayout parent=(FrameLayout)content;TextView label=badge.get();
   if(label==null||label.getParent()!=parent){
    hide();label=new TextView(a);label.setTag(BADGE_TAG);label.setTextSize(15);label.setTextColor(Color.WHITE);label.setGravity(Gravity.CENTER);label.setSingleLine(true);label.setFontFeatureSettings("tnum");label.setPadding(dp(a,18),dp(a,10),dp(a,18),dp(a,10));label.setMaxWidth(Math.max(1,parent.getWidth()-dp(a,32)));label.setClickable(false);label.setFocusable(false);label.setElevation(dp(a,6));
    GradientDrawable background=new GradientDrawable();background.setColor(Color.rgb(20,35,58));background.setCornerRadius(dp(a,24));background.setStroke(dp(a,1),Color.rgb(69,128,224));label.setBackground(background);
    parent.addView(label,new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,dp(a,44),Gravity.TOP|Gravity.CENTER_HORIZONTAL));badge=new WeakReference<>(label);
   }
   int[] origin=new int[2],anchor=new int[2];parent.getLocationOnScreen(origin);tab.getLocationOnScreen(anchor);
   int top=Math.max(dp(a,8),anchor[1]-origin[1]-dp(a,56));FrameLayout.LayoutParams layout=(FrameLayout.LayoutParams)label.getLayoutParams();if(layout.topMargin!=top){layout.topMargin=top;label.setLayoutParams(layout);}
   if(displayed!=seconds){if(seconds<0){label.setText("GPS 확인 중 · 자동 목적지 대기");displayed=seconds;return;}String prefix="안심주행 자동 시작 · ",counter=seconds+"초";SpannableString text=new SpannableString(prefix+counter);text.setSpan(new StyleSpan(Typeface.BOLD),prefix.length(),text.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);text.setSpan(new ForegroundColorSpan(seconds<=5?Color.rgb(255,212,110):Color.rgb(120,193,255)),prefix.length(),text.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);label.setText(text);displayed=seconds;}
  }
  public void run(){
   Activity a=ref.get();if(a==null){hide();return;}
   if(ENTRIES.get(a)!=this)return;
   if(a.isFinishing()||a.isDestroyed()||!a.hasWindowFocus()){pause(a);return;}
   try{
    View office=view(a,"tmap_main_office_layout"),tab=view(a,"main_bottom_navigation_first"),button=view(a,"button_safety_driving");
    boolean ready=office!=null&&office.isShown()&&tab!=null&&selectedHome(a,tab)&&button!=null&&button.isShown()&&button.isEnabled();
    if(ready){Object manager=a.getClassLoader().loadClass("com.skt.tmap.engine.navigation.NavigationManager").getMethod("getInstance").invoke(null);ready="NONE".equals(String.valueOf(RouteRequest.get(manager,"getDriveMode")));}
    if(!ready){hide();deadline=SystemClock.elapsedRealtime()+DELAY;MAIN.postDelayed(this,500);return;}
    if(RoutineBridge.tick(a)){hide();deadline=SystemClock.elapsedRealtime()+DELAY;MAIN.postDelayed(this,300);return;}
    if(RoutineBridge.waitingForPosition(a)){deadline=SystemClock.elapsedRealtime()+DELAY;show(a,tab,-2);MAIN.postDelayed(this,500);return;}
    long remaining=deadline-SystemClock.elapsedRealtime();
    if(remaining<=0){ENTRIES.remove(a);hide();boolean clicked=button.performClick();Log.i("HomeIdle","safety_driving_after_idle clicked="+clicked);return;}
    show(a,tab,(int)((remaining+999)/1000));MAIN.postDelayed(this,Math.min(500,remaining));
   }catch(Exception e){hide();ENTRIES.remove(a);Log.w("HomeIdle","automatic safety entry failed",e);}
  }
 }
 private HomeIdleBridge(){}
}
