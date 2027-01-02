# Runs a program and, once it has written the flag file, holds it to a share of the whole computer's processor time
# (a Windows job with a hard limit), as an old computer would have. capped.ps1 <per cent x 100> <flag> <exe> <arguments>
param([uint32]$Rate, [string]$Flag, [string]$Exe, [string]$Arguments)
Add-Type @"
using System; using System.Runtime.InteropServices;
public static class Job {
  [DllImport("kernel32.dll", CharSet=CharSet.Unicode, SetLastError=true)] static extern IntPtr CreateJobObject(IntPtr a, string n);
  [DllImport("kernel32.dll", SetLastError=true)] static extern bool SetInformationJobObject(IntPtr j, int c, ref Cpu i, int l);
  [DllImport("kernel32.dll", SetLastError=true)] static extern bool AssignProcessToJobObject(IntPtr j, IntPtr p);
  [StructLayout(LayoutKind.Sequential)] struct Cpu { public uint Flags; public uint Rate; }
  public static string Cap(IntPtr p, uint rate) {
    IntPtr j = CreateJobObject(IntPtr.Zero, null); Cpu c; c.Flags = 5; c.Rate = rate;
    bool a = SetInformationJobObject(j, 15, ref c, 8); int e1 = Marshal.GetLastWin32Error(); bool b = AssignProcessToJobObject(j, p);
    return "cap " + rate + " set " + a + " (" + e1 + ") assigned " + b + " (" + Marshal.GetLastWin32Error() + ")";
  }
}
"@
Remove-Item $Flag, "$Flag.ok" -ErrorAction SilentlyContinue
$p = Start-Process $Exe -ArgumentList $Arguments -PassThru -NoNewWindow -RedirectStandardOutput "$Flag.out" -RedirectStandardError "$Flag.err"
$h = $p.Handle; $t = Get-Date; $done = $false
while (-not $p.HasExited -and ((Get-Date) - $t).TotalSeconds -lt 170) {
  if (-not $done -and (Test-Path $Flag)) { Write-Output ([Job]::Cap($h, $Rate)); New-Item "$Flag.ok" -ItemType File | Out-Null; $done = $true }
  Start-Sleep -Milliseconds 100
}
if (-not $p.HasExited) { $p.Kill(); Write-Output "STOPPED: too long" }
Get-Content "$Flag.out"; Get-Content "$Flag.err" | Where-Object { $_ -notmatch "JAVA_TOOL_OPTIONS" } | Select-Object -First 5
