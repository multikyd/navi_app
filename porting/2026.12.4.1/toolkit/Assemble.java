import java.nio.file.*;
import java.io.*;
import brut.androlib.smali.SmaliBuilder;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.writer.builder.DexBuilder;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
public class Assemble { public static void main(String[] a) throws Exception {
 var builder=new SmaliBuilder(30); var dex=new DexBuilder(new Opcodes(28)); int count=0;
 try(var files=Files.walk(Path.of(a[0]))){for(var file:files.filter(p->p.toString().endsWith(".smali")).toList()) {if(!builder.buildFile(file.toFile(),dex))throw new Exception("Assembly failed: "+file); count++;}}
 var store=new FileDataStore(new File(a[1])); dex.writeTo(store); System.out.println("Assembled "+count+" classes");
}}
