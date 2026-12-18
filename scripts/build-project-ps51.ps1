$ErrorActionPreference = 'Stop'
if (Test-Path Variable:\PSNativeCommandUseErrorActionPreference) {
    $PSNativeCommandUseErrorActionPreference = $false
}

$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$javaHome = 'D:\Elvis\JDKs\jdk-21.0.1.12-hotspot'
$mavenHome = 'D:\Elvis\MAVEN\apache-maven-3.9.11'
$nodeHome = 'D:\Elvis\node-v24.8.0-win-x64'
$backendDir = Join-Path $repoRoot 'backend'
$frontendDir = Join-Path $repoRoot 'frontend'
$frontendBrowserDir = Join-Path $frontendDir 'dist\frontend\browser'
$publicDir = Join-Path $backendDir 'src\main\resources\public'
$backendJar = Join-Path $backendDir 'target\identipat-poc-0.0.1-SNAPSHOT.jar'

Write-Host 'IDENTIPAT POC - Compilacion completa (PowerShell 5.1)'
foreach ($file in @("$javaHome\bin\java.exe", "$mavenHome\bin\mvn.cmd", "$nodeHome\npm.cmd",
                    (Join-Path $backendDir 'pom.xml'), (Join-Path $frontendDir 'package-lock.json'))) {
    if (-not (Test-Path -LiteralPath $file -PathType Leaf)) {
        throw "No se encontro el archivo requerido: $file"
    }
}
$env:JAVA_HOME = $javaHome
$env:PATH = "$javaHome\bin;$mavenHome\bin;$nodeHome;$env:PATH"

Write-Host 'Compilando Angular en modo production...'
Push-Location $frontendDir
try {
    if (-not (Test-Path -LiteralPath (Join-Path $frontendDir 'node_modules') -PathType Container)) {
        & "$nodeHome\npm.cmd" ci
        if ($LASTEXITCODE -ne 0) { throw "npm ci fallo con codigo $LASTEXITCODE." }
    }
    & "$nodeHome\npm.cmd" run build -- --configuration production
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
    & "$mavenHome\bin\mvn.cmd" -B clean package
    if ($LASTEXITCODE -ne 0) { throw "Maven clean package fallo con codigo $LASTEXITCODE." }
} finally {
    Pop-Location
}
if (-not (Test-Path -LiteralPath $backendJar -PathType Leaf)) {
    throw 'No se genero el JAR del backend.'
}
Write-Host "Compilacion completada: $backendJar"
Write-Host 'Para iniciar: powershell -NoProfile -File .\scripts\run-backend-dev-ps51.ps1'
