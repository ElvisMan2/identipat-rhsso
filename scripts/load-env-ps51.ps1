$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$envFile = Join-Path $repoRoot '.env'

if (-not (Test-Path -LiteralPath $envFile -PathType Leaf)) {
    Write-Warning "No se encontro .env en la raiz; se conservaran las variables del proceso."
    return
}

$lineNumber = 0
foreach ($line in Get-Content -LiteralPath $envFile -Encoding UTF8) {
    $lineNumber++
    $trimmedLine = $line.Trim()
    if ([string]::IsNullOrWhiteSpace($trimmedLine) -or $trimmedLine.StartsWith('#')) {
        continue
    }

    if ($trimmedLine -notmatch '^(?:export\s+)?([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*)$') {
        throw "Formato invalido en .env, linea $lineNumber."
    }

    $name = $Matches[1]
    $value = $Matches[2].Trim()
    if ($value.Length -ge 2 -and
        (($value.StartsWith('"') -and $value.EndsWith('"')) -or
            ($value.StartsWith("'") -and $value.EndsWith("'")))) {
        $value = $value.Substring(1, $value.Length - 2)
    } else {
        $value = [regex]::Replace($value, '\s+#.*$', '').TrimEnd()
    }

    Set-Item -Path "Env:$name" -Value $value
}

Write-Host 'Variables de entorno cargadas desde .env.'
