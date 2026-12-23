param([Parameter(Mandatory)][string]$JdkHome)
$ErrorActionPreference='Stop'
$root=$PSScriptRoot;$build=Join-Path $root 'build';$classes=Join-Path $build 'classes'
New-Item -ItemType Directory -Force $classes|Out-Null
$java="$JdkHome\bin\javac.exe";$jar="$JdkHome\bin\jar.exe"
& $java --release 25 -encoding UTF-8 -d $classes "$root\src\org\mc1271\loader\Loader.java" "$root\src\org\mc1271\loader\NativeSplash.java"
if($LASTEXITCODE-ne0){throw 'Java compilation failed'}
& $jar --create --file "$build\MC1271-Loader.jar" --manifest "$root\MANIFEST.MF" -C $classes .
if($LASTEXITCODE-ne0){throw 'JAR packaging failed'}
Get-FileHash "$build\MC1271-Loader.jar"
