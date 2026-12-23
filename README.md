# MC1271 Loader 1.1.0

A lightweight independent mod loader for Java 25 / Minecraft Java 26.3. It uses standard JVM Instrumentation and a Java Swing native pre-launch window. Not Forge, Fabric, or NeoForge, and not an official Mojang product. The original Minecraft client still controls its own Mojang startup screen.

The loader reads META-INF/mc1271.mod.json, validates ID, version, entrypoint and archive bounds, records SHA-256, loads modules from a dedicated mc1271-mods directory, and invokes public static void initialize(Instrumentation). Existing schema 2 modules declaring backendVersion 1.0.0 continue to work; 1.1.0 is also supported. The game-side logger receives real loader events via SLF4J after the original Mojang entry begins; the loader does not open, replace or truncate vanilla logs/latest.log. It also retains a dedicated mc1271-loader.log in the isolated instance. No account tokens or game command line are logged by the loader.

The standalone branded window appears only for real Minecraft client Main (and is suppressed by -Dmc1271.loader.headless=true or a headless environment), then closes when the game initializes. Dedicated servers do not show a window. Import only trusted Java modules; a manifest or digest alone is not a code sandbox.

## Build
Use Java 25 JDK:
    .\Build-Loader.ps1 -JdkHome 'C:\Path\To\JDK25'

The command creates build/MC1271-Loader.jar. Run tests/TestOwnLoader.ps1 -JdkHome with the same JDK to exercise an actual native ClassFileTransformer using an isolated Java fixture. No Minecraft binary, third-party loader, private key or certificate included.

## Launcher usage
The MC1271 Launcher uses the exact official release URL and SHA-256 from its pinned build, downloads the loader via HTTPS into a verified cache on demand, and refuses absent/corrupt offline files rather than using an unverified earlier JAR.
