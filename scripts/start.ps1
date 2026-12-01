$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot -Parent)

Write-Host '================================'
Write-Host '  NoteAI - Start (Frontend+API)'
Write-Host '================================'
Write-Host ''

if (-not (Get-Command node -ErrorAction SilentlyContinue)) {
  Write-Host '[Error] Node.js not found.'
  Write-Host 'Install LTS from: https://nodejs.org/'
  Write-Host ''
  Read-Host 'Press Enter to exit'
  exit 1
}

if (-not (Test-Path '.\node_modules')) {
  Write-Host '[Info] Installing frontend dependencies...'
  npm install
  if ($LASTEXITCODE -ne 0) {
    Write-Host '[Error] Frontend npm install failed.'
    Read-Host 'Press Enter to exit'
    exit 1
  }
}

if (-not (Test-Path '.\server\node_modules')) {
  Write-Host '[Info] Installing backend dependencies...'
  Push-Location .\server
  npm install
  $code = $LASTEXITCODE
  Pop-Location
  if ($code -ne 0) {
    Write-Host '[Error] Backend npm install failed.'
    Read-Host 'Press Enter to exit'
    exit 1
  }
}

function Test-PortInUse([int]$Port) {
  return [bool](Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue)
}

if (-not (Test-PortInUse 3001)) {
  Write-Host '[Start] API server -> http://localhost:3001'
  Start-Process -FilePath 'cmd.exe' `
    -ArgumentList '/k', 'title NoteAI API && npm run dev' `
    -WorkingDirectory (Join-Path (Get-Location) 'server') `
    -WindowStyle Normal
} else {
  Write-Host '[Info] API already running on 3001'
}

Start-Sleep -Seconds 2

if (-not (Test-PortInUse 5173)) {
  Write-Host '[Start] Frontend -> http://localhost:5173'
  Write-Host '[Info] Demo login: admin/123456  or  alice/123456'
  Write-Host '[Info] To stop: run 一键停止.bat'
  Write-Host ''
  Start-Process -FilePath 'cmd.exe' `
    -ArgumentList '/k', 'title NoteAI Web && npm run dev' `
    -WorkingDirectory (Get-Location).Path `
    -WindowStyle Normal
} else {
  Write-Host '[Info] Frontend already running on 5173'
  Start-Process 'http://localhost:5173'
}

Start-Sleep -Seconds 1
exit 0
