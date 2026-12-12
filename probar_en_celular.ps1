#Requires -Version 5.1
<#
    probar_en_celular.ps1
    Prueba de humo de UltraRawFilmPro sobre un telefono real conectado por USB.

    1) Instala app-debug.apk
    2) Concede permisos de camara y almacenamiento (pm grant + appops)
    3) Abre la app y toma capturas de la vista principal y del menu de Opciones
    4) Simula un disparo y verifica que se haya creado un .dng real

    Uso:
        .\probar_en_celular.ps1
        .\probar_en_celular.ps1 -Serial R58M123ABC
        .\probar_en_celular.ps1 -SkipInstall -ShotTimeoutSec 40

    Requisitos: adb en PATH (o Android SDK autodetectado) y depuracion USB activa.
#>
[CmdletBinding()]
param(
    [string]$Serial = "",
    [string]$Package = "com.ultraraw.filmpro",
    [string]$Activity = ".MainActivity",
    [string]$ApkPath = "",
    [string]$OutDir = "",
    [int]$ShotTimeoutSec = 25,
    [switch]$SkipInstall,
    [switch]$SkipBuild
)

$ErrorActionPreference = 'Stop'

# ----------------------------------------------------------------------------
# Constantes / rutas
# ----------------------------------------------------------------------------
$script:Root = if ($PSScriptRoot) { $PSScriptRoot } else { (Get-Location).Path }
if ([string]::IsNullOrWhiteSpace($OutDir))    { $OutDir = Join-Path $Root 'capturas_test' }
if ([string]::IsNullOrWhiteSpace($ApkPath))   { $ApkPath = Join-Path $Root 'app\build\outputs\apk\debug\app-debug.apk' }
$OutDir = [System.IO.Path]::GetFullPath($OutDir)

# El codigo de la app escribe los DNG en DCIM/UltraRawFilmPro (RawDngSaver.kt)
# y los JPEG revelados en Pictures/UltraRawFilmPro (DarkroomDeveloper.kt).
# Se revisan las dos rutas porque la peticion menciona Pictures.
$DngDirs = @(
    '/sdcard/DCIM/UltraRawFilmPro',
    '/sdcard/Pictures/UltraRawFilmPro'
)
$PicturesDir = '/sdcard/Pictures/UltraRawFilmPro'

$script:Report = New-Object System.Collections.ArrayList
$script:Failures = New-Object System.Collections.ArrayList
$script:AdbExe = $null
$script:AdbPrefix = @()
$script:ScreenSize = $null

# ----------------------------------------------------------------------------
# Salida por consola
# ----------------------------------------------------------------------------
function Write-Step { param([string]$Text) Write-Host "`n=== $Text ===" -ForegroundColor Cyan }
function Write-Ok   { param([string]$Text) Write-Host "  [OK]   $Text" -ForegroundColor Green;  [void]$script:Report.Add("OK    $Text") }
function Write-Warn { param([string]$Text) Write-Host "  [AVISO] $Text" -ForegroundColor Yellow; [void]$script:Report.Add("AVISO $Text") }
function Write-Bad  { param([string]$Text) Write-Host "  [FALLO] $Text" -ForegroundColor Red;   [void]$script:Report.Add("FALLO $Text"); [void]$script:Failures.Add($Text) }
function Write-Info { param([string]$Text) Write-Host "  $Text" -ForegroundColor Gray; [void]$script:Report.Add("      $Text") }

# ----------------------------------------------------------------------------
# adb
# ----------------------------------------------------------------------------
function Resolve-Adb {
    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }

    $candidates = New-Object System.Collections.ArrayList
    if ($env:ANDROID_HOME)     { [void]$candidates.Add((Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe')) }
    if ($env:ANDROID_SDK_ROOT) { [void]$candidates.Add((Join-Path $env:ANDROID_SDK_ROOT 'platform-tools\adb.exe')) }
    if ($env:LOCALAPPDATA)     { [void]$candidates.Add((Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe')) }
    if ($env:USERPROFILE)      { [void]$candidates.Add((Join-Path $env:USERPROFILE 'AppData\Local\Android\Sdk\platform-tools\adb.exe')) }

    foreach ($c in $candidates) { if (Test-Path -LiteralPath $c) { return $c } }
    return $null
}

function Invoke-Adb {
    param(
        [Parameter(Mandatory = $true)][string[]]$Arguments,
        [switch]$AllowFail,
        [int]$Retries = 2
    )
    $prefix = $script:AdbPrefix
    # adb escribe progreso en stderr (p.ej. "1 file pulled"); con Stop global eso se
    # convierte en error terminante, asi que se relaja solo dentro de esta funcion.
    $previousEap = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    $code = 0
    $text = ''
    try {
        for ($attempt = 0; $attempt -le $Retries; $attempt++) {
            $out = & $script:AdbExe @prefix @Arguments 2>&1 | ForEach-Object { "$_" }
            $code = $LASTEXITCODE
            $text = ($out -join "`n").Trim()
            if ($code -eq 0) { break }

            # El daemon de adb puede caerse o quedar 'offline' a mitad de la prueba:
            # se reinicia el servidor y se reintenta el mismo comando.
            $transient = $text -match 'cannot connect to daemon|daemon not running|daemon still not running|device offline|device .*not found|protocol fault|connection reset|error: closed'
            if ($transient -and $attempt -lt $Retries) {
                & $script:AdbExe start-server 2>&1 | Out-Null
                Start-Sleep -Seconds 2
                continue
            }
            break
        }
    } finally {
        $ErrorActionPreference = $previousEap
    }
    if ($code -ne 0 -and -not $AllowFail) {
        throw "adb $($Arguments -join ' ') fallo (exit $code): $text"
    }
    return $text
}

function Tap-At {
    param([int]$X, [int]$Y, [string]$Label = '')
    if ($script:ScreenSize) {
        if ($X -lt 0) { Write-Warn "tap fuera de pantalla (x=$X); se ajusta a 0"; $X = 0 }
        if ($Y -lt 0) { Write-Warn "tap fuera de pantalla (y=$Y); se ajusta a 0"; $Y = 0 }
        if ($X -gt $script:ScreenSize.Width)  { $X = $script:ScreenSize.Width - 1 }
        if ($Y -gt $script:ScreenSize.Height) { $Y = $script:ScreenSize.Height - 1 }
    }
    Invoke-Adb -Arguments @('shell', 'input', 'tap', "$X", "$Y") -AllowFail | Out-Null
    if ($Label) { Write-Info "tap $Label en ($X,$Y)" } else { Write-Info "tap en ($X,$Y)" }
}

# ----------------------------------------------------------------------------
# Pantalla / UI
# ----------------------------------------------------------------------------
function Get-ScreenInfo {
    $sizeOut    = Invoke-Adb -Arguments @('shell', 'wm', 'size') -AllowFail
    $densityOut = Invoke-Adb -Arguments @('shell', 'wm', 'density') -AllowFail

    $w = 0; $h = 0
    $ms = [regex]::Matches($sizeOut, '(\d+)\s*x\s*(\d+)')
    if ($ms.Count -gt 0) {
        $last = $ms[$ms.Count - 1]
        $w = [int]$last.Groups[1].Value
        $h = [int]$last.Groups[2].Value
    }
    # wm density informa dpi (p.ej. 560); el factor dp->px es dpi/160.
    $dpi = 0.0
    $md = [regex]::Matches($densityOut, '(\d+)')
    if ($md.Count -gt 0) { $dpi = [double]$md[$md.Count - 1].Groups[1].Value }
    if ($dpi -le 0) { $dpi = 420 }

    $scale = $dpi / 160.0
    if ($scale -le 0) { $scale = 2.625 }

    return [pscustomobject]@{ Width = $w; Height = $h; Dpi = $dpi; Density = $scale }
}

function Get-UiNodes {
    $remote = '/data/local/tmp/urfp_ui.xml'
    $local  = Join-Path $env:TEMP 'urfp_ui.xml'

    for ($attempt = 1; $attempt -le 4; $attempt++) {
        $doc = $null
        if (Test-Path -LiteralPath $local) { Remove-Item -LiteralPath $local -Force -ErrorAction SilentlyContinue }
        Invoke-Adb -Arguments @('shell', 'uiautomator', 'dump', $remote) -AllowFail | Out-Null
        Invoke-Adb -Arguments @('pull', $remote, $local) -AllowFail | Out-Null
        if (Test-Path -LiteralPath $local) {
            try {
                [xml]$doc = Get-Content -LiteralPath $local -Raw
                break
            } catch {
                $doc = $null
            }
        }
        Start-Sleep -Milliseconds 800
    }
    if ($null -eq $doc) { return @() }

    $nodes = New-Object System.Collections.ArrayList
    foreach ($n in $doc.SelectNodes('//node')) {
        $b = $n.bounds
        if (-not $b) { continue }
        $m = [regex]::Matches($b, '\d+')
        if ($m.Count -lt 4) { continue }
        $x1 = [int]$m[0].Value; $y1 = [int]$m[1].Value
        $x2 = [int]$m[2].Value; $y2 = [int]$m[3].Value
        if ($x2 -le $x1 -or $y2 -le $y1) { continue }

        [void]$nodes.Add([pscustomobject]@{
            Text      = [string]$n.text
            Desc      = [string]$n.'content-desc'
            Class     = [string]$n.class
            Clickable = ([string]$n.clickable -eq 'true')
            X1 = $x1; Y1 = $y1; X2 = $x2; Y2 = $y2
            W  = ($x2 - $x1); H = ($y2 - $y1)
            CX = [int](($x1 + $x2) / 2)
            CY = [int](($y1 + $y2) / 2)
        })
    }
    return $nodes
}

function Test-UiHasText {
    param($Nodes, [string]$Pattern)
    return [bool]($Nodes | Where-Object { $_.Text -match $Pattern })
}

function Find-OptionsButton {
    param($Nodes, $Screen)
    $d = $Screen.Density
    return ($Nodes | Where-Object {
        $_.Clickable -and
        $_.W -ge (30 * $d) -and $_.W -le (52 * $d) -and
        $_.H -ge (30 * $d) -and $_.H -le (52 * $d) -and
        $_.CY -lt ($Screen.Height * 0.22) -and
        $_.CX -gt ($Screen.Width * 0.70)
    } | Sort-Object -Property CX -Descending | Select-Object -First 1)
}

function Find-ShutterButton {
    param($Nodes, $Screen)
    $d = $Screen.Density
    return ($Nodes | Where-Object {
        $_.Clickable -and
        $_.W -ge (66 * $d) -and $_.W -le (96 * $d) -and
        $_.H -ge (66 * $d) -and $_.H -le (96 * $d) -and
        [math]::Abs($_.W - $_.H) -le (12 * $d) -and
        $_.CY -gt ($Screen.Height * 0.62) -and
        [math]::Abs($_.CX - ($Screen.Width / 2)) -lt ($Screen.Width * 0.14)
    } | Sort-Object -Property { [math]::Abs($_.W - $_.H) } | Select-Object -First 1)
}

function Save-Screenshot {
    param([string]$Name)
    $fileName = if ($Name -match '\.png$') { $Name } else { "$Name.png" }
    $local    = Join-Path $OutDir $fileName
    $remote   = "/data/local/tmp/urfp_shot.png"

    Invoke-Adb -Arguments @('shell', 'screencap', '-p', $remote) -AllowFail | Out-Null
    $pull = Invoke-Adb -Arguments @('pull', $remote, $local) -AllowFail
    Invoke-Adb -Arguments @('shell', 'rm', '-f', $remote) -AllowFail | Out-Null

    if ((Test-Path -LiteralPath $local) -and ((Get-Item -LiteralPath $local).Length -gt 1024)) {
        $kb = [math]::Round((Get-Item -LiteralPath $local).Length / 1KB, 0)
        Write-Ok "Captura guardada: $local ($kb KB)"
        return $local
    }
    Write-Bad "No se pudo guardar la captura '$fileName' ($pull)"
    return $null
}

# ----------------------------------------------------------------------------
# Instalacion / permisos
# ----------------------------------------------------------------------------
function Install-Apk {
    param([string]$Path)

    if (-not (Test-Path -LiteralPath $Path)) {
        if ($SkipBuild) { Write-Bad "No existe el APK: $Path"; return $false }
        $gradlew = Join-Path $Root 'gradlew.bat'
        if (-not (Test-Path -LiteralPath $gradlew)) { Write-Bad "No existe el APK ni gradlew.bat para compilar"; return $false }
        Write-Warn "APK no encontrado. Compilando app-debug.apk con Gradle..."
        Push-Location $Root
        try {
            & cmd /c "`"$gradlew`" :app:assembleDebug --console=plain"
            if ($LASTEXITCODE -ne 0) { Write-Bad "Gradle fallo (exit $LASTEXITCODE)"; return $false }
        } finally {
            Pop-Location
        }
        if (-not (Test-Path -LiteralPath $Path)) { Write-Bad "Gradle termino sin producir el APK"; return $false }
    }

    $apkSize = [math]::Round((Get-Item -LiteralPath $Path).Length / 1MB, 1)
    Write-Info "APK: $Path ($apkSize MB)"

    Write-Info "adb install -r -t (conservando datos)..."
    $r = Invoke-Adb -Arguments @('install', '-r', '-t', $Path) -AllowFail
    Write-Info $r

    if ($r -match 'Success') { Write-Ok "APK instalado en el dispositivo"; return $true }

    if ($r -match 'INSTALL_FAILED_UPDATE_INCOMPATIBLE|signatures do not match|INSTALL_FAILED_ALREADY_EXISTS|INSTALL_PARSE_FAILED_INCONSISTENT_CERTIFICATES') {
        Write-Warn "La version instalada tiene otra firma. Desinstalando y reinstalando (se pierden datos de la app)..."
        Invoke-Adb -Arguments @('uninstall', $Package) -AllowFail | Out-Null
        $r = Invoke-Adb -Arguments @('install', '-t', $Path) -AllowFail
        Write-Info $r
        if ($r -match 'Success') { Write-Ok "APK instalado tras reinstalacion limpia"; return $true }
    }

    if ($r -match 'INSTALL_FAILED_INSUFFICIENT_STORAGE') {
        Write-Bad "Sin espacio en el dispositivo para instalar el APK"
    } elseif ($r -match 'INSTALL_FAILED_VERSION_DOWNGRADE') {
        Write-Bad "Version instalada mas nueva: usa -SkipInstall o desinstala $Package a mano"
    } else {
        Write-Bad "adb install fallo: $r"
    }
    return $false
}

function Grant-AppPermission {
    param([string]$Permission)
    $r = Invoke-Adb -Arguments @('shell', 'pm', 'grant', $Package, $Permission) -AllowFail
    $r = "$r".Trim()
    if ([string]::IsNullOrWhiteSpace($r)) {
        Write-Ok "pm grant $Permission (comando aceptado)"
        return $true
    }
    Write-Warn "pm grant $Permission no aplicable: $r"
    return $false
}

function Set-AppOp {
    param([string]$Name, [string]$Mode = 'allow')
    $r = Invoke-Adb -Arguments @('shell', 'cmd', 'appops', 'set', $Package, $Name, $Mode) -AllowFail
    $r = "$r".Trim()
    if ([string]::IsNullOrWhiteSpace($r) -or $r -notmatch 'Error|Exception') {
        Write-Ok "appops $Name = $Mode"
        return $true
    }
    Write-Warn "appops $Name no aplicable: $r"
    return $false
}

function Get-GrantedPermissions {
    $dump = Invoke-Adb -Arguments @('shell', 'dumpsys', 'package', $Package) -AllowFail
    $result = @{}
    foreach ($line in ($dump -split "`r?`n")) {
        $m = [regex]::Match($line.Trim(), '^(android\.permission\.[A-Z_]+):\s+granted=(\w+)')
        if ($m.Success) { $result[$m.Groups[1].Value] = $m.Groups[2].Value }
    }
    return $result
}

# ----------------------------------------------------------------------------
# Verificacion de DNG
# ----------------------------------------------------------------------------
function Get-RemoteDngFiles {
    param([string]$DevicePath)
    $out = Invoke-Adb -Arguments @('shell', 'ls', $DevicePath) -AllowFail
    if (-not $out) { return @() }
    if ($out -match 'No such file|Permission denied|Not a directory') { return @() }
    return @($out -split "`r?`n" | ForEach-Object { $_.Trim() } | Where-Object { $_ -match '\.dng$' })
}

function Get-AllRemoteDngFiles {
    $all = New-Object System.Collections.ArrayList
    foreach ($dir in $DngDirs) {
        foreach ($f in (Get-RemoteDngFiles -DevicePath $dir)) {
            [void]$all.Add("$dir/$f")
        }
    }
    return @($all)
}

function Get-FileHeaderBytes {
    param([string]$LocalPath, [int]$Count = 4)
    $fs = [System.IO.File]::OpenRead($LocalPath)
    try {
        $buf = New-Object byte[] $Count
        $read = $fs.Read($buf, 0, $Count)
        if ($read -lt $Count) { return @() }
        return $buf
    } finally {
        $fs.Close()
    }
}

function Test-TiffHeader {
    param([string]$LocalPath)
    $buf = Get-FileHeaderBytes -LocalPath $LocalPath -Count 4
    if ($buf.Count -lt 4) { return $false }
    return ($buf[0] -eq 0x49 -and $buf[1] -eq 0x49 -and $buf[2] -eq 0x2A -and $buf[3] -eq 0x00)
}

function Save-Logcat {
    $path = Join-Path $OutDir 'logcat.txt'
    $log = Invoke-Adb -Arguments @('logcat', '-d', '-t', '600') -AllowFail
    $lines = @($log -split "`r?`n" | Where-Object { $_ -match 'filmpro|FilmPro|CameraController|RawDng|DngCreator|AndroidRuntime|Camera2' })
    if ($lines.Count -eq 0) { $lines = @('(sin lineas relevantes en logcat)') }
    ($lines -join "`r`n") | Out-File -LiteralPath $path -Encoding UTF8
    Write-Info "Logcat relevante: $path"
}

function Test-AppForeground {
    $dump = Invoke-Adb -Arguments @('shell', 'dumpsys', 'activity', 'activities') -AllowFail
    return ($dump -match "topResumedActivity=.*$([regex]::Escape($Package))/")
}

function Start-AppAndWait {
    param([switch]$Quiet)
    Invoke-Adb -Arguments @('shell', 'am', 'force-stop', $Package) -AllowFail | Out-Null
    Start-Sleep -Milliseconds 600
    $out = Invoke-Adb -Arguments @('shell', 'am', 'start', '-W', '-n', "$Package/$Activity") -AllowFail
    if (-not $Quiet -and $out) { Write-Info $out }
    for ($i = 1; $i -le 12; $i++) {
        Start-Sleep -Seconds 1
        if (Test-UiHasText -Nodes (Get-UiNodes) -Pattern '^RAW$') { return $true }
    }
    return (Test-AppForeground)
}

function Ensure-AppForeground {
    if (Test-AppForeground) { return $true }
    Write-Warn "La app no esta en primer plano; se relanza."
    return (Start-AppAndWait -Quiet)
}

# ----------------------------------------------------------------------------
# 0. Preparacion
# ----------------------------------------------------------------------------
Write-Host "UltraRaw Film Pro - prueba en telefono real" -ForegroundColor White
Write-Host "Paquete: $Package   |   Salida: $OutDir" -ForegroundColor DarkGray

Write-Step "0/5  Preparando entorno"

$script:AdbExe = Resolve-Adb
if (-not $script:AdbExe) {
    Write-Bad "No se encontro adb. Instala platform-tools y agrega adb al PATH (o define ANDROID_HOME)."
    exit 1
}
Write-Ok "adb: $script:AdbExe"

if (-not (Test-Path -LiteralPath $OutDir)) {
    New-Item -ItemType Directory -Path $OutDir -Force | Out-Null
    Write-Ok "Carpeta de capturas creada: $OutDir"
} else {
    Write-Ok "Carpeta de capturas: $OutDir"
}

# Arranca el servidor y elige dispositivo
$devicesRaw = Invoke-Adb -Arguments @('start-server') -AllowFail
$devicesRaw = Invoke-Adb -Arguments @('devices') -AllowFail
$online = @()
foreach ($line in ($devicesRaw -split "`r?`n")) {
    if ($line -match '^\s*(\S+)\s+device\s*$') { $online += $Matches[1] }
}
$unauthorized = @()
foreach ($line in ($devicesRaw -split "`r?`n")) {
    if ($line -match '^\s*(\S+)\s+unauthorized\s*$') { $unauthorized += $Matches[1] }
}

if ($online.Count -eq 0) {
    if ($unauthorized.Count -gt 0) {
        Write-Bad "El telefono esta conectado pero sin autorizar. Acepta el dialogo 'Permitir depuracion USB' en la pantalla."
    } else {
        Write-Bad "No hay dispositivos conectados. Conecta el telefono por USB y activa Depuracion USB."
    }
    exit 1
}

if ([string]::IsNullOrWhiteSpace($Serial)) {
    if ($online.Count -gt 1) {
        Write-Bad "Hay varios dispositivos ($($online -join ', ')). Indica uno con -Serial."
        exit 1
    }
    $Serial = $online[0]
    Write-Ok "Dispositivo: $Serial"
} else {
    if ($online -notcontains $Serial) {
        Write-Bad "El serial '$Serial' no esta conectado. Disponibles: $($online -join ', ')"
        exit 1
    }
    Write-Ok "Dispositivo: $Serial"
}
$script:AdbPrefix = @('-s', $Serial)

$sdk = (Invoke-Adb -Arguments @('shell', 'getprop', 'ro.build.version.sdk') -AllowFail).Trim()
$model = (Invoke-Adb -Arguments @('shell', 'getprop', 'ro.product.model') -AllowFail).Trim()
$release = (Invoke-Adb -Arguments @('shell', 'getprop', 'ro.build.version.release') -AllowFail).Trim()
Write-Info "Modelo: $model | Android $release (API $sdk)"

$screen = Get-ScreenInfo
if ($screen.Width -le 0 -or $screen.Height -le 0) {
    Write-Bad "No se pudo leer el tamano de pantalla (wm size)."
    exit 1
}
$script:ScreenSize = $screen
Write-Info "Pantalla: $($screen.Width)x$($screen.Height) px | $($screen.Dpi) dpi | factor dp x$([math]::Round($screen.Density, 2))"

# Pantalla encendida, desbloqueada y sin apagarse durante la prueba
Invoke-Adb -Arguments @('shell', 'input', 'keyevent', 'KEYCODE_WAKEUP') -AllowFail | Out-Null
Invoke-Adb -Arguments @('shell', 'wm', 'dismiss-keyguard') -AllowFail | Out-Null
Invoke-Adb -Arguments @('shell', 'svc', 'power', 'stayon', 'true') -AllowFail | Out-Null
Start-Sleep -Milliseconds 800

# ----------------------------------------------------------------------------
# 1. Instalacion
# ----------------------------------------------------------------------------
Write-Step "1/5  Instalando app-debug.apk"
if ($SkipInstall) {
    Write-Warn "Instalacion omitida (-SkipInstall). Se usara la version ya instalada."
} else {
    if (-not (Install-Apk -Path $ApkPath)) { exit 1 }
}

# ----------------------------------------------------------------------------
# 2. Permisos
# ----------------------------------------------------------------------------
Write-Step "2/5  Concediendo permisos de camara y almacenamiento"
$apiLevel = 0
if ($sdk -match '^\d+$') { $apiLevel = [int]$sdk }

# Android solo permite conceder por pm grant permisos runtime declarados en el manifest.
Grant-AppPermission -Permission 'android.permission.CAMERA' | Out-Null
if ($apiLevel -le 28) {
    Grant-AppPermission -Permission 'android.permission.WRITE_EXTERNAL_STORAGE' | Out-Null
} else {
    Write-Info "WRITE_EXTERNAL_STORAGE no aplica en API $apiLevel (solo <=28); el DNG se escribe via MediaStore."
}
if ($apiLevel -le 32) {
    Grant-AppPermission -Permission 'android.permission.READ_EXTERNAL_STORAGE' | Out-Null
} else {
    Grant-AppPermission -Permission 'android.permission.READ_MEDIA_IMAGES' | Out-Null
    Grant-AppPermission -Permission 'android.permission.READ_EXTERNAL_STORAGE' | Out-Null
}
Set-AppOp -Name 'CAMERA' -Mode 'allow' | Out-Null
Set-AppOp -Name 'READ_EXTERNAL_STORAGE' -Mode 'allow' | Out-Null
Set-AppOp -Name 'WRITE_EXTERNAL_STORAGE' -Mode 'allow' | Out-Null
if ($apiLevel -ge 33) { Set-AppOp -Name 'READ_MEDIA_IMAGES' -Mode 'allow' | Out-Null }

$granted = Get-GrantedPermissions
if ($granted.ContainsKey('android.permission.CAMERA') -and $granted['android.permission.CAMERA'] -eq 'true') {
    Write-Ok "CAMERA verificada como granted=true"
} else {
    Write-Warn "CAMERA aun no figura como granted. La app pedira el permiso en pantalla; aceptalo si aparece el dialogo."
}

# El manifest solo declara CAMERA, VIBRATE y WRITE_EXTERNAL_STORAGE (maxSdk 28);
# el resto se informa como no declarado para que no quede duda de por que no aplica.
foreach ($perm in @('android.permission.CAMERA',
                    'android.permission.WRITE_EXTERNAL_STORAGE',
                    'android.permission.READ_EXTERNAL_STORAGE',
                    'android.permission.READ_MEDIA_IMAGES')) {
    if ($granted.ContainsKey($perm)) {
        if ($granted[$perm] -eq 'true') { Write-Ok "$perm -> granted=true" }
        else { Write-Warn "$perm -> granted=false" }
    } else {
        Write-Info "$perm -> no declarado en el manifest (sin efecto en API $apiLevel)"
    }
}

# ----------------------------------------------------------------------------
# 3. Abrir la app y capturas
# ----------------------------------------------------------------------------
Write-Step "3/5  Abriendo la app y tomando capturas"

Invoke-Adb -Arguments @('logcat', '-c') -AllowFail | Out-Null
$startOut = Invoke-Adb -Arguments @('shell', 'am', 'force-stop', $Package) -AllowFail
Start-Sleep -Milliseconds 600
$startOut = Invoke-Adb -Arguments @('shell', 'am', 'start', '-W', '-n', "$Package/$Activity") -AllowFail
Write-Info $startOut
if ($startOut -match 'Error type|does not exist|Unable to find') {
    Write-Bad "No se pudo iniciar $Package/$Activity"
    Save-Logcat
    exit 1
}
if ($startOut -notmatch 'Status: ok') {
    Write-Warn "am start no devolvio 'Status: ok'; continuo de todos modos."
}

# La camara tarda en abrir; se espera y se confirma que la UI este visible.
$ready = $false
for ($i = 1; $i -le 12; $i++) {
    Start-Sleep -Seconds 1
    $nodes = Get-UiNodes
    if (Test-UiHasText -Nodes $nodes -Pattern '^RAW$') { $ready = $true; break }
}
if ($ready) {
    Write-Ok "Vista de camara visible"
} else {
    Write-Warn "No se detecto la vista de camara en la jerarquia de UI; sigo con las capturas."
}
Start-Sleep -Seconds 2

$shotMain = Save-Screenshot -Name '01_vista_principal.png'

# Abrir el menu de Opciones
if (-not (Ensure-AppForeground)) { Write-Warn "No se pudo confirmar que la app este en primer plano." }
$nodes = Get-UiNodes
$opt = Find-OptionsButton -Nodes $nodes -Screen $screen
if ($opt) {
    Tap-At -X $opt.CX -Y $opt.CY -Label 'boton Opciones'
} else {
    # El icono se dibuja en un Canvas sin content-desc; se usa el texto "RAW" de la
    # barra superior (mismo centro vertical) o, en ultimo caso, una coordenada calculada.
    $rawNode = $nodes | Where-Object { $_.Text -eq 'RAW' } | Sort-Object -Property CY | Select-Object -First 1
    $fx = [int]($screen.Width - (34 * $screen.Density))
    $fy = if ($rawNode) { $rawNode.CY } elseif ($nodes.Count -gt 0) { [int]($screen.Height * 0.06) } else { [int](26 * $screen.Density) }
    Write-Warn "No se encontro el boton Opciones en la UI; uso coordenada calculada."
    Tap-At -X $fx -Y $fy -Label 'boton Opciones (fallback)'
}

$optionsOpen = $false
for ($i = 1; $i -le 6; $i++) {
    Start-Sleep -Milliseconds 800
    $nodes = Get-UiNodes
    if (Test-UiHasText -Nodes $nodes -Pattern '^OPCIONES$') { $optionsOpen = $true; break }
}
if ($optionsOpen) {
    Write-Ok "Menu de Opciones abierto"
} else {
    Write-Warn "No se detecto el texto OPCIONES; se captura igualmente la pantalla actual."
}
Start-Sleep -Milliseconds 700
$shotMenu = Save-Screenshot -Name '02_menu_opciones.png'

# Cerrar el menu: BACK solo si realmente esta abierto (si no, BACK saldria de la app).
if ($optionsOpen) {
    Invoke-Adb -Arguments @('shell', 'input', 'keyevent', 'KEYCODE_BACK') -AllowFail | Out-Null
    Start-Sleep -Milliseconds 900
    $nodes = Get-UiNodes
    if (Test-UiHasText -Nodes $nodes -Pattern '^OPCIONES$') {
        $titleNode = $nodes | Where-Object { $_.Text -eq 'OPCIONES' } | Select-Object -First 1
        $y = if ($titleNode) { $titleNode.CY } else { [int](60 * $screen.Density) }
        Tap-At -X ([int]($screen.Width - (33 * $screen.Density))) -Y $y -Label 'cerrar Opciones (X)'
        Start-Sleep -Milliseconds 900
        $nodes = Get-UiNodes
    }
    if (Test-UiHasText -Nodes $nodes -Pattern '^OPCIONES$') {
        Write-Warn "El menu de Opciones sigue abierto; el disparo podria no alcanzar el obturador."
    } else {
        Write-Ok "Menu cerrado, de vuelta en la vista de camara"
    }
}
if (-not (Ensure-AppForeground)) {
    Write-Bad "La app no quedo en primer plano antes del disparo."
}
Start-Sleep -Milliseconds 600

# ----------------------------------------------------------------------------
# 4. Disparo y verificacion del DNG
# ----------------------------------------------------------------------------
Write-Step "4/5  Simulando disparo RAW"

$before = Get-AllRemoteDngFiles
Write-Info "DNG existentes antes del disparo: $($before.Count)"
foreach ($f in $before) { Write-Info "  $f" }

$nodes = Get-UiNodes
$shutter = Find-ShutterButton -Nodes $nodes -Screen $screen
if ($shutter) {
    Tap-At -X $shutter.CX -Y $shutter.CY -Label 'obturador'
} else {
    $fx = [int]($screen.Width / 2)
    $fy = [int]($screen.Height - (88 * $screen.Density))
    Write-Warn "No se encontro el obturador en la UI; uso coordenada calculada."
    Tap-At -X $fx -Y $fy -Label 'obturador (fallback)'
}

Write-Info "Esperando el DNG (maximo $ShotTimeoutSec s; RAW+DNG puede tardar varios segundos)..."
$newFiles = @()
$deadline = (Get-Date).AddSeconds($ShotTimeoutSec)
$waited = 0
while ((Get-Date) -lt $deadline) {
    Start-Sleep -Seconds 1
    $waited++
    $current = Get-AllRemoteDngFiles
    $newFiles = @($current | Where-Object { $before -notcontains $_ })
    if ($newFiles.Count -gt 0) { break }
    if ($waited -eq 6) {
        $capturing = Test-UiHasText -Nodes (Get-UiNodes) -Pattern 'GUARDANDO DNG'
        if ($capturing) { Write-Info "La app indica 'GUARDANDO DNG'..." }
    }
}

$shotAfter = Save-Screenshot -Name '03_tras_disparo.png'

Write-Step "5/5  Verificando archivos DNG"

$dcimFound = @($newFiles | Where-Object { $_ -like '/sdcard/DCIM/UltraRawFilmPro/*' })
$picsFound = @($newFiles | Where-Object { $_ -like '/sdcard/Pictures/UltraRawFilmPro/*' })

if ($newFiles.Count -eq 0) {
    Write-Bad "No se creo ningun .dng nuevo en $ShotTimeoutSec s."
    foreach ($dir in $DngDirs) {
        $now = Get-RemoteDngFiles -DevicePath $dir
        Write-Info "$dir -> $($now.Count) DNG(s)"
    }
    Write-Info "Posibles causas: el dialogo de permiso de camara siguio abierto, el dispositivo no expone RAW_SENSOR,"
    Write-Info "el obturador estaba bloqueado por el carrete, o el disparo cayo fuera del boton."
    Save-Logcat
} else {
    foreach ($f in $newFiles) { Write-Ok "DNG nuevo en el dispositivo: $f" }

    if ($dcimFound.Count -gt 0) {
        Write-Ok "Encontrado en DCIM/UltraRawFilmPro (ruta real donde la app escribe el RAW)"
    }
    if ($picsFound.Count -gt 0) {
        Write-Ok "Encontrado en Pictures/UltraRawFilmPro"
    } elseif ($dcimFound.Count -gt 0) {
        Write-Warn "Pictures/UltraRawFilmPro no contiene el DNG: la app guarda los RAW en DCIM/UltraRawFilmPro (RawDngSaver.kt)"
        Write-Warn "y usa Pictures/UltraRawFilmPro solo para el JPEG revelado del Cuarto Oscuro."
    }

    $newest = $newFiles | Select-Object -Last 1
    $name = Split-Path -Leaf $newest
    # Evita acumular copias RAW de 20-30 MB por corrida.
    Get-ChildItem -LiteralPath $OutDir -Filter 'verificacion_*.dng' -ErrorAction SilentlyContinue |
        Remove-Item -Force -ErrorAction SilentlyContinue
    $localCopy = Join-Path $OutDir ("verificacion_{0}" -f $name)
    Invoke-Adb -Arguments @('pull', $newest, $localCopy) -AllowFail | Out-Null

    if (-not (Test-Path -LiteralPath $localCopy)) {
        Write-Bad "No se pudo copiar el DNG al PC para inspeccionarlo"
    } else {
        $bytes = (Get-Item -LiteralPath $localCopy).Length
        $mb = [math]::Round($bytes / 1MB, 2)
        Write-Info "Copia local: $localCopy ($mb MB)"

        if ($bytes -lt 102400) {
            Write-Bad "El .dng pesa solo $bytes bytes: no parece un RAW real"
        } else {
            Write-Ok "Tamano coherente para RAW ($mb MB)"
        }

        if (Test-TiffHeader -LocalPath $localCopy) {
            Write-Ok "Cabecera TIFF/DNG valida (49 49 2A 00): es un DNG real"
        } else {
            $head = Get-FileHeaderBytes -LocalPath $localCopy -Count 8
            $hex = ($head | ForEach-Object { $_.ToString('X2') }) -join ' '
            Write-Bad ("Cabecera inesperada ({0}): el archivo no es un DNG valido" -f $hex)
        }
    }

    # Evidencia extra: lo que reporta MediaStore del dispositivo.
    # Se evita --where con espacios (adb/shell los parten): se filtra en el host.
    $q = Invoke-Adb -Arguments @('shell', 'content', 'query', '--uri', 'content://media/external/images/media',
        '--projection', '_display_name:relative_path:_size') -AllowFail
    if ($q) {
        $qLines = @($q -split "`r?`n" | Where-Object { $_ -match 'UltraRawFilmPro' })
        $qPath = Join-Path $OutDir 'mediastore_ultraraw.txt'
        if ($qLines.Count -eq 0) { $qLines = @('(MediaStore no reporta entradas en UltraRawFilmPro)') }
        $qLines | Out-File -LiteralPath $qPath -Encoding UTF8
        $dngLines = @($qLines | Where-Object { $_ -match '\.dng' })
        Write-Info "MediaStore: $($dngLines.Count) entrada(s) .dng (detalle en $qPath)"
        foreach ($line in $dngLines) { Write-Info "  $line" }
    }
}

# ----------------------------------------------------------------------------
# Resumen
# ----------------------------------------------------------------------------
$reportPath = Join-Path $OutDir 'reporte.txt'
$summary = @()
$summary += "UltraRaw Film Pro - reporte de prueba en dispositivo"
$summary += "Fecha:      $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')"
$summary += "Serial:     $Serial"
$summary += "Modelo:     $model (Android $release, API $sdk)"
$summary += "Paquete:    $Package"
$summary += "APK:        $ApkPath"
$summary += "Pantalla:   $($screen.Width)x$($screen.Height) px @ $($screen.Dpi) dpi"
$summary += ""
$summary += "Capturas:"
foreach ($p in @($shotMain, $shotMenu, $shotAfter)) { if ($p) { $summary += "  $p" } }
$summary += ""
$summary += $script:Report
$summary += ""
if ($script:Failures.Count -eq 0) {
    $summary += "RESULTADO: OK - instalacion, permisos, capturas y DNG verificado."
} else {
    $summary += "RESULTADO: CON FALLOS ($($script:Failures.Count)):"
    foreach ($f in $script:Failures) { $summary += "  - $f" }
}
$summary -join "`r`n" | Out-File -LiteralPath $reportPath -Encoding UTF8

Write-Step "Resumen"
foreach ($line in $summary) { Write-Host $line }

Invoke-Adb -Arguments @('shell', 'svc', 'power', 'stayon', 'false') -AllowFail | Out-Null

if ($script:Failures.Count -gt 0) {
    Write-Host "`nResultado: CON FALLOS. Revisa $reportPath" -ForegroundColor Red
    exit 1
}
Write-Host "`nResultado: OK. Capturas en $OutDir" -ForegroundColor Green
exit 0
