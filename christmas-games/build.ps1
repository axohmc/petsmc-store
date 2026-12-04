<#
.SYNOPSIS
  javac fallback build for XmasGames (no Gradle needed).

.DESCRIPTION
  Compiles against the jars of a local Paper 26.2 server (read-only) and writes:
    .\build.ps1                 -> build\libs\XmasGames-<version>.jar   (core + build + every game)
    .\build.ps1 -Game tntrun    -> build\libs\XmasGames-tntrun.jar      (core + build + XmasGames.java + games\tntrun\** only)
  -Game lets each game be built while the other games' code is unfinished: the games that are not in
  the jar are skipped at runtime with a warning ("Game class ... not found, skipped").

.PARAMETER Game
  Game id (folder under src\main\java\net\petsmc\xmas\games\). Omit to build everything.
.PARAMETER Jdk
  JDK 25 home (default: $env:JAVA_HOME if it has bin\javac.exe, else the local JDK 25).
.PARAMETER Libs
  Folder with the Paper server's libraries (default: $env:USERPROFILE\petsmc-teststack\server\libraries).
  Only read from, never changed.
#>
param(
    [string]$Game = "",
    [string]$Jdk = "",
    [string]$Libs = "$env:USERPROFILE\petsmc-teststack\server\libraries"
)

$ErrorActionPreference = "Stop"
$root = $PSScriptRoot
$utf8 = New-Object System.Text.UTF8Encoding($false)

# ---- JDK
if (-not $Jdk) {
    if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\javac.exe"))) { $Jdk = $env:JAVA_HOME }
    else { $Jdk = "$env:USERPROFILE\Edit Lab\PetsMC-Attributes\tools\jdk-25\jdk-25.0.4.1+1" }
}
$javac = Join-Path $Jdk "bin\javac.exe"
$jarExe = Join-Path $Jdk "bin\jar.exe"
if (-not (Test-Path $javac)) { throw "javac not found: $javac (pass -Jdk <JDK 25 home>)" }
if (-not (Test-Path $Libs)) { throw "Paper libraries not found: $Libs (pass -Libs <server>\libraries)" }

# ---- version from build.gradle.kts
$version = "0.1.0"
$gradleFile = Join-Path $root "build.gradle.kts"
if (Test-Path $gradleFile) {
    $m = Select-String -Path $gradleFile -Pattern '^\s*version\s*=\s*"([^"]+)"' | Select-Object -First 1
    if ($m) { $version = $m.Matches[0].Groups[1].Value }
}

# ---- sources
$javaRoot = Join-Path $root "src\main\java"
$pkg = Join-Path $javaRoot "net\petsmc\xmas"
$sources = @()
$sources += Get-Item (Join-Path $pkg "XmasGames.java")
$sources += Get-ChildItem (Join-Path $pkg "core") -Recurse -Filter *.java
$sources += Get-ChildItem (Join-Path $pkg "build") -Recurse -Filter *.java
$gamesDir = Join-Path $pkg "games"
if ($Game) {
    $Game = $Game.ToLowerInvariant()
    $gd = Join-Path $gamesDir $Game
    if (-not (Test-Path $gd)) { throw "No game folder: $gd" }
    $sources += Get-ChildItem $gd -Recurse -Filter *.java
    $tag = $Game
    $outJar = Join-Path $root "build\libs\XmasGames-$Game.jar"
} else {
    if (Test-Path $gamesDir) { $sources += Get-ChildItem $gamesDir -Recurse -Filter *.java }
    $tag = "all"
    $outJar = Join-Path $root "build\libs\XmasGames-$version.jar"
}

# ---- work dirs (one per -Game so parallel builds don't collide)
$work = Join-Path $root "build\ps1-$tag"
$classes = Join-Path $work "classes"
if (Test-Path $work) { Remove-Item -Recurse -Force $work }
New-Item -ItemType Directory -Force $classes | Out-Null
New-Item -ItemType Directory -Force (Join-Path $root "build\libs") | Out-Null

# ---- classpath + argfile (forward slashes, quoted: javac argfiles treat backslash as escape)
$cp = (Get-ChildItem $Libs -Recurse -Filter *.jar | ForEach-Object { $_.FullName.Replace('\', '/') }) -join ';'
$lines = @("-encoding", "UTF-8", "--release", "25", "-Xlint:deprecation", "-Xlint:removal",
    "-proc:none", "-d", ('"' + $classes.Replace('\', '/') + '"'), "-cp", ('"' + $cp + '"'))
foreach ($s in $sources) { $lines += ('"' + $s.FullName.Replace('\', '/') + '"') }
$argfile = Join-Path $work "javac.args"
[System.IO.File]::WriteAllLines($argfile, [string[]]$lines, $utf8)

Write-Host "Compiling $($sources.Count) files ($tag) with $javac"
& $javac "@$argfile"
if ($LASTEXITCODE -ne 0) { throw "javac failed (exit $LASTEXITCODE)" }

# ---- resources (plugin.yml gets the version like Gradle's processResources)
$res = Join-Path $root "src\main\resources"
Get-ChildItem $res -File | ForEach-Object {
    $dest = Join-Path $classes $_.Name
    if ($_.Name -eq "plugin.yml") {
        $text = [System.IO.File]::ReadAllText($_.FullName, $utf8).Replace('${version}', $version)
        [System.IO.File]::WriteAllText($dest, $text, $utf8)
    } else {
        Copy-Item $_.FullName $dest
    }
}

# ---- jar
if (Test-Path $outJar) { Remove-Item -Force $outJar }
& $jarExe --create --file $outJar -C $classes .
if ($LASTEXITCODE -ne 0) { throw "jar failed (exit $LASTEXITCODE)" }
Write-Host "Built $outJar"
