import java.io.File;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import com.android.tools.smali.dexlib2.*;
import com.android.tools.smali.dexlib2.iface.*;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.immutable.*;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference;
import com.android.tools.smali.dexlib2.builder.*;
import com.android.tools.smali.dexlib2.builder.instruction.*;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;

/** Patches only navigation audio entry points. Runtime resources remain in the input APK. */
class ForegroundAudioDex {
  static final String TMAP="Lcom/skt/tmap/route/RGAudioHelper;";
  static final String NAVER="Lcom/naver/maps/navi/v2/internal/audio/AudioControlImpl;";
  static int patched;
  static Method edit(Method method,boolean tmap) {
    var original=method.getImplementation();
    if(original==null)return method;
    var body=new MutableMethodImplementation(original);
    if(tmap) {
      if(!Set.of("writeAudioBuffer","writeAudioScript","resumeAudioTrack","playEffectSound").contains(method.getName()))return method;
      int parameters=(method.getAccessFlags()&8)==0?1:0;
      for(var type:method.getParameterTypes())parameters+=type.toString().equals("J")||type.toString().equals("D")?2:1;
      if(body.getRegisterCount()<=parameters)throw new IllegalStateException("No scratch register: "+method);
      if(!Set.of("Z","V").contains(method.getReturnType()))throw new IllegalStateException("Unexpected return: "+method);
      var first=body.getInstructions().get(0);
      if(first instanceof ReferenceInstruction ref && ref.getReference() instanceof MethodReference target &&
         target.getDefiningClass().equals("Lcom/kisa/transport/NaviAppState;")&&target.getName().equals("isForeground")){
        patched++;
        return method;
      }
      var entry=body.newLabelForIndex(0);
      var foreground=new ImmutableMethodReference("Lcom/kisa/transport/NaviAppState;","isForeground",List.of(),"Z");
      body.addInstruction(0,new BuilderInstruction35c(Opcode.INVOKE_STATIC,0,0,0,0,0,0,foreground));
      body.addInstruction(1,new BuilderInstruction11x(Opcode.MOVE_RESULT,0));
      body.addInstruction(2,new BuilderInstruction21t(Opcode.IF_NEZ,0,entry));
      body.addInstruction(3,new BuilderInstruction11n(Opcode.CONST_4,0,0));
      body.addInstruction(4,method.getReturnType().equals("Z")?
        new BuilderInstruction11x(Opcode.RETURN,0):new BuilderInstruction10x(Opcode.RETURN_VOID));
      patched++;
    } else {
      boolean changed=false;
      for(int i=0;i<body.getInstructions().size();i++) {
        var instruction=body.getInstructions().get(i);
        if(instruction instanceof ReferenceInstruction ref && ref.getReference() instanceof MethodReference target &&
           target.getDefiningClass().equals("Lcom/kisa/naver/CompanionMode;")&&
           (target.getName().equals("background")||target.getName().equals("shouldMuteAudio"))) {
          if(!target.getParameterTypes().isEmpty()||!target.getReturnType().equals("Z"))throw new IllegalStateException("Unexpected audio gate");
          if(target.getName().equals("shouldMuteAudio")){patched++;continue;}
          var foreground=new ImmutableMethodReference(target.getDefiningClass(),"shouldMuteAudio",List.of(),"Z");
          body.replaceInstruction(i,new BuilderInstruction35c(Opcode.INVOKE_STATIC,0,0,0,0,0,0,foreground));
          changed=true;patched++;
        }
      }
      if(!changed)return method;
    }
    return new ImmutableMethod(method.getDefiningClass(),method.getName(),method.getParameters(),method.getReturnType(),
      method.getAccessFlags(),method.getAnnotations(),method.getHiddenApiRestrictions(),body);
  }
  public static void main(String[] args)throws Exception {
    boolean tmap=args[1].equals("tmap");
    if(!tmap&&!args[1].equals("naver-map"))throw new IllegalArgumentException("Unknown app");
    String root=tmap?TMAP:NAVER;
    var apk=DexFileFactory.loadDexContainer(new File(args[0]),Opcodes.getDefault());
    var pool=new DexPool(Opcodes.getDefault());
    int classes=0;
    for(String name:apk.getDexEntryNames())for(var cls:apk.getEntry(name).getDexFile().getClasses()) {
      if(!cls.getType().equals(root))continue;
      if(cls.getType().equals(root)) {
        var methods=new ArrayList<Method>();
        for(var method:cls.getMethods())methods.add(edit(method,tmap));
        pool.internClass(new ImmutableClassDef(cls.getType(),cls.getAccessFlags(),cls.getSuperclass(),cls.getInterfaces(),
          cls.getSourceFile(),cls.getAnnotations(),cls.getFields(),methods));
      } else pool.internClass(cls);
      classes++;
    }
    if(patched!=(tmap?5:2))throw new IllegalStateException("Expected audio hooks missing: "+patched);
    Path folder=Path.of(args[2]);Files.createDirectories(folder);
    Path dex=folder.resolve("classes.dex");var store=new FileDataStore(dex.toFile());
    try{pool.writeTo(store);}finally{store.close();}
    try(var out=new ZipOutputStream(Files.newOutputStream(folder.resolve("native-audio.zip")))) {
      out.putNextEntry(new ZipEntry("classes.dex"));Files.copy(dex,out);out.closeEntry();
    }
    System.out.println("Verified "+patched+" foreground audio gates; retained "+classes+" class-family members");
  }
}
