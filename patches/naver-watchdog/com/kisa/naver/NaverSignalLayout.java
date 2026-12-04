package com.kisa.naver;

import android.graphics.Rect;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import org.json.JSONObject;
import com.kisa.transport.SignalPanel;

/** Uses the same signal snapshot and layout coordinates as the stock traffic light. */
public final class NaverSignalLayout {
  private static final Map<Object, SignalRows> rows = Collections.synchronizedMap(new WeakHashMap<>());
  private static final String[] directions = {"straight", "left", "right", "uturn"};
  private static Method positionModifier, attached, boundsInWindow;
  private static Method[] edges;
  private static Object positionCallback;
  private static WeakReference<Object> coordinates = new WeakReference<>(null);
  private static SignalRows current, lastNative;
  private static volatile SignalSample sample;
  private static boolean failed;

  public static void remember(Object state, Object signal) {
    if (failed) return;
    try {
      int junction = number(signal, "j");
      long now = SystemClock.elapsedRealtime();
      JSONObject data = new JSONObject();
      JSONObject deadlines = new JSONObject();
      for (Object item : (List<?>) call(signal, "k")) {
        if (item == null) continue;
        String direction = ((Enum<?>) call(item, "g")).name().toLowerCase(Locale.ROOT).replace("u_turn", "uturn");
        String color = ((Enum<?>) call(item, "j")).name();
        int seconds = number(item, "i");
        if (seconds > 0 && ("RED".equals(color) || "YELLOW".equals(color) || "GREEN".equals(color))) {
          String stateName = color + "_LIGHT_ON";
          String secondsKey = direction + "_remain_time";
          long deadline = now + seconds * 1000L;
          SignalRows previous = lastNative;
          if (previous != null && previous.junction == junction && stateName.equals(previous.data.optString(direction))) {
            int oldSeconds = previous.data.optInt(secondsKey);
            // Recomposition can repeat the same native number. Keep that phase's original deadline.
            if (seconds == oldSeconds) deadline = previous.deadlines.optLong(direction, deadline);
          }
          data.put(direction, stateName).put(secondsKey, seconds);
          deadlines.put(direction, deadline);
        }
      }
      lastNative = new SignalRows(junction, data, deadlines);
      rows.put(state, lastNative);
    } catch (ReflectiveOperationException | RuntimeException | org.json.JSONException error) {
      Log.w("KisaSignalLayout", "Could not read native signal rows", error);
    }
  }

  public static Object track(Object state, Object modifier) {
    if (failed) return modifier;
    try {
      current = Boolean.TRUE.equals(call(state, "l")) ? rows.get(state) : null;
      NaverBridge.refreshNativePanel();
      if (current == null) return modifier;
      if (positionCallback == null) bind(state.getClass().getClassLoader());
      return positionModifier.invoke(null, modifier, positionCallback);
    } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
      failed = true;
      current = null;
      Log.w("KisaSignalLayout", "Could not connect to native traffic light", error);
      return modifier;
    }
  }

  private static void bind(ClassLoader loader) throws ReflectiveOperationException {
    Class<?> modifier = loader.loadClass("androidx.compose.ui.Modifier");
    Class<?> callback = loader.loadClass("kotlin.jvm.functions.Function1");
    Class<?> coordinateType = loader.loadClass("androidx.compose.ui.layout.LayoutCoordinates");
    Class<?> rect = loader.loadClass("androidx.compose.ui.geometry.Rect");
    positionModifier = loader.loadClass("androidx.compose.ui.layout.OnGloballyPositionedModifierKt")
        .getMethod("a", modifier, callback);
    boundsInWindow = loader.loadClass("androidx.compose.ui.layout.LayoutCoordinatesKt")
        .getMethod("d", coordinateType, boolean.class);
    attached = coordinateType.getMethod("j");
    edges = new Method[]{rect.getMethod("b"), rect.getMethod("c"), rect.getMethod("d"), rect.getMethod("e")};
    Object unit = loader.loadClass("kotlin.Unit").getField("a").get(null);
    positionCallback = Proxy.newProxyInstance(loader, new Class<?>[]{callback}, (proxy, method, args) -> {
      switch (method.getName()) {
        case "invoke":
          coordinates = new WeakReference<>(args[0]);
          NaverBridge.refreshNativePanel();
          return unit;
        case "equals": return proxy == args[0];
        case "hashCode": return System.identityHashCode(proxy);
        case "toString": return "Naver traffic light position";
        default: throw new UnsupportedOperationException(method.getName());
      }
    });
  }

  static void updateSample(int junction, JSONObject data, JSONObject deadlines) {
    sample = new SignalSample(junction, data, deadlines, SystemClock.elapsedRealtime());
  }

  static CharSequence text() {
    return textAt(SystemClock.elapsedRealtime());
  }

  private static CharSequence textAt(long now) {
    SignalRows signal = current;
    if (signal == null) return "";
    SignalSample recent = sample;
    boolean sameJunction = recent != null && signal.junction == recent.junction && now - recent.receivedAt <= 4000;
    try {
      JSONObject merged = new JSONObject();
      int distance = sameJunction ? recent.data.optInt("distance", -1) : -1;
      merged.put("distance", distance);
      for (String direction : directions) {
        boolean useRaw = sameJunction && recent.deadlines.has(direction);
        long deadline = useRaw ? recent.deadlines.optLong(direction) : signal.deadlines.optLong(direction);
        if (deadline <= now) continue;
        String color = (useRaw ? recent.data : signal.data).optString(direction);
        merged.put(direction, color).put(direction + "_remain_time", (deadline - now + 999) / 1000);
      }
      return SignalPanel.renderDirections(merged, 0, distance >= 0);
    } catch (org.json.JSONException ignored) {
      return "";
    }
  }

  static Rect anchor(View root) {
    Object position = coordinates.get();
    if (position == null || current == null) return null;
    try {
      if (!Boolean.TRUE.equals(attached.invoke(position))) return null;
      Object rect = boundsInWindow.invoke(null, position, true);
      int[] origin = new int[2];
      root.getLocationInWindow(origin);
      Rect result = new Rect(edge(rect, 0) - origin[0], edge(rect, 1) - origin[1],
          edge(rect, 2) - origin[0], edge(rect, 3) - origin[1]);
      return result.isEmpty() ? null : result;
    } catch (ReflectiveOperationException | RuntimeException ignored) {
      return null;
    }
  }

  private static final class SignalRows {
    final int junction;
    final JSONObject data, deadlines;
    SignalRows(int junction, JSONObject data, JSONObject deadlines) {
      this.junction = junction;
      this.data = data;
      this.deadlines = deadlines;
    }
  }

  private static final class SignalSample {
    final int junction;
    final JSONObject data, deadlines;
    final long receivedAt;
    SignalSample(int junction, JSONObject data, JSONObject deadlines, long receivedAt) {
      this.junction = junction;
      this.data = data;
      this.deadlines = deadlines;
      this.receivedAt = receivedAt;
    }
  }

  private static int edge(Object rect, int index) throws ReflectiveOperationException {
    return Math.round(((Number) edges[index].invoke(rect)).floatValue());
  }

  private static Object call(Object instance, String name) throws ReflectiveOperationException {
    return instance.getClass().getMethod(name).invoke(instance);
  }

  private static int number(Object instance, String name) throws ReflectiveOperationException {
    return ((Number) call(instance, name)).intValue();
  }

  private NaverSignalLayout() {}
}
