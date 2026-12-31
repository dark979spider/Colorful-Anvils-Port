param([Parameter(Mandatory)][string]$Branch)

$ErrorActionPreference = "Stop"
$src = "branches/$Branch"
if (-not (Test-Path $src)) { throw "No branch folder: $src" }

$lockPath = Join-Path $PSScriptRoot ".build-one.lock"
try {
    $lock = [System.IO.File]::Open($lockPath, 'OpenOrCreate', 'ReadWrite', 'None')
} catch {
    throw "Another build-one.ps1 is already running. Wait for it to finish, then build $Branch."
}
try {

Remove-Item "src/main/java/me/rogi27/colorfulanvils/*.java" -Force -ErrorAction SilentlyContinue
Remove-Item "src/main/java/me/rogi27/colorfulanvils/mixin/*.java" -Force -ErrorAction SilentlyContinue
Remove-Item "src/main/resources/fabric.mod.json","src/main/resources/colorfulanvils.mixins.json","src/main/resources/colorfulanvils.accesswidener" -Force -ErrorAction SilentlyContinue
Copy-Item "$src/build.gradle" "build.gradle" -Force
Copy-Item "$src/gradle.properties" "gradle.properties" -Force
if (-not (Test-Path "$src/gradle-wrapper.properties")) { throw "Missing $src/gradle-wrapper.properties" }
Copy-Item "$src/gradle-wrapper.properties" "gradle/wrapper/gradle-wrapper.properties" -Force
Copy-Item "$src/src/main/java/me/rogi27/colorfulanvils/*.java" "src/main/java/me/rogi27/colorfulanvils/" -Force
Copy-Item "$src/src/main/java/me/rogi27/colorfulanvils/mixin/*.java" "src/main/java/me/rogi27/colorfulanvils/mixin/" -Force
Copy-Item "$src/src/main/resources/*" "src/main/resources/" -Force

Remove-Item "build" -Recurse -Force -ErrorAction SilentlyContinue

$version = (Select-String "gradle.properties" -Pattern "^mod_version=(.*)").Matches.Groups[1].Value
$wantRange = (Select-String "$src/src/main/resources/fabric.mod.json" -Pattern '"minecraft": "([^"]*)"').Matches.Groups[1].Value
Write-Host "Building $Branch  version=$version  minecraft=$wantRange" -ForegroundColor Cyan

$ErrorActionPreference = "Continue"
& .\gradlew.bat clean build --no-build-cache --rerun-tasks --console=plain 2>&1 |
    ForEach-Object { "$_" } |
    Where-Object { $_ -notmatch "^WARNING: (A restricted|java.lang.System|Use --enable|Restricted methods)" }
$buildExit = $LASTEXITCODE
$ErrorActionPreference = "Stop"
if ($buildExit -ne 0) { throw "BUILD FAILED for $Branch (exit code $buildExit)" }

$jar = "build/libs/colorfulanvils-$version.jar"
if (-not (Test-Path $jar)) { throw "Expected jar not found: $jar" }
Add-Type -AssemblyName System.IO.Compression.FileSystem
$z = [System.IO.Compression.ZipFile]::OpenRead((Resolve-Path $jar).Path)
$sr = New-Object System.IO.StreamReader(($z.Entries | Where-Object FullName -eq "fabric.mod.json").Open())
$meta = $sr.ReadToEnd() | ConvertFrom-Json
$sr.Close(); $z.Dispose()
if ($meta.version -ne $version) { throw "Jar version is '$($meta.version)', expected '$version'" }
if ($meta.depends.minecraft -ne $wantRange) { throw "Jar minecraft range is '$($meta.depends.minecraft)', expected '$wantRange'" }

Copy-Item $jar "colorfulanvils-$version.jar" -Force
Write-Host "OK  colorfulanvils-$version.jar  version=$($meta.version)  minecraft=$($meta.depends.minecraft)" -ForegroundColor Green
} finally {
    $lock.Dispose()
}
