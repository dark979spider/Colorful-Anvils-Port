param([string]$Branch = "26.4", [string]$Mc = "", [string]$Placeholder = "", [string]$Loader = "",
      [string]$ConfigJson = '{}', [Parameter(Mandatory)][string]$Cases, [string]$Jar = "", [switch]$Yarn)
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
$d = Join-Path $env:TEMP "ca-format"; Remove-Item $d -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory "$d\config" -Force | Out-Null
Set-Content "$d\config\colorfulanvils.json" $ConfigJson
Copy-Item $Cases "$d\cases.txt"

function Edit-Exact([string]$Text, [string]$Old, [string]$New) {
    if (-not $Text.Contains($Old)) { throw "probe-format.ps1: text to replace was not found: $Old" }
    return $Text.Replace($Old, $New)
}

@'
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
public class FormatProbe {
    public static void main(String[] a) throws Exception {
        var loader = Class.forName("net.fabricmc.loader.impl.FabricLoaderImpl");
        Object inst = loader.getField("INSTANCE").get(null);
        var f = loader.getDeclaredField("configDir"); f.setAccessible(true);
        f.set(inst, java.nio.file.Path.of(System.getProperty("cfg")));
        var launcherType = Class.forName("net.fabricmc.loader.impl.launch.FabricLauncher");
        Object stub = java.lang.reflect.Proxy.newProxyInstance(FormatProbe.class.getClassLoader(), new Class<?>[] { launcherType },
            (p, m, args) -> m.getReturnType() == boolean.class ? false : null);
        Class.forName("net.fabricmc.loader.impl.launch.FabricLauncherBase").getMethod("setLauncher", launcherType).invoke(null, stub);
        var tf = Class.forName("me.rogi27.colorfulanvils.TextFormatter");
        var format = tf.getMethod("format", String.class);
        var has = tf.getMethod("hasFormatting", String.class);
        StringBuilder sb = new StringBuilder();
        for (String in : java.nio.file.Files.readAllLines(java.nio.file.Path.of(System.getProperty("cases")))) {
            if (in.isBlank()) continue;
            in = in.replace("{S}", "\u00a7");
            sb.append("INPUT ").append(in).append("\n");
            sb.append("  hasFormatting=").append(has.invoke(null, in)).append("\n");
            for (var mm : tf.getMethods()) if (mm.getName().equals("isBlank")) sb.append("  isBlank=").append(mm.invoke(null, format.invoke(null, in))).append("\n");
            Component c = (Component) format.invoke(null, in);
            sb.append("  shows: \"").append(c.getString()).append("\"\n");
            StringBuilder run = new StringBuilder(); String[] last = { null };
            c.visitUnbounded((net.minecraft.network.chat.FormattedText.StyledContentConsumer<Object>) (style, text) -> {
                if (text.isEmpty()) return java.util.Optional.empty();
                String d = describe(style);
                if (!d.equals(last[0]) && last[0] != null) { sb.append("    [").append(run).append("] ").append(last[0]).append("\n"); run.setLength(0); }
                run.append(text); last[0] = d;
                return java.util.Optional.empty();
            }, Style.EMPTY);
            if (last[0] != null) sb.append("    [").append(run).append("] ").append(last[0]).append("\n");
        }
        java.nio.file.Files.writeString(java.nio.file.Path.of(System.getProperty("out")), sb.toString());
        System.exit(0);
    }
    static String describe(Style s) {
        String col = s.getColor() == null ? "none" : s.getColor().serialize();
        StringBuilder b = new StringBuilder("color=").append(col);
        if (s.isBold()) b.append(" BOLD");
        if (s.isItalic()) b.append(" ITALIC");
        if (s.isUnderlined()) b.append(" UNDERLINE");
        if (s.isStrikethrough()) b.append(" STRIKE");
        if (s.isObfuscated()) b.append(" MAGIC");
        return b.toString();
    }
}
'@ | ForEach-Object {
    if ($Yarn) {
        $t = Edit-Exact $_ 'net.minecraft.network.chat.Component' 'net.minecraft.text.Text'
        $t = Edit-Exact $t 'net.minecraft.network.chat.Style' 'net.minecraft.text.Style'
        $t = Edit-Exact $t 'Component c = (Component)' 'net.minecraft.text.Text c = (net.minecraft.text.Text)'
        $t = Edit-Exact $t 'net.minecraft.network.chat.FormattedText.StyledContentConsumer<Object>' 'net.minecraft.text.StringVisitable.StyledVisitor<Object>'
        $t = Edit-Exact $t 'c.visitUnbounded(' 'c.visit('
        Edit-Exact $t 's.getColor().serialize()' 's.getColor().getName()'
    } elseif ($Mc -like "26.4*") { $_ } else { Edit-Exact $_ 'c.visitUnbounded(' 'c.visit(' }
} | Set-Content "$d\FormatProbe.java"

$cp = New-Object System.Collections.Generic.List[string]
if ($Jar) { $cp.Add((Resolve-Path $Jar).Path) } else { $cp.Add((Get-ChildItem "$root\build\libs" -Filter "colorfulanvils-*.jar" | Where-Object { $_.Name -notmatch "sources" } | Select-Object -First 1).FullName) }
if ($Yarn) {
  $cp[0] = (Get-ChildItem "$root\build\devlibs" -Filter "*-dev.jar" | Where-Object { $_.Name -notmatch "sources" } | Select-Object -First 1).FullName
  $cp.Add((Get-ChildItem "$root\.gradle\loom-cache\minecraftMaven\net\minecraft" -Recurse -Filter "minecraft-merged-*1.21.8*build.1-v2.jar" | Where-Object { $_.Name -notmatch "sources" } | Select-Object -First 1).FullName)
  $cp.Add((Get-ChildItem "$root\.gradle\loom-cache\remapped_mods\net_fabricmc_yarn_1_21_8_1_21_8_build_1_v2\eu\pb4\placeholder-api" -Recurse -Filter "placeholder-api-2.7.2+1.21.8.jar").FullName)
} else {
  $cp.Add("$env:USERPROFILE\.gradle\caches\fabric-loom\$Mc\minecraft-merged.jar")
  $cp.Add((Get-ChildItem "$m2\eu.pb4\placeholder-api\$Placeholder" -Recurse -Filter "*.jar" | Where-Object { $_.Name -notmatch "sources" } | Select-Object -First 1).FullName)
}
$cp.Add((Get-ChildItem "$m2\net.fabricmc\fabric-loader" -Recurse -Filter "fabric-loader-$Loader.jar" | Select-Object -First 1).FullName)
foreach ($g in (Get-ChildItem $m2 -Directory | Where-Object { $_.Name -match "^(io\.netty|com\.google|com\.mojang|it\.unimi|org\.slf4j|org\.apache|org\.jetbrains|org\.jspecify|org\.joml|org\.ow2|commons-|net\.fabricmc$)" })) {
  foreach ($art in (Get-ChildItem $g.FullName -Directory)) {
    if ($art.Name -match "^(placeholder|minecraft-|netty-.*native|fabric-loader|fabric-loom|yarn|intermediary|tiny-remapper|mapping-io|fabric-mixin-compile|access-widener|sponge-mixin|dev-launch)") { continue }
    $vs = Get-ChildItem $art.FullName -Directory; if ($Yarn -and $art.Name -eq "authlib") { $vs = $vs | Where-Object { $_.Name -like "6.*" } }; if ($Yarn -and $art.Name -eq "datafixerupper") { $vs = $vs | Where-Object { $_.Name -like "8.*" } }
    $v = $vs | Sort-Object { try { [version](($_.Name -replace '[^0-9.].*$', '') -replace '\.$', '') } catch { [version]"0.0" } } -Descending | Select-Object -First 1
    if (-not $v) { continue }
    $j = Get-ChildItem $v.FullName -Recurse -Filter "*.jar" | Where-Object { $_.Name -notmatch "sources|javadoc|natives" } | Select-Object -First 1
    if ($j) { $cp.Add($j.FullName) }
  }
}
"testing: $($cp[0])"
$out = "$d\out.txt"
& $java "-Dcfg=$d\config" "-Dcases=$d\cases.txt" "-Dout=$out" -cp ($cp -join ";") "$d\FormatProbe.java" 2>&1 | Select-String "error:|Exception in|Caused by" | Select-Object -First 5
if (Test-Path $out) { Get-Content $out } else { "no output" }
