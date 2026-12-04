package com.kisa.naverportprobe;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;
import android.os.SystemClock;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import org.json.JSONObject;

public final class NaverPortProbe extends Instrumentation {
  @Override public void onCreate(Bundle args) {
    super.onCreate(args);
    start();
  }

  @Override public void onStart() {
    Bundle result = new Bundle();
    try {
      ClassLoader loader = getTargetContext().getClassLoader();
      Class<?> thresholds = loader.loadClass("com.naver.map.core.common.model.SpeedLimitSoundThreshold");
      List<?> entries = (List<?>) thresholds.getMethod("getEntries").invoke(null);
      Object option = thresholds.getField("OVER_10_PERCENT").get(null);
      int key = (Integer) thresholds.getMethod("getKph").invoke(option);
      Object companion = thresholds.getField("Companion").get(null);
      Object restored = companion.getClass().getMethod("from", int.class).invoke(companion, key);
      Class<?> math = loader.loadClass("com.kisa.naver.BridgeMath");
      Method exceeds = math.getMethod("warningExceeded", double.class, double.class, int.class);
      if (entries.size()!=4 || !entries.contains(option) || restored!=option || key!=-10)
        throw new IllegalStateException("10 percent entry missing from the persisted settings options");
      if ((Boolean) exceeds.invoke(null, 54.99, 50.0, key)
          || !(Boolean) exceeds.invoke(null, 55.0, 50.0, key)
          || !(Boolean) exceeds.invoke(null, 88.0, 80.0, key))
        throw new IllegalStateException("Incorrect 10 percent overspeed boundary");
      result.putBoolean("percent_entry_and_warning_boundary", true);
      Class<?> preferences = loader.loadClass("com.naver.map.core.common.preference.NaviPreference");
      Object preference = preferences.getField("m1").get(null);
      Class<?> prefType = loader.loadClass("com.naver.map.base.common.util.Pref");
      Object selected = prefType.getMethod("get").invoke(preference);
      result.putString("saved_overspeed_option", ((Enum<?>) selected).name());
      runOnMainSync(() -> {
        try {
          verifyNativeSignal(loader);
          result.putBoolean("native_signal_pairs_with_direction_rows", true);
        } catch (ReflectiveOperationException | RuntimeException failure) {
          result.putString("error", failure.toString());
        }
      });
    } catch (Throwable failure) {
      while (failure.getCause()!=null) failure=failure.getCause();
      result.putString("error", failure.toString());
    }
    finish(result.containsKey("error") ? Activity.RESULT_CANCELED : Activity.RESULT_OK, result);
  }

  private static void verifyNativeSignal(ClassLoader loader) throws ReflectiveOperationException {
    String model = "com.naver.map.core.navigation.model.";
    Class<?> guide = loader.loadClass(model+"SignalGuideInfo");
    Class<?> color = loader.loadClass(model+"SignalStateInfo");
    Class<?> info = loader.loadClass(model+"SignalInfo");
    Class<?> traffic = loader.loadClass(model+"TrafficSignalInfo");
    Class<?> compose = loader.loadClass("com.naver.map.core.navigation.compose.TrafficSignalKt");
    Class<?> layout = loader.loadClass("com.kisa.naver.NaverSignalLayout");
    Object straight = info.getConstructor(guide, color, int.class, int.class).newInstance(
        enumValue(guide,"STRAIGHT"), enumValue(color,"RED"), 5, 0);
    Object left = info.getConstructor(guide, color, int.class, int.class).newInstance(
        enumValue(guide,"LEFT"), enumValue(color,"GREEN"), 0, 0);
    Object sample = traffic.getConstructor(int.class, List.class, boolean.class, String.class)
        .newInstance(1234, Arrays.asList(straight, left), false, "");
    Method createState = compose.getMethod("p", boolean.class, boolean.class, traffic, boolean.class);
    Object visible = createState.invoke(null, true, true, sample, false);
    Object hidden = createState.invoke(null, false, true, sample, false);
    Object modifier = loader.loadClass("androidx.compose.ui.Modifier").getField("g3").get(null);
    Method track = layout.getMethod("track", Object.class, Object.class);
    Method text = layout.getDeclaredMethod("text");
    text.setAccessible(true);
    if (track.invoke(null, visible, modifier) == modifier)
      throw new IllegalStateException("Native signal modifier was not connected");
    String rows = text.invoke(null).toString();
    if (!rows.contains("↑ ● 5초") || rows.contains("←") || rows.contains("1234m"))
      throw new IllegalStateException("Incorrect native directional rows: "+rows);
    Method textAt = layout.getDeclaredMethod("textAt", long.class);
    textAt.setAccessible(true);
    long now = SystemClock.elapsedRealtime();
    for (int elapsed = 1; elapsed < 5; elapsed++) {
      if (!textAt.invoke(null, now + elapsed * 1000L).toString().contains((5-elapsed)+"초"))
        throw new IllegalStateException("Repeated native snapshot did not count down");
    }
    if (!textAt.invoke(null, now + 5000).toString().isEmpty())
      throw new IllegalStateException("Expired native countdown remained visible");
    Object repeated = createState.invoke(null, true, true, sample, false);
    track.invoke(null, repeated, modifier);
    if (!textAt.invoke(null, now + 5000).toString().isEmpty())
      throw new IllegalStateException("Recomposing the same phase restarted its countdown");
    Method distance = layout.getDeclaredMethod("updateSample", int.class, JSONObject.class, JSONObject.class);
    distance.setAccessible(true);
    JSONObject raw, deadlines;
    try {
      now = SystemClock.elapsedRealtime();
      raw = new JSONObject().put("distance", 194).put("left", "GREEN_LIGHT_ON").put("straight", "RED_LIGHT_ON");
      deadlines = new JSONObject().put("left", now+1000).put("straight", now+4000);
    } catch (org.json.JSONException failure) {
      throw new IllegalStateException(failure);
    }
    distance.invoke(null, 1234, raw, deadlines);
    String merged = text.invoke(null).toString();
    if (!merged.startsWith("신호 194m\n") || !merged.contains("← ● 1초") || !merged.contains("↑ ● 4초"))
      throw new IllegalStateException("Raw deadline did not replace the stale native value");
    resultAfterRawExpiry(textAt, now);
    track.invoke(null, hidden, modifier);
    if (!text.invoke(null).toString().isEmpty())
      throw new IllegalStateException("Direction rows should hide with the native traffic light");
    Class<?> safety = loader.loadClass("com.naver.map.core.navigation.compose.SafetyControlKt");
    Method signPadding = safety.getDeclaredMethod("kisaSignPadding", loader.loadClass("androidx.compose.ui.Modifier"));
    signPadding.setAccessible(true);
    if (signPadding.invoke(null, modifier) == modifier)
      throw new IllegalStateException("Road sign padding was not applied");
  }

  private static void resultAfterRawExpiry(Method textAt, long now) throws ReflectiveOperationException {
    if (!textAt.invoke(null, now+4000).toString().isEmpty())
      throw new IllegalStateException("Expired raw countdown reverted to the native value");
  }

  private static Object enumValue(Class<?> type, String name) {
    for (Object value : type.getEnumConstants()) {
      if (((Enum<?>) value).name().equals(name)) return value;
    }
    throw new IllegalArgumentException(type.getName()+" has no "+name);
  }
}
