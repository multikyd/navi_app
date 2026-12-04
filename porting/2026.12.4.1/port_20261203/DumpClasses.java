import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipFile;
import com.android.tools.smali.baksmali.Adaptors.ClassDefinition;
import com.android.tools.smali.baksmali.BaksmaliOptions;
import com.android.tools.smali.baksmali.formatter.BaksmaliWriter;
import com.android.tools.smali.dexlib2.dexbacked.*;

public class DumpClasses {
  public static void main(String[] args) throws Exception {
    var destination = Path.of(args[1]);
    var names = new ArrayList<String>();
    for (String row : Files.readAllLines(Path.of(args[2])).subList(1, Files.readAllLines(Path.of(args[2])).size())) {
      String method = row.split("\t")[5];
      names.add(method.substring(0, method.indexOf("->")));
    }
    boolean indexed = args.length > 3 && args[3].equals("indexed");
    boolean all = args.length > 3 && (args[3].equals("full") || indexed);
    var selectedDex = new HashSet<String>();
    if (all) {
      for (String row : Files.readAllLines(Path.of(args[2])).subList(1, Files.readAllLines(Path.of(args[2])).size())) {
        String dex = row.split("\t")[2];
        if (!dex.isEmpty()) selectedDex.add(dex);
      }
    }
    var options = new BaksmaliOptions();
    options.localsDirective = true;
    options.debugInfo = true;
    try (var apk = new ZipFile(args[0])) {
      for (var entry : Collections.list(apk.entries())) {
        String entryName = entry.getName();
        if (!entryName.matches("classes[0-9]*\\.dex") || all && !selectedDex.contains(entryName)) continue;
        byte[] data;
        try (var stream = apk.getInputStream(entry)) { data = stream.readAllBytes(); }
        var dex = new DexBackedDexFile(data, 0);
        int index = 0;
        for (Object value : dex.classSection) {
          var cls = (DexBackedClassDef) value;
          if (!all && !names.contains(cls.getType())) continue;
          String name = cls.getType().substring(1, cls.getType().length()-1);
          var file = destination.resolve(entryName).resolve(indexed ? ("class-"+(++index)+".smali") : (name + ".smali"));
          Files.createDirectories(file.getParent());
          try (var writer = Files.newBufferedWriter(file)) {
            new ClassDefinition(options, cls).writeTo(new BaksmaliWriter(writer));
          }
        }
      }
    }
  }
}
