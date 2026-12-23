package fixture;
import java.lang.instrument.*;
import java.security.*;
import java.nio.charset.*;
public class Plugin {
  public static void initialize(Instrumentation inst) {
    inst.addTransformer(new ClassFileTransformer(){
      @Override public byte[] transform(ClassLoader l,String n,Class<?> c,ProtectionDomain p,byte[] data){
        if(!"Fixture".equals(n))return null;
        byte[] a="ORIGINAL".getBytes(StandardCharsets.UTF_8),b="MODIFIED".getBytes(StandardCharsets.UTF_8);
        for(int i=0;i+8<=data.length;i++){boolean match=true;for(int j=0;j<8;j++)if(data[i+j]!=a[j])match=false;if(match){byte[] copy=data.clone();System.arraycopy(b,0,copy,i,8);return copy;}}
        return null;
      }
    },false);
  }
}
