$repoRoot = $PSScriptRoot
$frontendPath = Join-Path $repoRoot "frontend"

Start-Process -FilePath "powershell.exe" `
    -WorkingDirectory $repoRoot `
    -ArgumentList @("-NoExit", "-Command", "mvn spring-boot:run")

Start-Process -FilePath "powershell.exe" `
    -WorkingDirectory $frontendPath `
    -ArgumentList @(
        "-NoExit",
        "-Command",
        "npm install; if (`$LASTEXITCODE -ne 0) { exit `$LASTEXITCODE }; npm run dev"
    )
