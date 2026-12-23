param([Parameter(Mandatory=$true)][string]$JdkHome)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$work=Join-Path $root ('build\qa-'+[Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Force "$work\plugin\META-INF","$work\main","$work\mods" | Out-Null
Copy-Item "$PSScriptRoot\mc1271.mod.json" "$work\plugin\META-INF"
$javac="$JdkHome\bin\javac.exe";$jar="$JdkHome\bin\jar.exe";$java="$JdkHome\bin\java.exe"
& $javac --release 25 -d "$work\plugin" "$PSScriptRoot\Plugin.java";if($LASTEXITCODE){throw "Plugin compile failed"}
& $javac --release 25 -d "$work\main" "$PSScriptRoot\Fixture.java";if($LASTEXITCODE){throw "Fixture compile failed"}
& $jar cf "$work\mods\fixture.jar" -C "$work\plugin" .;if($LASTEXITCODE){throw "Fixture JAR failed"}
$out=& $java "-javaagent:$root\build\MC1271-Loader.jar=$work\mods" -cp "$work\main" Fixture
if($LASTEXITCODE-ne0 -or $out-notcontains "MODIFIED"){throw "Transformer failed"}
$out
