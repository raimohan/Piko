param([switch]$Installer, [switch]$Test)
$ErrorActionPreference = "Stop"
Push-Location $PSScriptRoot
try {
    dotnet build .\Piko.csproj -c Release
    if ($LASTEXITCODE -ne 0) { throw "Windows app build failed" }
    if ($Test) {
        dotnet run --project .\Tests\PikoChecks.csproj
        if ($LASTEXITCODE -ne 0) { throw "Checks failed" }
    }
    if ($Installer) {
        New-Item -Path .\artifacts -ItemType Directory -Force | Out-Null
        candle.exe -nologo -arch x64 -out .\artifacts\Piko.wixobj .\Installer\Piko.wxs
        if ($LASTEXITCODE -ne 0) { throw "Installer compilation failed" }
        light.exe -nologo -out .\artifacts\Piko-Windows-x64.msi .\artifacts\Piko.wixobj
        if ($LASTEXITCODE -ne 0) { throw "Installer linking failed" }
    }
} finally {
    Pop-Location
}
