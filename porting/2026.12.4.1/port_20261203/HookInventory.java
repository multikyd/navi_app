import java.io.PrintWriter;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.ZipFile;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.*;

public class HookInventory {
  record Site(String dex, String key, Set<String> calls, int size) {}
  record App(Map<String, Site> methods, Map<String, String> types, Set<String> support) {}

  static String method(MethodReference m) {
    var out = new StringBuilder(m.getDefiningClass()).append("->").append(m.getName()).append('(');
    for (Object parameter : m.getParameterTypes()) out.append(parameter);
    return out.append(')').append(m.getReturnType()).toString();
  }

  static boolean helper(String owner) {
    return owner.startsWith("Lcom/kisa/") || owner.startsWith("Lcom/carrot/")
        || owner.contains("/Kisa") || owner.contains("/Carrot") || owner.endsWith("/AdFilter;")
        || owner.contains("/SimulationSignal") || owner.contains("/LiveSignalHeartbeat")
        || owner.contains("/ManualBumpTest");
  }

  static App scan(Path apk, boolean old, Set<String> lookup) throws Exception {
    var methods = new LinkedHashMap<String, Site>();
    var types = new TreeMap<String, String>();
    var support = new TreeSet<String>();
    try (var zip = new ZipFile(apk.toFile())) {
      for (var entry : Collections.list(zip.entries())) {
        String name = entry.getName();
        if (!name.matches("classes[0-9]*\\.dex")) continue;
        byte[] bytes;
        try (var input = zip.getInputStream(entry)) { bytes = input.readAllBytes(); }
        var dex = new DexBackedDexFile(bytes, 0);
        for (Object rawClass : dex.classSection) {
          var cls = (DexBackedClassDef) rawClass;
          types.put(cls.getType(), name);
          boolean isHelper = old && helper(cls.getType());
          if (isHelper) support.add(cls.getType());
          if (isHelper) continue;
          for (Iterable<?> group : List.<Iterable<?>>of(cls.getDirectMethods(), cls.getVirtualMethods())) {
          for (Object rawMethod : group) {
            var m = (Method) rawMethod;
            String key = method(m);
            if (!old && !lookup.contains(key)) continue;
            var body = m.getImplementation();
            if (body == null) continue;
            var calls = new TreeSet<String>();
            int size = 0;
            for (Object rawOp : body.getInstructions()) {
              var op = (Instruction) rawOp;
              size += op.getCodeUnits();
              if (!old || !(op instanceof ReferenceInstruction ref)) continue;
              Reference target = ref.getReference();
              if (target instanceof MethodReference call && helper(call.getDefiningClass())) calls.add(method(call));
              else if (target instanceof FieldReference field && helper(field.getDefiningClass()))
                calls.add(field.getDefiningClass()+"->"+field.getName()+":"+field.getType());
            }
            if (!old || !calls.isEmpty()) {
              methods.put(key, new Site(name, key, calls, size));
            }
          }
          }
        }
      }
    }
    return new App(methods, types, support);
  }

  public static void main(String[] args) throws Exception {
    App before = scan(Path.of(args[0]), true, Set.of());
    App after = scan(Path.of(args[1]), false, before.methods.keySet());
    var counts = new TreeMap<String, Integer>();
    try (var output = new PrintWriter(args[2], java.nio.charset.StandardCharsets.UTF_8)) {
      output.println("status\told_dex\tnew_dex\told_units\tnew_units\tnative_method\thelpers");
      for (Site site : before.methods.values()) {
        Site match = after.methods.get(site.key);
        String owner = site.key.substring(0, site.key.indexOf("->"));
        String status = match != null ? "EXACT_SIGNATURE" :
            after.types.containsKey(owner) ? "METHOD_CHANGED" : "CLASS_CHANGED";
        counts.merge(status, 1, Integer::sum);
        output.printf("%s\t%s\t%s\t%d\t%d\t%s\t%s%n", status, site.dex,
            after.types.getOrDefault(owner, ""), site.size, match == null ? 0 : match.size,
            site.key, String.join(" | ", site.calls));
      }
    }
    System.out.println(counts + " | custom classes: " + before.support.size());
    try (var output = new PrintWriter(args[2] + ".classes", java.nio.charset.StandardCharsets.UTF_8)) {
      for (String type : before.support) output.println(before.types.get(type) + "\t" + type);
    }
  }
}
