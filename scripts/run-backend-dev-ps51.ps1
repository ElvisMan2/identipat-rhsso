$ErrorActionPreference = 'Stop'
if (Test-Path Variable:\PSNativeCommandUseErrorActionPreference) {
    $PSNativeCommandUseErrorActionPreference = $false
}

$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$backendPom = Join-Path $repoRoot 'backend\pom.xml'
Write-Host 'IDENTIPAT POC - Backend DEV (PowerShell 5.1)'

if (-not (Test-Path -LiteralPath $backendPom -PathType Leaf)) {
    throw 'No se encontro backend\pom.xml.'
}
$javaHome = 'D:\Elvis\JDKs\jdk-21.0.1.12-hotspot'
$mavenHome = 'D:\Elvis\MAVEN\apache-maven-3.9.11'
$nodeHome = 'D:\Elvis\node-v24.8.0-win-x64'
$frontendDir = Join-Path $repoRoot 'frontend'
$frontendBrowserDir = Join-Path $frontendDir 'dist\frontend\browser'
$publicDir = Join-Path $repoRoot 'backend\src\main\resources\public'
foreach ($file in @("$javaHome\bin\java.exe", "$mavenHome\bin\mvn.cmd", "$nodeHome\npm.cmd",
                    (Join-Path $frontendDir 'package-lock.json'))) {
    if (-not (Test-Path -LiteralPath $file -PathType Leaf)) {
        throw "No se encontro la herramienta requerida: $file"
    }
}
$env:JAVA_HOME = $javaHome
$env:PATH = "$javaHome\bin;$mavenHome\bin;$nodeHome;$env:PATH"

$serverPort = 8083
if (-not [string]::IsNullOrWhiteSpace($env:SERVER_PORT)) {
    if (-not [int]::TryParse($env:SERVER_PORT.Trim(), [ref]$serverPort) -or
        $serverPort -lt 1 -or $serverPort -gt 65535) {
        throw 'SERVER_PORT debe ser un entero entre 1 y 65535.'
    }
}
$listeners = @(Get-NetTCPConnection -State Listen -ErrorAction Stop |
    Where-Object { $_.LocalPort -eq $serverPort })
if ($listeners.Count -gt 0) {
    $processIds = ($listeners | Select-Object -ExpandProperty OwningProcess -Unique) -join ', '
    throw "Puerto $serverPort ocupado por PID $processIds. Libera el puerto o configura SERVER_PORT; no se detendran procesos ajenos."
}

$env:SPRING_PROFILES_ACTIVE = 'dev'
Write-Host 'Spring profile: dev'
Write-Host 'Base de datos: H2; no se requiere Docker.'
Write-Host "Aplicacion completa: http://localhost:$serverPort"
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
Write-Host 'Limpiando y arrancando Spring Boot con Java 21 y Maven 3.9.11...'

Push-Location (Join-Path $repoRoot 'backend')
$backendJob = $null
try {
    & "$mavenHome\bin\mvn.cmd" -B clean
    if ($LASTEXITCODE -ne 0) { throw "Maven clean fallo con codigo $LASTEXITCODE." }
    $backendJob = Start-Job -ArgumentList (Get-Location).Path, "$mavenHome\bin\mvn.cmd" -ScriptBlock {
        param($backendDir, $mavenCommand)
        Set-Location -LiteralPath $backendDir
        & $mavenCommand -B spring-boot:run
        if ($LASTEXITCODE -ne 0) { throw "Backend finalizo con codigo $LASTEXITCODE." }
    }
    $applicationUrl = "http://localhost:$serverPort"
    $deadline = [DateTime]::UtcNow.AddSeconds(120)
    $browserOpened = $false
    while ($backendJob.State -in @('NotStarted', 'Running') -or $backendJob.HasMoreData) {
        Receive-Job -Job $backendJob -ErrorAction Stop
        if (-not $browserOpened -and $backendJob.State -eq 'Running') {
            $page = $null
            try {
                $page = Invoke-WebRequest -Uri $applicationUrl -UseBasicParsing -TimeoutSec 2
            } catch [System.Net.WebException] {
                if ([DateTime]::UtcNow -ge $deadline) {
                    throw "El backend no respondio en $applicationUrl en 120 segundos."
                }
            }
            if ($page -and $page.StatusCode -eq 200 -and $page.Content -match '<app-root>') {
                Write-Host "Backend listo. Abriendo $applicationUrl en el navegador..."
                Start-Process -FilePath $applicationUrl
                $browserOpened = $true
            } elseif ([DateTime]::UtcNow -ge $deadline) {
                throw "El backend no sirvio Angular en $applicationUrl en 120 segundos."
            }
        }
        Start-Sleep -Milliseconds 500
    }
    if ($backendJob.State -eq 'Failed') {
        throw "Fallo el proceso del backend: $($backendJob.ChildJobs[0].JobStateInfo.Reason)"
    }
    if (-not $browserOpened) { throw 'El backend finalizo antes de servir Angular.' }
} finally {
    if ($backendJob) {
        if ($backendJob.State -in @('NotStarted', 'Running')) { Stop-Job -Job $backendJob }
        Remove-Job -Job $backendJob -Force
    }
    Pop-Location
}
