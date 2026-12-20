@echo off
setlocal
chcp 65001 >nul
pushd "%~dp0" || exit /b 1
title Frost RU - GP-5 - ST-Link V2
echo.
echo   Frost RU  /  GP-5  /  ST-Link V2   ^|   Windows x64
echo   Первый запуск скачает компоненты в папку cache, около 16 МБ.
echo   Для подготовки подключать педаль не нужно.
echo.
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoLogo -NoProfile -NonInteractive -Command ^
  "$ErrorActionPreference='Stop'; $ProgressPreference='SilentlyContinue';" ^
  "if (-not [Environment]::Is64BitOperatingSystem) {throw 'Windows x64 required'};" ^
  "$cfg=(Get-Content -Raw -LiteralPath 'sources.json' -Encoding UTF8 | ConvertFrom-Json).python;" ^
  "$cache=[IO.Directory]::CreateDirectory((Join-Path $PWD 'cache')).FullName;" ^
  "$lock=[IO.File]::Open((Join-Path $cache 'wizard.lock'),'OpenOrCreate','ReadWrite','None');" ^
  "$zip=Join-Path $cache 'python.zip';" ^
  "function Test-PythonArchive { if (![IO.File]::Exists($zip)) {return $false}; $h=[Security.Cryptography.SHA256]::Create();" ^
  "  try {return ([BitConverter]::ToString($h.ComputeHash([IO.File]::ReadAllBytes($zip))).Replace('-','') -eq $cfg.sha256)} finally {$h.Dispose()} };" ^
  "if (!(Test-PythonArchive)) {" ^
  "  Write-Host 'Python 3.12.10 (python.org) ...';" ^
  "  & (Join-Path $env:SystemRoot 'System32\curl.exe') --disable --fail --silent --show-error --location --max-time 120 --proto '=https' --output $zip $cfg.url;" ^
  "  if ($LASTEXITCODE -ne 0) {throw 'Download failed: python.org'} };" ^
  "if (!(Test-PythonArchive)) {throw 'Python ZIP SHA256 mismatch'};" ^
  "$name='run-'+[Guid]::NewGuid().ToString('N'); $tmp=Join-Path $cache $name;" ^
  "Add-Type -AssemblyName System.IO.Compression.FileSystem;" ^
  "try { [IO.Compression.ZipFile]::ExtractToDirectory($zip,$tmp);" ^
  "  & (Join-Path $tmp 'python.exe') -I -B -X utf8 -u (Join-Path $PWD 'wizard.py'); $result=$LASTEXITCODE" ^
  "} finally { $lock.Dispose(); if (Test-Path -LiteralPath $tmp) {" ^
  "  $full=(Resolve-Path -LiteralPath $tmp).ProviderPath;" ^
  "  if ((Split-Path -Parent $full) -eq $cache -and (Split-Path -Leaf $full) -eq $name) {Remove-Item -LiteralPath $full -Recurse -Force -ErrorAction SilentlyContinue} } };" ^
  "exit $result"
set "rc=%errorlevel%"
if not "%rc%"=="0" echo Мастер остановлен. Если компоненты не загрузились, проверьте распаковку ZIP и интернет.
popd
echo.
pause
exit /b %rc%
