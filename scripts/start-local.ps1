param(
    [Parameter(Mandatory = $true)]
    [ValidateSet('frontend', 'backend', 'ai')]
    [string]$Service
)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$envFile = Join-Path $projectRoot '.env'
if (Test-Path -LiteralPath $envFile) {
    foreach ($line in Get-Content -LiteralPath $envFile) {
        if ($line -match '^\s*(#|$)') { continue }
        if ($line -notmatch '^([A-Za-z_][A-Za-z0-9_]*)=(.*)$') {
            throw 'Invalid .env entry; expected NAME=value.'
        }
        $name = $Matches[1]
        $value = $Matches[2]
        # Existing shell settings take precedence. Values are literal, not evaluated.
        if ($null -eq [Environment]::GetEnvironmentVariable($name, 'Process')) {
            [Environment]::SetEnvironmentVariable($name, $value, 'Process')
        }
    }
}

Push-Location $projectRoot
try {
    switch ($Service) {
        'frontend' {
            Set-Location frontend
            & npm.cmd run dev -- --host localhost --port 5173 --strictPort
        }
        'ai' {
            Set-Location ai-service
            & .\.venv\Scripts\python.exe -m uvicorn app:app --host 127.0.0.1 --port 8000
        }
        'backend' {
            foreach ($name in @('DB_USERNAME', 'DB_PASSWORD', 'JWT_SECRET')) {
                if ([string]::IsNullOrWhiteSpace([Environment]::GetEnvironmentVariable($name, 'Process'))) {
                    throw "$name is required in the root .env or process environment."
                }
            }
            # Validate the prepared schema on startup; never silently migrate user data.
            if (-not $env:SPRING_JPA_HIBERNATE_DDL_AUTO) {
                $env:SPRING_JPA_HIBERNATE_DDL_AUTO = 'validate'
            }
            if (-not $env:SERVER_ADDRESS) { $env:SERVER_ADDRESS = '127.0.0.1' }
            Set-Location tracker/tracker
            & .\mvnw.cmd spring-boot:run
        }
    }
    if ($LASTEXITCODE -ne 0) { throw "$Service exited with code $LASTEXITCODE" }
} finally {
    Pop-Location
}
