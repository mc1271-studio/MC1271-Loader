package org.mc1271.loader;

import java.io.*;
import java.lang.instrument.*;
import java.lang.reflect.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.jar.*;
import java.util.regex.*;
import java.util.zip.*;

public final class Loader {
    public static final String VERSION="1.1.0", MINECRAFT="26.3";
    public static final String MARKER="META-INF/mc1271.mod.json";
    private static final List<JarFile> ACTIVE=new ArrayList<>();
    private static Path log;
    private static final List<String> HISTORY=new ArrayList<>();
    private static NativeSplash splash;
    private static boolean loggerScheduled;
    private record Mod(Path path,String id,String version,String entry,String sha256) {}
    private static synchronized void report(String text) {
        String line="[MC1271 Loader "+VERSION+"] "+text;
        System.out.println(line);
        if(HISTORY.size()>=2048)HISTORY.removeFirst();
        HISTORY.add(line);
        if(splash!=null)splash.line(line);
        if(log!=null) try { Files.writeString(log,line+System.lineSeparator(),StandardCharsets.UTF_8,StandardOpenOption.CREATE,StandardOpenOption.APPEND); }
        catch(IOException ignored){}
    }
    public static void premain(String arg,Instrumentation inst) throws Exception {
        String command=System.getProperty("sun.java.command","");
        boolean client=command.equals("net.minecraft.client.main.Main")||command.startsWith("net.minecraft.client.main.Main ");
        if(client&&!Boolean.getBoolean("mc1271.loader.headless")&&!java.awt.GraphicsEnvironment.isHeadless()){
            try{splash=NativeSplash.open();}catch(Throwable ex){System.out.println("[MC1271 Loader "+VERSION+"] Native startup window unavailable: "+ex.getClass().getSimpleName());}
        }
        try{initialize(arg,inst);}
        catch(Exception failure){
            report("FAILED initialization: "+failure.getClass().getSimpleName()+": "+safe(failure.getMessage()));
            if(splash!=null)splash.failure();
            throw failure;
        }
        catch(LinkageError failure){
            report("FAILED initialization: "+failure.getClass().getSimpleName()+": "+safe(failure.getMessage()));
            if(splash!=null)splash.failure();
            throw failure;
        }
    }
    private static String safe(String text){
        if(text==null)return "";
        String s=text.replace('\r',' ').replace('\n',' ');
        return s.length()>240?s.substring(0,240):s;
    }
    private static synchronized void appendVanillaLog(){
        if(loggerScheduled)return;loggerScheduled=true;
        List<String> snapshot=new ArrayList<>(HISTORY);
        Thread thread=new Thread(()->{
            try{
                Class<?> factory=Class.forName("org.slf4j.LoggerFactory");
                Object logger=factory.getMethod("getLogger",String.class).invoke(null,"MC1271Loader");
                Method info=Class.forName("org.slf4j.Logger").getMethod("info",String.class);
                for(String line:snapshot)info.invoke(logger,line);
                info.invoke(logger,"[MC1271 Loader "+VERSION+"] Vanilla logger connected; original log contents preserved.");
            }catch(Throwable ex){report("Vanilla logger unavailable: "+ex.getClass().getSimpleName());}
        },"MC1271-vanilla-logger");
        thread.setDaemon(true);thread.start();
    }
    private static void initialize(String arg,Instrumentation inst)throws Exception {
        if(Runtime.version().feature()!=25)throw new IllegalStateException("Minecraft 26.3 requires Java 25.");
        if(arg==null||arg.isBlank())throw new IllegalArgumentException("Missing mod directory.");
        Path dir=Paths.get(arg).toAbsolutePath().normalize();
        requirePlain(dir);
        if(!Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS))throw new IOException("MC1271 mod directory missing.");
        log=dir.getParent().resolve("mc1271-loader.log");
        requirePlain(log);
        Files.writeString(log,"",StandardCharsets.UTF_8,StandardOpenOption.CREATE,StandardOpenOption.TRUNCATE_EXISTING);
        System.setProperty("mc1271.loader.version",VERSION);
        report("Initialize JVM "+Runtime.version()+" / Minecraft "+MINECRAFT+" / native javaagent (no third-party mod loader)");report("Independent module directory: "+dir.getFileName());if(splash!=null)report("Native Java startup window created");
        List<Mod> mods=discover(dir);
        report("Validated "+mods.size()+" manifest(s)");
        for(Mod m:mods){
            JarFile jar=new JarFile(m.path().toFile(),true);
            ACTIVE.add(jar);
            inst.appendToSystemClassLoaderSearch(jar);
            report("Registered "+m.id()+" "+m.version()+" SHA-256 "+m.sha256());
        }
        inst.addTransformer(new ClassFileTransformer(){
            private boolean main,game;
            @Override public byte[] transform(ClassLoader loader,String name,Class<?> type,ProtectionDomain domain,byte[] code) {
                if(!main&&"net/minecraft/client/main/Main".equals(name)){main=true;report("Mojang client entry class observed");}
                if(!game&&("net/minecraft/client/Minecraft".equals(name)||"net/minecraft/server/dedicated/DedicatedServer".equals(name)||"net/minecraft/server/Main".equals(name))){game=true;report("Minecraft initializing; original game owns its own startup screen");appendVanillaLog();if(splash!=null)splash.handoff();}
                return null;
            }
        },false);
        for(Mod m:mods) {
            Class<?> type=Class.forName(m.entry(),false,ClassLoader.getSystemClassLoader());
            var source=type.getProtectionDomain().getCodeSource();
            if(source==null || !Files.isSameFile(Paths.get(source.getLocation().toURI()),m.path()))
                throw new IllegalStateException("Entrypoint code source mismatch: "+m.id());
            Method method=type.getMethod("initialize",Instrumentation.class);
            if(!Modifier.isStatic(method.getModifiers()) || method.getReturnType()!=void.class || method.getDeclaringClass()!=type)
                throw new IllegalStateException("Invalid entrypoint "+m.id());
            method.invoke(null,inst);
            report("Initialized "+m.id());
        }
        report("Initialization complete; handing control to the original JVM main class");
    }
    private static void requirePlain(Path p) throws IOException {
        for(Path item=p;item!=null;item=item.getParent())
            if(Files.isSymbolicLink(item))throw new IOException("Symbolic link excluded.");
    }
    private static List<Mod> discover(Path dir)throws Exception{
        List<Path> files;
        try(var stream=Files.list(dir)){
            files=stream.filter(p->p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar")).sorted().limit(513).toList();
        }
        if(files.size()>512)throw new IOException("Too many mods.");
        List<Mod> mods=new ArrayList<>();
        Set<String> ids=new HashSet<>(),entries=new HashSet<>();
        report("Scanning "+files.size()+" enabled JAR file(s)");int index=0;
        for(Path p:files){ report("Inspect ["+(++index)+"/"+files.size()+"] "+safe(p.getFileName().toString()));
            requirePlain(p);
            if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)<22||Files.size(p)>512L*1024*1024)
                throw new IOException("Invalid JAR file.");
            try(JarFile jar=new JarFile(p.toFile(),true)){
                if(jar.size()>16384)throw new IOException("JAR entry limit.");
                List<JarEntry> markers=jar.stream().filter(e->e.getName().replace('\\','/').equalsIgnoreCase(MARKER)).toList();
                if(markers.size()!=1||!markers.getFirst().getName().equals(MARKER))throw new IOException("Missing/duplicate MC1271 marker: "+p.getFileName());
                JarEntry e=markers.getFirst();
                if(e.getSize()<2||e.getSize()>16384||e.getCompressedSize()<1||e.getCompressedSize()>16384)throw new IOException("Invalid marker size.");
                byte[] bytes;
                try(InputStream in=jar.getInputStream(e)){bytes=in.readNBytes(16385);}
                if(bytes.length!=e.getSize())throw new IOException("Invalid marker size.");
                Map<String,String> fields=parse(StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString());
                if(!fields.keySet().equals(Set.of("schema","id","name","version","minecraft","engine","backend","backendVersion","entrypoint"))||
                    !fields.get("schema").equals("2")||!fields.get("minecraft").equals(MINECRAFT)||!fields.get("engine").equals("mc1271")||
                    !fields.get("backend").equals("mc1271")||!Set.of("1.0.0","1.1.0").contains(fields.get("backendVersion")))throw new IOException("Incompatible MC1271 manifest: "+p.getFileName());
                String id=fields.get("id"),version=fields.get("version"),entry=fields.get("entrypoint"),name=fields.get("name");
                if(!id.matches("[a-z][a-z0-9_]{1,63}")||!version.matches("[A-Za-z0-9][A-Za-z0-9._+\\-]{0,63}")||name.isBlank()||name.length()>128||
                    name.chars().anyMatch(Character::isISOControl)||!entry.matches("[A-Za-z_$][A-Za-z0-9_$]*(?:\\.[A-Za-z_$][A-Za-z0-9_$]*)+")||
                    !ids.add(id)||!entries.add(entry)||jar.getJarEntry(entry.replace('.','/')+".class")==null)
                    throw new IOException("Invalid or duplicate module identity: "+p.getFileName());
                if(jar.getManifest()!=null && jar.getManifest().getMainAttributes().getValue("Class-Path")!=null)
                    throw new IOException("External JAR classpath not allowed.");
                MessageDigest d=MessageDigest.getInstance("SHA-256");
                try(InputStream in=Files.newInputStream(p)){byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)d.update(buf,0,n);}
                mods.add(new Mod(p,id,version,entry,HexFormat.of().formatHex(d.digest())));
            }
        }
        return mods;
    }
    private static Map<String,String> parse(String text)throws IOException{
        Pattern field=Pattern.compile("\\s*\"([A-Za-z]+)\"\\s*:\\s*(?:\"([^\"\\\\\\x00-\\x1f]*)\"|(2))\\s*");
        int i=0;
        while(i<text.length()&&Character.isWhitespace(text.charAt(i)))i++;
        if(i>=text.length()||text.charAt(i++)!='{')throw new IOException("Invalid JSON object.");
        Map<String,String> map=new HashMap<>();
        while(true){
            Matcher m=field.matcher(text);m.region(i,text.length());
            if(!m.lookingAt())throw new IOException("Invalid or escaped marker field.");
            String key=m.group(1),value=m.group(2)!=null?m.group(2):m.group(3);
            if(key.equals("schema")?m.group(3)==null:m.group(2)==null)throw new IOException("Invalid marker type.");
            if(map.putIfAbsent(key,value)!=null)throw new IOException("Duplicate marker field.");
            i=m.end();
            if(i>=text.length())throw new IOException("Incomplete marker.");
            char next=text.charAt(i++);
            if(next=='}')break;
            if(next!=',')throw new IOException("Missing marker delimiter.");
        }
        if(!text.substring(i).isBlank())throw new IOException("Trailing marker data.");
        return map;
    }
    private Loader(){}
}
