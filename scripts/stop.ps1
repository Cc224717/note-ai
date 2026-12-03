$ErrorActionPreference = 'Continue'
Set-Location (Split-Path $PSScriptRoot -Parent)

Write-Host '================================'
Write-Host '  NoteAI - Stop'
Write-Host '================================'
Write-Host ''

function Stop-Port([int]$Port) {
  $conns = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue
  if (-not $conns) {
    Write-Host "[Info] Port $Port is free"
    return
  }
  $procIds = $conns | Select-Object -ExpandProperty OwningProcess -Unique
  foreach ($procId in $procIds) {
    try {
      Stop-Process -Id $procId -Force -ErrorAction Stop
      Write-Host "[OK] Stopped PID=$procId (port $Port)"
    } catch {
      Write-Host "[Warn] Failed to stop PID=$procId"
    }
  }
}

Write-Host '[Stop] Closing frontend (5173) and Spring Boot API (8080)...'
Stop-Port 5173
Stop-Port 8080

Get-CimInstance Win32_Process -Filter "Name='cmd.exe'" -ErrorAction SilentlyContinue |
  Where-Object {
    $_.CommandLine -match 'NoteAI Backend' -or
    $_.CommandLine -match 'NoteAI Web' -or
    $_.CommandLine -match 'npm run dev'
  } |
  ForEach-Object {
    try {
      Stop-Process -Id $_.ProcessId -Force -ErrorAction Stop
      Write-Host "[OK] Closed window PID=$($_.ProcessId)"
    } catch {}
  }

Write-Host ''
Write-Host 'Done.'
Write-Host ''
Read-Host 'Press Enter to exit'
