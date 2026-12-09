import android.os.Looper;
import android.os.SystemClock;
import dalvik.system.PathClassLoader;
import org.json.JSONObject;
import java.lang.reflect.Method;

public final class TmapSignalFormatsProbe {
  static void check(boolean value,String message) {
    if(!value)throw new AssertionError(message);
  }
  static Object call(Class<?> type,String name,Class<?>[] args,Object... values)throws Exception{
    Method method=type.getDeclaredMethod(name,args);
    method.setAccessible(true);
    return method.invoke(null,values);
  }
  public static void main(String[] args)throws Exception {
    Looper.prepareMainLooper();
    ClassLoader loader=new PathClassLoader(args[0],TmapSignalFormatsProbe.class.getClassLoader());
    Class<?> panel=loader.loadClass("com.kisa.transport.SignalPanel");
    Class<?>[] one={JSONObject.class};
    Class<?>[] render={JSONObject.class,long.class};
    JSONObject raw=new JSONObject("{\"distance\":50,\"states\":[{\"movement\":1,\"lightState\":6,\"remainTime\":12},{\"movement\":2,\"lightState\":3,\"remainTime\":68},{\"movement\":5,\"lightState\":3,\"remainTime\":19},{\"movement\":7,\"lightState\":6,\"remainTime\":5}]}");
    JSONObject parsed=(JSONObject)call(panel,"detailSignal",one,raw);
    check(parsed.getString("straight").equals("GREEN_LIGHT_ON"),"raw straight color");
    check(parsed.getString("left").equals("RED_LIGHT_ON"),"raw left color");
    check(parsed.getInt("left_remain_time")==68,"independent left time");
    check(parsed.getInt("right_remain_time")==19,"SDK right movement must be 5");
    check(parsed.getInt("uturn_remain_time")==5,"SDK uturn movement must be 7");
    String text=call(panel,"render",render,parsed,0L).toString();
    check(text.contains("\u2191 \u25cf 12\uCD08")&&text.contains("\u2190 \u25cf 68\uCD08"),"both directions visible");
    check(!raw.has("straight"),"raw C4 packet mutated");
    JSONObject legacy=new JSONObject("{\"distance\":50,\"isRedLightOn\":true,\"isGreenLightOn\":false,\"isLeftLightOn\":true,\"redLightRemainTime\":33,\"leftLightRemainTime\":7}");
    JSONObject summary=(JSONObject)call(panel,"basicSignal",one,legacy);
    check(summary.getString("straight").equals("RED_LIGHT_ON"),"native isRedLightOn");
    check(summary.getString("left").equals("GREEN_LIGHT_ON"),"native isLeftLightOn");
    check(summary.getInt("straight_remain_time")==33&&summary.getInt("left_remain_time")==7,"legacy times mixed");
    JSONObject normalized=new JSONObject("{\"distance\":50,\"straight\":\"RED_LIGHT_ON\",\"straight_remain_time\":17,\"left\":\"GREEN_LIGHT_ON\",\"left_remain_time\":8}");
    JSONObject unchanged=(JSONObject)call(panel,"detailSignal",one,normalized);
    check(unchanged.getInt("left_remain_time")==8,"normalized input regressed");
    JSONObject packet=new JSONObject().put("ssinf",raw).put("rgdata",new JSONObject().put("nTBTCode",0));
    call(panel,"observe",new Class<?>[]{JSONObject.class,String.class},packet,"tmap");
    String latest=call(panel,"renderLatest",new Class<?>[]{long.class},SystemClock.elapsedRealtime()).toString();
    check(latest.contains("\u2191")&&latest.contains("\u2190"),"route direction removed other signal");
    JSONObject missing=(JSONObject)call(panel,"detailSignal",one,new JSONObject("{\"distance\":50,\"states\":[{\"movement\":1,\"lightState\":3,\"remainTime\":9}]}"));
    check(!call(panel,"render",render,missing,0L).toString().contains("\u2190"),"fabricated left signal");
    String expired=call(panel,"render",render,parsed,100000L).toString();
    check(expired.isEmpty(),"stale signal displayed");
    JSONObject conflict=(JSONObject)call(panel,"detailSignal",one,new JSONObject("{\"distance\":50,\"states\":[{\"movement\":2,\"lightState\":3,\"remainTime\":9},{\"movement\":2,\"lightState\":6,\"remainTime\":7}]}"));
    check(conflict.getString("left").equals("UNAVAILABLE"),"conflicting duplicate accepted");
    System.out.println("PASS raw SDK directions, native flags, independent timers, normalized input, straight-route dual display, stale/unknown rejection; no C4 transmission");
  }
}
