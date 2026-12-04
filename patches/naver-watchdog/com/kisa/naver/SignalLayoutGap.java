package com.kisa.naver;

import android.util.Log;
import java.lang.reflect.Method;

/** Adds space above Naver's native safety group via its Compose slot padding. */
public final class SignalLayoutGap {
  private static Object state;
  private static Method read, write, padding, copyPadding, copySlot;
  private static Method[] slotFields, paddingFields;
  private static float gap;
  private static boolean absolute;
  private static boolean unavailable;

  private static void bind(Class<?> slot) throws ReflectiveOperationException {
    ClassLoader loader = slot.getClassLoader();
    Class<?> compose = loader.loadClass("androidx.compose.runtime.SnapshotStateKt");
    Class<?> policy = loader.loadClass("androidx.compose.runtime.SnapshotMutationPolicy");
    Class<?> mutable = loader.loadClass("androidx.compose.runtime.MutableState");
    padding = slot.getMethod("n");
    Class<?> pad = padding.getReturnType();
    copyPadding = pad.getMethod("e", float.class, float.class, float.class, float.class);
    paddingFields = new Method[]{pad.getMethod("a"), pad.getMethod("b"), pad.getMethod("c"), pad.getMethod("d")};
    slotFields = new Method[]{slot.getMethod("a"), slot.getMethod("b"), slot.getMethod("d"),
        slot.getMethod("e"), slot.getMethod("f"), slot.getMethod("g")};
    copySlot = slot.getMethod("h", boolean.class, slotFields[1].getReturnType(), pad,
        slotFields[2].getReturnType(), slotFields[3].getReturnType(), slotFields[4].getReturnType(), boolean.class);
    read = mutable.getMethod("getValue");
    write = mutable.getMethod("setValue", Object.class);
    state = compose.getMethod("l", Object.class, policy, int.class, Object.class)
        .invoke(null, new Spacing(gap, absolute), null, 2, null);
  }

  public static Object shiftSafety(Object slot) {
    if (unavailable || slot == null) return slot;
    try {
      if (state == null) bind(slot.getClass());
      Spacing spacing = (Spacing) read.invoke(state);
      if (spacing.value <= 0) return slot;
      Object pad = padding.invoke(slot);
      float top = ((Number) paddingFields[0].invoke(pad)).floatValue();
      if (!Float.isFinite(top)) return slot;
      float target = spacing.absolute ? Math.max(top, spacing.value) : top + spacing.value;
      if (target == top) return slot;
      Object shifted = copyPadding.invoke(pad, target, paddingFields[1].invoke(pad),
          paddingFields[2].invoke(pad), paddingFields[3].invoke(pad));
      return copySlot.invoke(slot, slotFields[0].invoke(slot), slotFields[1].invoke(slot), shifted,
          slotFields[2].invoke(slot), slotFields[3].invoke(slot), slotFields[4].invoke(slot), slotFields[5].invoke(slot));
    } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
      unavailable = true;
      Log.w("KisaSignalLayout", "Native safety slot unavailable", error);
      return slot;
    }
  }

  static void reserveBelow(float top) {
    update(top, true);
  }

  static boolean setHeight(float dp) {
    return update(dp, false);
  }

  private static boolean update(float dp, boolean fromTop) {
    if ((dp == gap && fromTop == absolute) || unavailable) return false;
    gap = dp;
    absolute = fromTop;
    if (state == null) return true;
    try {
      write.invoke(state, new Spacing(dp, fromTop));
      return true;
    } catch (ReflectiveOperationException | RuntimeException error) {
      unavailable = true;
      Log.w("KisaSignalLayout", "Could not update safety slot gap", error);
      return false;
    }
  }

  private static final class Spacing {
    final float value;
    final boolean absolute;
    Spacing(float value, boolean absolute) {
      this.value = value;
      this.absolute = absolute;
    }
  }

  private SignalLayoutGap() {}
}
