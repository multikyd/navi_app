import java.nio.file.*;
import brut.androlib.smali.SmaliBuilder;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.writer.builder.DexBuilder;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;

public class AssembleGroup {
  public static void main(String[] args) throws Exception {
    var root = Path.of(args[0]);
    boolean spill = Boolean.parseBoolean(args[2]);
    var prefixes = args[3].split(",");
    var parser = new SmaliBuilder(30);
    var builder = new DexBuilder(new Opcodes(28));
    int count = 0;
    try (var walk = Files.walk(root)) {
      for (var file : walk.filter(path -> path.toString().endsWith(".smali")).sorted().toList()) {
        String header;
        try (var reader = Files.newBufferedReader(file)) { header = reader.readLine(); }
        String rel = header.substring(header.lastIndexOf(" L")+2);
        boolean group = java.util.Arrays.stream(prefixes).anyMatch(rel::startsWith);
        if (group != spill) continue;
        if (!parser.buildFile(file.toFile(), builder)) throw new Exception("Assembly failed: "+file);
        ++count;
      }
    }
    if (count == 0) throw new IllegalStateException("Empty DEX partition");
    builder.writeTo(new FileDataStore(Path.of(args[1]).toFile()));
    System.out.println("Assembled " + count + " classes");
  }
}
