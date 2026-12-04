package com.kisa.naverroute;
import android.webkit.WebView;
import android.util.Log;
import java.lang.ref.WeakReference;
import java.lang.reflect.*;
import java.util.*;
/** Scoped to the hybrid search fragment; preserves its existing page-finished callback. */
public final class SearchPageCleanup {
 static final Map<WebView,WeakReference<Object>> LISTENERS=new WeakHashMap<>();
 static final String SCRIPT="(function(){\n if(window.__kisaSearchCleanup){window.__kisaSearchCleanup();return;}\n var attr='data-kisa-search-cut',scope='data-kisa-search-clean';\n var style=document.createElement('style');style.id='kisa-search-cleanup-style';style.textContent=\"html[\"+scope+\"='1'] #__scrollable-container> [class*='_banner_wrap_'],html[\"+scope+\"='1'] [\"+attr+\"='1']{display:none!important}\";(document.head||document.documentElement).appendChild(style);\n var scheduled=false;\n function apply(){\n  scheduled=false;\n  var active=location.hostname==='search.tmobiweb.com'&&location.pathname==='/app/search/inapp/main';\n  if(active)document.documentElement.setAttribute(scope,'1');else document.documentElement.removeAttribute(scope);\n  var hidden=new Set(),root=document.getElementById('__scrollable-container');\n  if(active&&root){\n   var video=root.querySelector('[aria-labelledby=\"shortform-list-title\"],#shortform-list-title');\n   if(video){var section=video;while(section.parentElement&&section.parentElement!==root)section=section.parentElement;if(section.parentElement===root)for(var node=section;node;node=node.nextElementSibling)hidden.add(node);}\n  }\n  document.querySelectorAll('['+attr+']').forEach(function(n){if(!hidden.has(n))n.removeAttribute(attr);});\n  hidden.forEach(function(n){if(n.getAttribute(attr)!=='1')n.setAttribute(attr,'1');n.querySelectorAll('video').forEach(function(v){v.autoplay=false;v.pause();});});\n }\n function queue(){if(!scheduled){scheduled=true;requestAnimationFrame(apply);}}\n window.__kisaSearchCleanup=apply;\n new MutationObserver(queue).observe(document.documentElement,{childList:true,subtree:true});\n window.addEventListener('popstate',queue);\n document.addEventListener('play',function(e){if(e.target&&e.target.closest&&e.target.closest('['+attr+\"='1']\")&&e.target.pause)e.target.pause();},true);\n apply();\n})()";
 public static void attach(WebView web,android.app.Activity activity){attach(web);if(web!=null)NaverPlaceSearch.attach(web,activity);}
 public static void attach(WebView web){
  if(web==null)return;
  NaverPlaceSearch.attach(web);
  try{
   ClassLoader loader=web.getClass().getClassLoader();Class<?> listener=Class.forName("com.skt.tmap.view.TmapWebView$OnPageFinishedListener",false,loader);Field field=RouteRequest.field(web.getClass(),"onPageFinishedListener");Object previous=field.get(web);WeakReference<Object> installed=LISTENERS.get(web);
   if(installed==null||installed.get()!=previous){
    WeakReference<WebView> ref=new WeakReference<>(web);
    Object proxy=Proxy.newProxyInstance(loader,new Class<?>[]{listener},(self,method,args)->{
     if(method.getDeclaringClass()==Object.class){if(method.getName().equals("equals"))return self==args[0];if(method.getName().equals("hashCode"))return System.identityHashCode(self);return "SearchPageCleanup";}
     try{return previous==null?null:method.invoke(previous,args);}finally{if(method.getName().equals("onPageFinished")){WebView current=ref.get();if(current!=null)inject(current);}}
    });
    web.getClass().getMethod("setOnPageFinishedListener",listener).invoke(web,proxy);LISTENERS.put(web,new WeakReference<>(proxy));
   }
   inject(web);
  }catch(Exception e){Log.w("SearchPageCleanup","Search cleanup attachment failed",e);}
 }
 static void inject(WebView web){try{web.evaluateJavascript(SCRIPT,null);}catch(RuntimeException e){Log.w("SearchPageCleanup","Search cleanup injection failed",e);}}
 private SearchPageCleanup(){}
}
