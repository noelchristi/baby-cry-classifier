param(
    [Parameter(Mandatory = $true)]
    [string]$ModelPath,

    [string]$ConfigPath = ""
)

$ErrorActionPreference = "Stop"

$projectRoot = Split-Path -Parent $PSScriptRoot
$assetsDir = Join-Path $projectRoot "app\src\main\assets"
$modelDestination = Join-Path $assetsDir "baby_cry_classifier.tflite"
$configDestination = Join-Path $assetsDir "model_config.json"

if (-not (Test-Path -LiteralPath $ModelPath)) {
    throw "Modèle introuvable : $ModelPath"
}

$model = Get-Item -LiteralPath $ModelPath
if ($model.Length -ge 10MB) {
    throw "Le modèle doit faire moins de 10 Mo. Taille actuelle : $([math]::Round($model.Length / 1MB, 2)) Mo."
}

New-Item -ItemType Directory -Force -Path $assetsDir | Out-Null
Copy-Item -LiteralPath $ModelPath -Destination $modelDestination -Force

if ($ConfigPath -ne "") {
    if (-not (Test-Path -LiteralPath $ConfigPath)) {
        throw "Configuration introuvable : $ConfigPath"
    }
    Copy-Item -LiteralPath $ConfigPath -Destination $configDestination -Force
    Write-Host "Configuration calibrée copiée : $ConfigPath"
} else {
    Write-Host "Configuration par défaut conservée. Pour utiliser les seuils calibrés, passez -ConfigPath <model_config.json du bundle>."
}

Write-Host "Modèle copié : $modelDestination"
Write-Host "Taille : $([math]::Round($model.Length / 1MB, 2)) Mo"
Write-Host "Relancez le build Android Studio ou .\gradlew.bat :app:assembleDebug."
