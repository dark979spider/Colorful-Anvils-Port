param([Parameter(Mandatory)][ValidateSet("yarn", "mojang")][string]$Kind, [string]$Branch = "26.4", [string]$Mc = "", [string]$Placeholder = "", [string]$Loader = "")
$props = @{}
foreach ($line in Get-Content (Join-Path $PSScriptRoot "branches/$Branch/gradle.properties")) {
    if ($line -match '^\s*([\w.]+)\s*=\s*(.*)$') { $props[$matches[1]] = $matches[2].Trim() }
}
if (-not $Mc) { $Mc = $props["minecraft_version"] }
if (-not $Placeholder) { $Placeholder = $props["placeholder_api_version"] }
if (-not $Loader) { $Loader = $props["loader_version"] }
$root = $PSScriptRoot
$m2 = "$env:USERPROFILE\.gradle\caches\modules-2\files-2.1"
$java = (Get-ChildItem "C:\Program Files\Java" -Directory | Where-Object { Test-Path "$($_.FullName)\bin\java.exe" } |
    Sort-Object Name -Descending | Select-Object -First 1).FullName + "\bin\java.exe"
$d = Join-Path $env:TEMP "ca-probe"; New-Item -ItemType Directory $d -Force | Out-Null

$sep = if ($Kind -eq "yarn") { ":" } else { " " }
$tags = @(
  "<run_cmd${sep}'/op Steve'>Cmd</run_cmd>", "<click${sep}run_command${sep}'/op Steve'>Click</click>",
  "<url${sep}'https://evil.example'>Url</url>", "<suggest_command${sep}'/op x'>Sug</suggest_command>",
  "<copy${sep}'x'>Copy</copy>", "<insert${sep}'x'>Ins</insert>", "<hover${sep}show_text${sep}'x'>Hov</hover>",
  "<selector${sep}'@a'>", "<nbt${sep}entity${sep}@s${sep}Inventory>", "<score${sep}@s${sep}kills>",
  "<lang${sep}'gui.done'>", "<keybind${sep}key.jump>", "<font${sep}uniform>Font</font>",
  "<rb>Rainbow</rb>", "<gr${sep}red${sep}blue>Grad</gr>", "<shadow${sep}#000000>Sh</shadow>", "<player>",
  "<color${sep}#ff00ff>ColorTag</color>", "<#ff8800>Hex",
  "<red>Red</red>", "<pink>Pink</pink>", "<bold>B</bold>", "<italic>I</italic>")
$javaTags = ($tags | ForEach-Object { '"' + $_.Replace('"', '\"') + '"' }) -join ", "
@"
public class ParserProbe {
    public static void main(String[] a) throws Exception {
        var m = Class.forName("me.rogi27.colorfulanvils.TextFormatter").getDeclaredMethod("buildParser", boolean.class, boolean.class, boolean.class);
        m.setAccessible(true);
        String[] inputs = { $javaTags };
        boolean[][] modes = { {true, true, true}, {false, true, true}, {true, false, true}, {true, true, false} };
        String[] names = { "everything on", "colors OFF", "formats OFF", "hex OFF" };
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < modes.length; k++) {
            Object p = m.invoke(null, modes[k][0], modes[k][1], modes[k][2]);
            var parse = p.getClass().getMethod("parseNode", String.class);
            sb.append("== ").append(names[k]).append(" ==\n");
            for (String in : inputs) {
                String r;
                try { r = String.valueOf(parse.invoke(p, in)); } catch (Throwable e) { r = "ERROR " + e.getCause(); }
                String kind = r.startsWith("LiteralNode") ? "plain text" : (r.startsWith("ERROR") ? r : "STYLED");
                sb.append(String.format("  %-48s %s%n", in, kind));
            }
        }
        java.nio.file.Files.writeString(java.nio.file.Path.of(System.getProperty("out")), sb.toString());
        System.exit(0);
    }
}
"@ | Set-Content "$d\ParserProbe.java"

$cp = New-Object System.Collections.Generic.List[string]
if ($Kind -eq "yarn") {
  $cp.Add((Get-ChildItem "$root\build\devlibs" -Filter "*-dev.jar" | Where-Object { $_.Name -notmatch "sources" } | Select-Object -First 1).FullName)
  $cp.Add((Get-ChildItem "$root\.gradle\loom-cache\minecraftMaven\net\minecraft" -Recurse -Filter "minecraft-merged-*1.21.8*build.1-v2.jar" | Where-Object { $_.Name -notmatch "sources" } | Select-Object -First 1).FullName)
  $cp.Add((Get-ChildItem "$root\.gradle\loom-cache\remapped_mods\net_fabricmc_yarn_1_21_8_1_21_8_build_1_v2\eu\pb4\placeholder-api" -Recurse -Filter "placeholder-api-2.7.2+1.21.8.jar").FullName)
  $cp.Add((Get-ChildItem "$m2\net.fabricmc\fabric-loader" -Recurse -Filter "fabric-loader-0.16.14.jar" | Select-Object -First 1).FullName)
} else {
  $cp.Add((Get-ChildItem "$root\build\libs" -Filter "colorfulanvils-*.jar" | Where-Object { $_.Name -notmatch "sources" } | Select-Object -First 1).FullName)
  $cp.Add("$env:USERPROFILE\.gradle\caches\fabric-loom\$Mc\minecraft-merged.jar")
  $cp.Add((Get-ChildItem "$m2\eu.pb4\placeholder-api\$Placeholder" -Recurse -Filter "*.jar" | Where-Object { $_.Name -notmatch "sources" } | Select-Object -First 1).FullName)
  $cp.Add((Get-ChildItem "$m2\net.fabricmc\fabric-loader" -Recurse -Filter "fabric-loader-$Loader.jar" | Select-Object -First 1).FullName)
}
foreach ($g in (Get-ChildItem $m2 -Directory | Where-Object { $_.Name -match "^(io\.netty|com\.google|com\.mojang|it\.unimi|org\.slf4j|org\.apache|org\.jetbrains|org\.jspecify|org\.joml|org\.ow2|commons-)" })) {
  foreach ($art in (Get-ChildItem $g.FullName -Directory)) {
    if ($art.Name -match "^(placeholder|minecraft-|netty-.*native)") { continue }
    $versions = Get-ChildItem $art.FullName -Directory
    if ($Kind -eq "yarn" -and $art.Name -eq "authlib") { $versions = $versions | Where-Object { $_.Name -like "6.*" } }
    $v = $versions | Sort-Object { try { [version](($_.Name -replace '[^0-9.].*$', '') -replace '\.$', '') } catch { [version]"0.0" } } -Descending | Select-Object -First 1
    if (-not $v) { continue }
    $j = Get-ChildItem $v.FullName -Recurse -Filter "*.jar" | Where-Object { $_.Name -notmatch "sources|javadoc|natives" } | Select-Object -First 1
    if ($j) { $cp.Add($j.FullName) }
  }
}
"testing: $($cp[0])"
$out = "$d\parser-$Kind.txt"; Remove-Item $out -ErrorAction SilentlyContinue
& $java "-Dout=$out" -cp ($cp -join ";") "$d\ParserProbe.java" 2>&1 | Select-String "error:|Exception in" | Select-Object -First 5
if (Test-Path $out) { Get-Content $out } else { "no output" }
