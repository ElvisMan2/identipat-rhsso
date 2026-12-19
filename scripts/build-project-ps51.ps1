$ErrorActionPreference = 'Stop'
if (Test-Path Variable:\PSNativeCommandUseErrorActionPreference) {
    $PSNativeCommandUseErrorActionPreference = $false
}

. (Join-Path $PSScriptRoot 'load-env-ps51.ps1')

$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$backendDir = Join-Path $repoRoot 'backend'
$frontendDir = Join-Path $repoRoot 'frontend'
$frontendBrowserDir = Join-Path $frontendDir 'dist\frontend\browser'
$publicDir = Join-Path $backendDir 'src\main\resources\public'
$backendJar = Join-Path $backendDir 'target\identipat-poc-0.0.1-SNAPSHOT.jar'

Write-Host 'IDENTIPAT POC - Compilacion completa (PowerShell 5.1)'
$javaHome = $env:JAVA_HOME
if ([string]::IsNullOrWhiteSpace($javaHome)) {
    throw 'JAVA_HOME no esta configurado en el entorno.'
}
$javaCommand = Join-Path (Join-Path $javaHome 'bin') 'java.exe'
$mavenCommand = $null
if (-not [string]::IsNullOrWhiteSpace($env:MAVEN_HOME)) {
    $mavenCommand = Join-Path (Join-Path $env:MAVEN_HOME 'bin') 'mvn.cmd'
}
if ([string]::IsNullOrWhiteSpace($mavenCommand) -or
    -not (Test-Path -LiteralPath $mavenCommand -PathType Leaf)) {
    $mavenCommandInfo = Get-Command -Name 'mvn.cmd' -CommandType Application -ErrorAction SilentlyContinue
    if ($mavenCommandInfo) { $mavenCommand = $mavenCommandInfo.Path }
}
$npmCommand = $null
if (-not [string]::IsNullOrWhiteSpace($env:NODE_HOME)) {
    $npmCommand = Join-Path $env:NODE_HOME 'npm.cmd'
}
if ([string]::IsNullOrWhiteSpace($npmCommand) -or
    -not (Test-Path -LiteralPath $npmCommand -PathType Leaf)) {
    $npmCommandInfo = Get-Command -Name 'npm.cmd' -CommandType Application -ErrorAction SilentlyContinue
    if ($npmCommandInfo) { $npmCommand = $npmCommandInfo.Path }
}
if ([string]::IsNullOrWhiteSpace($mavenCommand)) {
    throw 'No se encontro mvn.cmd. Configura MAVEN_HOME o agrega Maven al PATH.'
}
if ([string]::IsNullOrWhiteSpace($npmCommand)) {
    throw 'No se encontro npm.cmd. Configura NODE_HOME o agrega Node.js al PATH.'
}
foreach ($file in @($javaCommand, $mavenCommand, $npmCommand,
                    (Join-Path $backendDir 'pom.xml'), (Join-Path $frontendDir 'package-lock.json'))) {
    if (-not (Test-Path -LiteralPath $file -PathType Leaf)) {
        throw "No se encontro el archivo requerido: $file"
    }
}

Write-Host 'Compilando Angular en modo production...'
Push-Location $frontendDir
try {
    if (-not (Test-Path -LiteralPath (Join-Path $frontendDir 'node_modules') -PathType Container)) {
        & $npmCommand ci
        if ($LASTEXITCODE -ne 0) { throw "npm ci fallo con codigo $LASTEXITCODE." }
    }
    & $npmCommand run build -- --configuration production
    if ($LASTEXITCODE -ne 0) { throw "Build Angular fallo con codigo $LASTEXITCODE." }
} finally {
    Pop-Location
}
if (-not (Test-Path -LiteralPath (Join-Path $frontendBrowserDir 'index.html') -PathType Leaf)) {
    throw 'No se encontro frontend\dist\frontend\browser\index.html.'
}

Write-Host 'Copiando build Angular a backend\src\main\resources\public...'
if (Test-Path -LiteralPath $publicDir -PathType Container) {
    Remove-Item -LiteralPath $publicDir -Recurse -Force
}
New-Item -ItemType Directory -Path $publicDir | Out-Null
Get-ChildItem -LiteralPath $frontendBrowserDir -Force |
    Copy-Item -Destination $publicDir -Recurse -Force

Write-Host 'Compilando, probando y empaquetando backend con Angular incluido...'
Push-Location $backendDir
try {
    & $mavenCommand -B clean package
    if ($LASTEXITCODE -ne 0) { throw "Maven clean package fallo con codigo $LASTEXITCODE." }
} finally {
    Pop-Location
}
if (-not (Test-Path -LiteralPath $backendJar -PathType Leaf)) {
    throw 'No se genero el JAR del backend.'
}
Write-Host "Compilacion completada: $backendJar"
Write-Host 'Para iniciar: powershell -NoProfile -File .\scripts\run-backend-dev-ps51.ps1'
