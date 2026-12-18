# Levanta el entorno completo de UrbanPulse: Docker, microservicio externo, Backend y frontend.
# Uso:  $env:AEMET_API_KEY='<clave>'; .\start-env.ps1
$root = Split-Path -Parent $MyInvocation.MyCommand.Path

if (-not $env:AEMET_API_KEY) {
    Write-Host "AVISO: AEMET_API_KEY no definida; la meteorologia no se ingerira." -ForegroundColor Yellow
}

# Docker Desktop debe estar arrancado para los contenedores.
docker ps *> $null
if ($LASTEXITCODE -ne 0) {
    Write-Host "Arrancando Docker Desktop..."
    Start-Process "$env:ProgramFiles\Docker\Docker\Docker Desktop.exe"
    $deadline = (Get-Date).AddSeconds(180)
    do {
        Start-Sleep -Seconds 10
        docker ps *> $null
    } while ($LASTEXITCODE -ne 0 -and (Get-Date) -lt $deadline)
    if ($LASTEXITCODE -ne 0) { throw "Docker no responde. Abre Docker Desktop manualmente." }
}

docker compose up -d

# EMT necesita el almacen de certificados de Windows y AEMET la clave por entorno.
$env:JAVA_TOOL_OPTIONS = "-Djavax.net.ssl.trustStoreType=WINDOWS-ROOT"
Start-Process cmd.exe -ArgumentList '/c', 'mvn -B spring-boot:run > external-data-service.log 2>&1' `
    -WorkingDirectory "$root\external-data-service" -WindowStyle Hidden
Remove-Item Env:JAVA_TOOL_OPTIONS

Start-Process cmd.exe -ArgumentList '/c', 'mvn -B spring-boot:run > Backend.log 2>&1' `
    -WorkingDirectory "$root\Backend" -WindowStyle Hidden
Start-Process cmd.exe -ArgumentList '/c', 'npm run dev > frontend-dev.log 2>&1' `
    -WorkingDirectory "$root\frontend" -WindowStyle Hidden

Write-Host "Servicios lanzados: microservicio :8081, Backend :8080, frontend :5173."
