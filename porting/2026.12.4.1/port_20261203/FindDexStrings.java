import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipFile;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedClassDef;
import com.android.tools.smali.dexlib2.dexbacked.reference.DexBackedStringReference;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;

public class FindDexStrings {
  public static void main(String[] args) throws Exception {
    try (var apk = new ZipFile(args[0])) {
      for (var file : Collections.list(apk.entries())) {
        if (!file.getName().matches("classes[0-9]*[.]dex")) continue;
        byte[] data;
        try (var stream = apk.getInputStream(file)) { data = stream.readAllBytes(); }
        if (!new String(data, StandardCharsets.ISO_8859_1).contains(args[1])) continue;
        var dex = new DexBackedDexFile(data, 0);
        for (Object raw : dex.classSection) {
          var owner = (DexBackedClassDef) raw;
          for (Iterable<?> group : List.<Iterable<?>>of(owner.getDirectMethods(), owner.getVirtualMethods())) {
            for (Object item : group) {
              var method = (Method) item;
              var body = method.getImplementation();
              if (body == null) continue;
              for (var instruction : body.getInstructions()) {
                if (instruction instanceof ReferenceInstruction ref
                    && ref.getReference() instanceof DexBackedStringReference str
                    && str.getString().contains(args[1])) {
                  System.out.printf("%s\t%s\t%s\t%s%n",
                      file.getName(), owner.getType(), method.getName(), str.getString());
                }
              }
            }
          }
        }
      }
    }
  }
}
