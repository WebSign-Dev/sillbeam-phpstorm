$ErrorActionPreference = 'Stop'
$directory = Join-Path $PWD 'build/ci-tools'
New-Item -ItemType Directory -Force $directory | Out-Null
$source = Join-Path $directory 'PythonProxy.cs'
@'
using System;
using System.Diagnostics;
using System.Reflection;
using System.Text;
class PythonProxy {
    // Windows CRT argument quoting, including embedded quotes and trailing slashes.
    static string Quote(string value) {
        var result = new StringBuilder("\"");
        int slashes = 0;
        foreach (char c in value) {
            if (c == '\\') { slashes++; continue; }
            if (c == '"') { result.Append('\\', slashes * 2 + 1); result.Append(c); }
            else { result.Append('\\', slashes); result.Append(c); }
            slashes = 0;
        }
        result.Append('\\', slashes * 2); result.Append('"'); return result.ToString();
    }
    static int Main(string[] args) {
        string executable = Assembly.GetExecutingAssembly().Location;
        var command = new StringBuilder(Quote(executable.Substring(0, executable.Length - 4)));
        foreach (var arg in args) command.Append(" ").Append(Quote(arg));
        var start = new ProcessStartInfo("python.exe", command.ToString());
        start.UseShellExecute = false;
        using (var child = Process.Start(start)) { child.WaitForExit(); return child.ExitCode; }
    }
}
'@ | Set-Content -Encoding utf8 $source
$compiler = Join-Path $env:WINDIR 'Microsoft.NET/Framework64/v4.0.30319/csc.exe'
& $compiler /nologo /target:exe "/out:$directory/python-proxy.exe" $source
if ($LASTEXITCODE -ne 0) { throw 'Test proxy compilation failed' }
# Fail explicitly when Windows symlink privileges are missing.
$target = Join-Path $directory 'target'
Set-Content $target 'test'
$link = Join-Path $directory 'link'
New-Item -ItemType SymbolicLink -Path $link -Target $target | Out-Null
Remove-Item $link
