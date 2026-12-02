#requires -Version 5.1
<#
    MedFlow - automatic setup for a new Windows device.

    Installs (without administrator rights):
      - portable Temurin JDK 25 LTS (if Java 25+ is missing)
      - portable Git (if Git is missing)
      - portable MySQL 8.4.11 with hospital_db / hospital
      - a small "docker" compatibility shim if real Docker Desktop is unavailable
      - an ASCII junction (C:\MedFlow) so spring-boot:run works with Cyrillic paths

    Run:  powershell -ExecutionPolicy Bypass -File .\setup.ps1
    Or just double-click setup.cmd
#>
param(
    [string]$ToolsRoot = "$env:USERPROFILE\.medflow-tools",
    [string]$MySqlHome = "$env:USERPROFILE\mysql84",
    [string]$PreferredJunction = "$env:SystemDrive\MedFlow"
)

# 'Continue' is intentional: java -version and Maven write some output to stderr,
# and with 'Stop' PowerShell 5.1 treats that as a terminating error.
$ErrorActionPreference = 'Continue'
$ProgressPreference = 'SilentlyContinue'
$ProjectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
. (Join-Path $ProjectRoot 'medflow-common.ps1')
trap {
    Write-Host ""
    Write-Host "[setup] ERROR: $($_.Exception.Message)" -ForegroundColor Red
    exit 1
}

# Refresh environment: the terminal is usually older than the variables we set.
$env:Path = [Environment]::GetEnvironmentVariable('Path', 'Machine') + ';' +
            [Environment]::GetEnvironmentVariable('Path', 'User')
$userJavaHome = [Environment]::GetEnvironmentVariable('JAVA_HOME', 'User')
if ($userJavaHome) { $env:JAVA_HOME = $userJavaHome }

function Write-Step {
    param([string]$Message)
    Write-Host "[setup] $Message" -ForegroundColor Cyan
}

function Ensure-Dir {
    param([string]$Path)
    if (-not (Test-Path -LiteralPath $Path)) {
        New-Item -ItemType Directory -Path $Path -Force | Out-Null
    }
}

function Download-File {
    param([string]$Url, [string]$Out)
    if ((Test-Path $Out) -and ((Get-Item $Out).Length -gt 1000)) { return }
    Write-Step "Downloading $Url"
    $parent = Split-Path -Parent $Out
    Ensure-Dir $parent
    if (Get-Command curl.exe -ErrorAction SilentlyContinue) {
        & curl.exe -L --fail --retry 3 --silent --show-error --output $Out $Url
    } else {
        Invoke-WebRequest -Uri $Url -OutFile $Out -UseBasicParsing -TimeoutSec 900
    }
    if (-not (Test-Path $Out) -or ((Get-Item $Out).Length -lt 1000)) {
        throw "Download failed: $Url"
    }
}

function Add-UserPath {
    param([string]$Entry)
    $entry = $Entry.TrimEnd('\')
    $userPath = [Environment]::GetEnvironmentVariable('Path', 'User')
    $parts = @($userPath -split ';' | Where-Object { $_ })
    if ($parts -notcontains $entry) {
        $parts += $entry
        [Environment]::SetEnvironmentVariable('Path', ($parts -join ';'), 'User')
    }
    $env:Path = [Environment]::GetEnvironmentVariable('Path', 'Machine') + ';' +
                [Environment]::GetEnvironmentVariable('Path', 'User')
}

function Set-JavaHome {
    param([string]$Path)
    [Environment]::SetEnvironmentVariable('JAVA_HOME', $Path, 'User')
    $env:JAVA_HOME = $Path
    Add-UserPath (Join-Path $Path 'bin')
}

function Get-JavaMajor {
    param([string]$JavaHome)
    if ($JavaHome) {
        $javaExe = Join-Path $JavaHome 'bin\java.exe'
        if (-not (Test-Path $javaExe) -or -not (Test-Path (Join-Path $JavaHome 'bin\javac.exe'))) { return 0 }
    } else {
        $javaCommand = Get-Command java -ErrorAction SilentlyContinue
        if (-not $javaCommand) { return 0 }
        $javaExe = $javaCommand.Source
        if (-not (Test-Path (Join-Path (Split-Path $javaExe -Parent) 'javac.exe'))) { return 0 }
    }
    $versionText = (& $javaExe -version 2>&1 | Out-String)
    if ($versionText -match 'version\s+"?(\d+)') {
        $major = [int]$Matches[1]
        if ($major -eq 1) { return 8 }
        return $major
    }
    return 0
}

Write-Host "MedFlow automatic setup" -ForegroundColor Green
Write-Host "Project: $ProjectRoot"
Write-Host "Tools:   $ToolsRoot"
Write-Host ""

Ensure-Dir $ToolsRoot
Ensure-Dir (Join-Path $ToolsRoot 'bin')

# --- 1. Java 25 ---------------------------------------------------------------
$jdkRoot = Join-Path $ToolsRoot 'jdk'
$javaHome = $env:JAVA_HOME
$javaMajor = Get-JavaMajor $javaHome
if ($javaMajor -lt 25) {
    $pathJava = Get-Command java -ErrorAction SilentlyContinue
    if ($pathJava) {
        $pathJavaHome = Split-Path (Split-Path $pathJava.Source -Parent) -Parent
        if ((Get-JavaMajor $pathJavaHome) -ge 25) {
            $javaHome = $pathJavaHome
            $javaMajor = 25
        }
    }
}
Write-Step "Checking Java (need JDK 25 or newer)"
if ($javaMajor -lt 25) {
    Write-Step "Java 25+ is missing - installing portable Temurin JDK 25"
    Ensure-Dir $jdkRoot
    $existingJdk = Get-ChildItem -Path $jdkRoot -Directory -ErrorAction SilentlyContinue |
        Where-Object { (Get-JavaMajor $_.FullName) -ge 25 } |
        Sort-Object Name -Descending |
        Select-Object -First 1
    if ($existingJdk) {
        $javaHome = $existingJdk.FullName
    } else {
        $jdkZip = Join-Path $ToolsRoot 'jdk25.zip'
        Download-File 'https://api.adoptium.net/v3/binary/latest/25/ga/windows/x64/jdk/hotspot/normal/eclipse' $jdkZip
        $extractDir = Join-Path $ToolsRoot 'jdk-extract'
        Ensure-Dir $extractDir
        Expand-Archive -Path $jdkZip -DestinationPath $extractDir -Force
        $inner = Get-ChildItem -Path $extractDir -Directory |
            Where-Object { (Get-JavaMajor $_.FullName) -ge 25 } |
            Select-Object -First 1
        if (-not $inner) { throw 'JDK archive did not contain a Java 25+ JDK' }
        $javaHome = Join-Path $jdkRoot $inner.Name
        if (-not (Test-Path $javaHome)) { Move-Item -Path $inner.FullName -Destination $javaHome }
        Remove-Item -Path $extractDir -Recurse -Force -ErrorAction SilentlyContinue
    }
    Set-JavaHome $javaHome
    Write-Step "Java installed: $javaHome"
} else {
    Set-JavaHome $javaHome
    Write-Step "Java $javaMajor found, skipping"
}

# --- 2. Git -------------------------------------------------------------------
Write-Step "Checking Git"
if (-not (Get-Command git -ErrorAction SilentlyContinue)) {
    Write-Step "Git is missing - installing portable Git for Windows"
    $gitRoot = Join-Path $ToolsRoot 'git'
    $gitOk = $false
    try {
        $release = Invoke-RestMethod -Uri 'https://api.github.com/repos/git-for-windows/git/releases/latest' -TimeoutSec 30 -UseBasicParsing
        $asset = $release.assets | Where-Object { $_.name -match '^PortableGit-.*-64-bit\.7z\.exe$' } | Select-Object -First 1
        if ($asset) {
            $gitInstaller = Join-Path $ToolsRoot 'portable-git.exe'
            Download-File $asset.browser_download_url $gitInstaller
            Ensure-Dir $gitRoot
            & $gitInstaller -y "-o$gitRoot" | Out-Null
            if (Test-Path (Join-Path $gitRoot 'cmd\git.exe')) { $gitOk = $true }
        }
    } catch {
        Write-Step "Portable Git download failed: $($_.Exception.Message)"
    }
    if (-not $gitOk) {
        $identity = [Security.Principal.WindowsIdentity]::GetCurrent()
        $principal = New-Object Security.Principal.WindowsPrincipal($identity)
        if ($principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
            & winget install --id Git.Git --accept-package-agreements --accept-source-agreements
            $gitOk = $true
        } else {
            throw 'Install Git manually: https://git-scm.com/download/win'
        }
    }
    Add-UserPath (Join-Path $gitRoot 'cmd')
    Add-UserPath (Join-Path $gitRoot 'bin')
    Write-Step "Git installed: $gitRoot"
} else {
    Write-Step "Git found: $((Get-Command git).Source)"
}

# --- 3. Maven wrapper ---------------------------------------------------------
Write-Step "Checking Maven Wrapper (it downloads Maven 3.9.9 on first use)"
Push-Location $ProjectRoot
try {
    & .\mvnw.cmd -v 2>&1 | Select-Object -First 2
} finally {
    Pop-Location
}

# --- 4. MySQL -----------------------------------------------------------------
Write-Step "Checking portable MySQL 8.4"
if (-not (Test-Path (Join-Path $MySqlHome 'bin\mysqld.exe'))) {
    Write-Step "MySQL is missing - installing portable MySQL 8.4.11"
    $mysqlZip = Join-Path $ToolsRoot 'mysql8411.zip'
    Download-File 'https://cdn.mysql.com/Downloads/MySQL-8.4/mysql-8.4.11-winx64.zip' $mysqlZip
    $extractDir = Join-Path $ToolsRoot 'mysql-extract'
    Ensure-Dir $extractDir
    Expand-Archive -Path $mysqlZip -DestinationPath $extractDir -Force
    $inner = Get-ChildItem -Path $extractDir -Directory |
        Where-Object { Test-Path (Join-Path $_.FullName 'bin\mysqld.exe') } |
        Select-Object -First 1
    if (-not $inner) { throw 'MySQL archive did not contain bin\\mysqld.exe' }
    Ensure-Dir $MySqlHome
    Get-ChildItem -Path $inner.FullName -Force | Move-Item -Destination $MySqlHome -Force
    Remove-Item -Path $extractDir -Recurse -Force -ErrorAction SilentlyContinue
}

$mysqlStart = Join-Path $MySqlHome 'mysql-start.ps1'
$mysqlStop = Join-Path $MySqlHome 'mysql-stop.ps1'

# Thin wrappers: all the logic lives in medflow-common.ps1 of the project.
$common = Join-Path $ProjectRoot 'medflow-common.ps1'
$wrapper = @'
#requires -Version 5.1
. '__COMMON__'
try { __CALL__ } catch { Write-Host $_.Exception.Message -ForegroundColor Red; exit 1 }
'@
$call = "Start-MfMySql '" + $MySqlHome.Replace("'", "''") + "' 3306"
Set-Content -Path $mysqlStart -Encoding UTF8 -Value ($wrapper.Replace('__COMMON__', $common.Replace("'", "''")).Replace('__CALL__', $call))
$call = "Stop-MfMySql '" + $MySqlHome.Replace("'", "''") + "'"
Set-Content -Path $mysqlStop -Encoding UTF8 -Value ($wrapper.Replace('__COMMON__', $common.Replace("'", "''")).Replace('__CALL__', $call))

Write-Step "Starting MySQL and creating hospital_db"
Start-MfMySql $MySqlHome 3306

# --- 5. Docker compatibility --------------------------------------------------
Write-Step "Checking Docker"
$dockerInfo = Get-Command docker -ErrorAction SilentlyContinue
$dockerOk = $false
if ($dockerInfo) {
    if ($dockerInfo.Source -like '*\.medflow-tools\*') {
        $dockerOk = $true
    } else {
        try {
            & docker --version 2>&1 | Out-Null
            if ($LASTEXITCODE -eq 0) { $dockerOk = $true }
        } catch { }
    }
}

$dockerMode = 'docker'
if (-not $dockerOk) {
    Write-Step "Real Docker is unavailable - installing compatibility shim for 'docker compose'"
    $shim = @'
@echo off
setlocal
set "REAL_DOCKER="
for %%P in (
  "%ProgramFiles%\Docker\Docker\resources\bin\docker.exe"
  "%ProgramFiles(x86)%\Docker\Docker\resources\bin\docker.exe"
  "%LOCALAPPDATA%\Programs\Docker\Docker\resources\bin\docker.exe"
) do if exist %%P set "REAL_DOCKER=%%~P"
if defined REAL_DOCKER (
  "%REAL_DOCKER%" %*
  exit /b %ERRORLEVEL%
)
if /i "%~1"=="compose" goto COMPOSE
if /i "%~1"=="--version" goto VERSION
if /i "%~1"=="version" goto VERSION
if /i "%~1"=="info" goto INFO
echo [MedFlow] Docker Desktop is not installed. This compatibility shim supports: docker compose up^|down^|ps, docker --version, docker info. 1>&2
exit /b 1

:VERSION
echo Docker version 24.0.0, build medflow-portable
exit /b 0

:INFO
echo Server Version: 24.0.0 (portable MySQL compatibility mode)
echo [MedFlow] Real Docker is not installed; portable MySQL 8.4 is used instead.
exit /b 0

:COMPOSE
if /i "%~2"=="up" goto UP
if /i "%~2"=="down" goto DOWN
if /i "%~2"=="ps" goto PS
echo [MedFlow] Unsupported docker compose command: %~2 1>&2
exit /b 1

:UP
powershell -NoProfile -ExecutionPolicy Bypass -File "__MYSQL_START__"
if errorlevel 1 exit /b 1
echo [MedFlow] Portable MySQL is up: hospital_db on 127.0.0.1:3306.
exit /b 0

:DOWN
powershell -NoProfile -ExecutionPolicy Bypass -File "__MYSQL_STOP__"
if errorlevel 1 exit /b 1
echo [MedFlow] Portable MySQL is stopped.
exit /b 0

:PS
powershell -NoProfile -Command "$c = Get-NetTCPConnection -LocalPort 3306 -State Listen -ErrorAction SilentlyContinue; Write-Host 'NAME                STATUS'; if ($c) { Write-Host 'medflow-mysql       Up (127.0.0.1:3306)' } else { Write-Host 'medflow-mysql       Exited' }"
exit /b 0
'@
    $shim = $shim -replace '__MYSQL_START__', (Join-Path $MySqlHome 'mysql-start.ps1')
    $shim = $shim -replace '__MYSQL_STOP__', (Join-Path $MySqlHome 'mysql-stop.ps1')
    Set-Content -Path (Join-Path $ToolsRoot 'bin\docker.cmd') -Value $shim -Encoding ASCII
    Add-UserPath (Join-Path $ToolsRoot 'bin')
    $dockerMode = 'shim'
} else {
    Write-Step "Real Docker found, leaving it as is"
}

# --- 6. ASCII junction for spring-boot:run ----------------------------------
Write-Step "Preparing ASCII junction for the project path"
$junction = $PreferredJunction
$created = $false
for ($i = 0; $i -lt 10; $i++) {
    if (-not (Test-Path -LiteralPath $junction)) {
        & cmd /c mklink /J "$junction" "$ProjectRoot" | Out-Null
        if ($LASTEXITCODE -ne 0) { throw "Cannot create junction $junction" }
        $created = $true
        break
    }
    $item = Get-Item -LiteralPath $junction -Force
    if ($item.LinkType -eq 'Junction') {
        if (@($item.Target) -contains $ProjectRoot) { break }
        & cmd /c rmdir "$junction" | Out-Null
        & cmd /c mklink /J "$junction" "$ProjectRoot" | Out-Null
        if ($LASTEXITCODE -ne 0) { throw "Cannot recreate junction $junction" }
        $created = $true
        break
    }
    $junction = Join-Path $env:SystemDrive ("MedFlow" + ($i + 2))
}
if ($created) { Write-Step "Junction created: $junction" } else { Write-Step "Junction already points to the project: $junction" }

# --- 7. Marker and summary ---------------------------------------------------
$config = [ordered]@{
    Junction    = $junction
    JavaHome    = $env:JAVA_HOME
    MySqlHome   = $MySqlHome
    ToolsRoot   = $ToolsRoot
    DockerMode  = $dockerMode
    ProjectRoot = $ProjectRoot
    SetupAt     = (Get-Date).ToString('o')
}
$config | ConvertTo-Json | Set-Content -Path (Join-Path $ToolsRoot 'medflow-setup.json') -Encoding UTF8

Write-Host ""
Write-Host "MedFlow setup is complete." -ForegroundColor Green
Write-Host "Open a NEW PowerShell window, then run:" -ForegroundColor Yellow
Write-Host "  start.cmd"
Write-Host ""
Write-Host "Docker mode: $dockerMode"
Write-Host "MySQL:       $MySqlHome (hospital_db / hospital / hospital_pass)"
Write-Host "Junction:    $junction -> $ProjectRoot"
