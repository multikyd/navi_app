import java.util.*;
import java.util.zip.ZipFile;
import com.android.tools.smali.dexlib2.dexbacked.*;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.Field;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.*;

public class LinkAudit {
  record Owner(String parent, List<?> interfaces, Set<String> members) {}

  static boolean internal(String name) {
    return name.startsWith("Lcom/kisa/") || name.startsWith("Lcom/skt/tmap/")
        || name.startsWith("Lcom/tmapmobility/") || name.startsWith("Lcom/naver/")
        || name.startsWith("Lkotlin/") || name.startsWith("Lkotlinx/");
  }

  static String key(MethodReference ref) {
    var result = new StringBuilder(ref.getName()).append('(');
    for (Object type : ref.getParameterTypes()) result.append(type);
    return result.append(')').append(ref.getReturnType()).toString();
  }

  static String key(FieldReference ref) { return ref.getName() + ":" + ref.getType(); }

  static boolean found(Map<String, Owner> types, String name, String member, Set<String> seen) {
    if (name == null || !seen.add(name)) return false;
    if (name.equals("Ljava/lang/Object;"))
      return Set.of("<init>()V", "equals(Ljava/lang/Object;)Z", "hashCode()I",
          "toString()Ljava/lang/String;", "getClass()Ljava/lang/Class;", "clone()Ljava/lang/Object;",
          "finalize()V", "notify()V", "notifyAll()V", "wait()V", "wait(J)V", "wait(JI)V").contains(member);
    Owner owner = types.get(name);
    if (owner == null) return !internal(name);
    if (owner.members.contains(member)) return true;
    if (member.startsWith("<init>")) return false;
    if (found(types, owner.parent, member, seen)) return true;
    for (Object parent : owner.interfaces) if (found(types, parent.toString(), member, seen)) return true;
    return false;
  }

  public static void main(String[] args) throws Exception {
    int first = Integer.parseInt(args[1]);
    var types = new HashMap<String, Owner>();
    var refs = new TreeMap<String, Set<String>>();
    try (var zip = new ZipFile(args[0])) {
      for (var entry : Collections.list(zip.entries())) {
        String name = entry.getName();
        if (!name.matches("classes[0-9]*\\.dex")) continue;
        String digits = name.substring(7,name.length()-4);
        int n = digits.isEmpty()?1:Integer.parseInt(digits);
        byte[] data;
        try (var stream = zip.getInputStream(entry)) { data = stream.readAllBytes(); }
        var dex = new DexBackedDexFile(data, 0);
        for (Object raw : dex.classSection) {
          var cls = (DexBackedClassDef) raw;
          String type = cls.getType();
          if (!internal(type) && n < first) continue;
          Set<String> members = new HashSet<>();
          if (types.put(type, new Owner(cls.getSuperclass(), cls.getInterfaces(), members)) != null)
            throw new IllegalStateException("Duplicate definition: " + type);
          if (n >= first) {
            if (cls.getSuperclass()!=null && internal(cls.getSuperclass()))
              refs.computeIfAbsent(cls.getSuperclass()+"-><type>",k->new TreeSet<>()).add(type);
            for (Object face : cls.getInterfaces())
              if (internal(face.toString()))
                refs.computeIfAbsent(face+"-><type>",k->new TreeSet<>()).add(type);
          }
          for (Iterable<?> group : List.<Iterable<?>>of(cls.getStaticFields(),cls.getInstanceFields()))
            for (Object f : group) members.add(key((Field) f));
          for (Iterable<?> group : List.<Iterable<?>>of(cls.getDirectMethods(),cls.getVirtualMethods())) {
            for (Object m : group) {
              Method method = (Method) m;
              members.add(key(method));
              var body = method.getImplementation();
              if (body == null) continue;
              for (Object instruction : body.getInstructions()) {
                if (!(instruction instanceof ReferenceInstruction ref)) continue;
                String owner, member;
                if (ref.getReference() instanceof MethodReference target) {
                  owner = target.getDefiningClass();
                  member = key(target);
                } else if (ref.getReference() instanceof FieldReference target) {
                  owner = target.getDefiningClass();
                  member = key(target);
                } else continue;
                if (n < first && !owner.startsWith("Lcom/kisa/")) continue;
                if (internal(owner)) refs.computeIfAbsent(owner+"->"+member,k->new TreeSet<>()).add(type);
              }
            }
          }
        }
      }
    }
    int missing = 0;
    for (var entry : refs.entrySet()) {
      int split = entry.getKey().indexOf("->");
      String owner=entry.getKey().substring(0,split), member=entry.getKey().substring(split+2);
      if (member.equals("<type>")?types.containsKey(owner):found(types,owner,member,new HashSet<>()))continue;
      System.out.println(entry.getKey()+" "+entry.getValue());
      missing++;
    }
    System.out.println("Missing internal references: " + missing);
  }
}
