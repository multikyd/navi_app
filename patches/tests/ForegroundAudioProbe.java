import android.os.Looper;
import dalvik.system.PathClassLoader;
import java.lang.reflect.*;

/** Isolated Android-process test: blocked calls return before touching audio or vehicle data. */
public final class ForegroundAudioProbe {
  static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
  static void set(Class<?> cls,String name,Object value)throws Exception{
    Field field=cls.getDeclaredField(name);field.setAccessible(true);field.set(null,value);
  }
  static Object allocate(Class<?> cls)throws Exception{
    Class<?> unsafe=Class.forName("sun.misc.Unsafe");
    Field field=unsafe.getDeclaredField("theUnsafe");field.setAccessible(true);
    return unsafe.getMethod("allocateInstance",Class.class).invoke(field.get(null),cls);
  }
  public static void main(String[] args)throws Exception{
    Looper.prepareMainLooper();
    ClassLoader loader=new PathClassLoader(args[0],ForegroundAudioProbe.class.getClassLoader());
    Class<?> state=loader.loadClass("com.kisa.transport.NaviAppState");
    set(state,"foreground",false);
    if(args[1].equals("tmap")){
      Class<?> owner=loader.loadClass("com.kisa.naverroute.DualNavigation");
      check((Boolean)owner.getMethod("mute").invoke(null),"background Tmap speech allowed");
      Class<?> audio=loader.loadClass("com.skt.tmap.route.RGAudioHelper");
      Object instance=allocate(audio);int blocked=0;
      for(Method method:audio.getDeclaredMethods()){
        String name=method.getName();
        if(!(name.equals("writeAudioBuffer")||name.equals("writeAudioScript")||name.equals("resumeAudioTrack")||name.equals("playEffectSound")))continue;
        Object[] values=new Object[method.getParameterTypes().length];
        for(int i=0;i<values.length;i++){
          Class<?> type=method.getParameterTypes()[i];
          values[i]=type==int.class?Integer.valueOf(0):type==boolean.class?Boolean.FALSE:null;
        }
        Object result=method.invoke(instance,values);
        check(method.getReturnType()==void.class||Boolean.FALSE.equals(result),"background playback was accepted: "+name);
        blocked++;
      }
      check(blocked==5,"not all Tmap playback entries tested");
      set(owner,"running",true);set(state,"foreground",true);
      check(!(Boolean)owner.getMethod("mute").invoke(null),"stale route owner silenced foreground Tmap");
      System.out.println("PASS Tmap: five actual playback calls blocked in background; foreground speech restored");
    }else{
      Class<?> owner=loader.loadClass("com.kisa.naver.CompanionMode");
      set(owner,"quiet",false);
      check((Boolean)owner.getMethod("shouldMuteAudio").invoke(null),"background Naver audio allowed");
      Class<?> audio=loader.loadClass("com.naver.maps.navi.v2.internal.audio.AudioControlImpl");
      Method request=null;
      for(Method method:audio.getDeclaredMethods())if(method.getName().equals("o")&&method.getParameterTypes().length==1&&method.getReturnType()==boolean.class)request=method;
      check(request!=null,"native Naver audio entry absent");
      check(Boolean.TRUE.equals(request.invoke(allocate(audio),new Object[]{null})),"background Naver native request not suppressed");
      set(owner,"quiet",true);set(state,"foreground",true);
      check(!(Boolean)owner.getMethod("shouldMuteAudio").invoke(null),"stale route owner silenced foreground Naver");
      System.out.println("PASS Naver: actual native background guide request blocked; foreground state overrides stale route ownership");
    }
  }
}
