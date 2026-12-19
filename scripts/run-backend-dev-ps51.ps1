$ErrorActionPreference = 'Stop'
if (Test-Path Variable:\PSNativeCommandUseErrorActionPreference) {
    $PSNativeCommandUseErrorActionPreference = $false
}

. (Join-Path $PSScriptRoot 'load-env-ps51.ps1')

$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$backendDir = Join-Path $repoRoot 'backend'
$backendJar = Join-Path $backendDir 'target\identipat-poc-0.0.1-SNAPSHOT.jar'
Write-Host 'IDENTIPAT POC - Backend DEV (PowerShell 5.1)'

if (-not (Test-Path -LiteralPath $backendJar -PathType Leaf)) {
    throw 'No se encontro el JAR. Ejecuta primero scripts\build-project-ps51.ps1.'
}
$javaHome = $env:JAVA_HOME
if ([string]::IsNullOrWhiteSpace($javaHome)) {
    throw 'JAVA_HOME no esta configurado en el entorno.'
}
$javaCommand = Join-Path (Join-Path $javaHome 'bin') 'java.exe'
if (-not (Test-Path -LiteralPath $javaCommand -PathType Leaf)) {
    throw "No se encontro Java en JAVA_HOME: $javaCommand"
}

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
Write-Host "Aplicacion completa: http://localhost:$serverPort/"
Write-Host 'Ejecutando JAR compilado con Java 21, sin recompilar...'

Push-Location $backendDir
$backendJob = $null
try {
    $backendJob = Start-Job -ArgumentList $backendDir, $javaCommand, $backendJar -ScriptBlock {
        param($backendDir, $javaCommand, $jarPath)
        Set-Location -LiteralPath $backendDir
        & $javaCommand -jar $jarPath
        if ($LASTEXITCODE -ne 0) { throw "Backend finalizo con codigo $LASTEXITCODE." }
    }
    $applicationUrl = "http://localhost:$serverPort/"
    $healthCheckUrl = "http://127.0.0.1:$serverPort/"
    $deadline = [DateTime]::UtcNow.AddSeconds(120)
    $serverReady = $false
    $browserLaunchAttempted = $false
    while ($backendJob.State -in @('NotStarted', 'Running') -or $backendJob.HasMoreData) {
        Receive-Job -Job $backendJob -ErrorAction Stop
        if (-not $browserLaunchAttempted -and $backendJob.State -eq 'Running') {
            $page = $null
            try {
                $page = Invoke-WebRequest -Uri $healthCheckUrl -UseBasicParsing -TimeoutSec 2
            } catch [System.Net.WebException] {
                if ([DateTime]::UtcNow -ge $deadline) {
                    throw "El backend no respondio en $healthCheckUrl en 120 segundos."
                }
            }
            if ($page -and $page.StatusCode -eq 200 -and $page.Content -match '<app-root>') {
                Write-Host "Backend listo. Abriendo $applicationUrl en el navegador..."
                $serverReady = $true
                $browserLaunchAttempted = $true
                try {
                    Start-Process -FilePath $applicationUrl -ErrorAction Stop
                } catch {
                    Write-Warning "El backend esta listo en $applicationUrl, pero no se pudo abrir el navegador: $($_.Exception.Message)"
                }
            } elseif ([DateTime]::UtcNow -ge $deadline) {
                throw "El backend no sirvio Angular en $applicationUrl en 120 segundos."
            }
        }
        Start-Sleep -Milliseconds 500
    }
    if ($backendJob.State -eq 'Failed') {
        throw "Fallo el proceso del backend: $($backendJob.ChildJobs[0].JobStateInfo.Reason)"
    }
    if (-not $serverReady) { throw 'El backend finalizo antes de servir Angular.' }
} finally {
    if ($backendJob) {
        if ($backendJob.State -in @('NotStarted', 'Running')) { Stop-Job -Job $backendJob }
        Remove-Job -Job $backendJob -Force
    }
    Pop-Location
}
