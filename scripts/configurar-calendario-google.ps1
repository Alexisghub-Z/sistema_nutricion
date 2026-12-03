[CmdletBinding(DefaultParameterSetName = 'Manual')]
param(
    [Parameter(Mandatory, ParameterSetName = 'Manual')]
    [string]$ArchivoOAuth,
    [Parameter(Mandatory, ParameterSetName = 'Automatico')]
    [switch]$Automatico,
    [Parameter(ParameterSetName = 'Automatico')]
    [string]$InstanciaNetBeans,
    [Parameter(ParameterSetName = 'Automatico')]
    [string]$Descargas,
    [string]$UrlRetorno = 'http://localhost:8080/sistema_nutricion-war/api/google/callback',
    [string]$Payara = "$env:USERPROFILE\payara5-nutricion",
    [ValidatePattern('^[A-Za-z0-9][A-Za-z0-9._-]*$')]
    [string]$Dominio = 'domain1'
)

$ErrorActionPreference = 'Stop'
$raizProyecto = (Split-Path -Parent $PSScriptRoot) + [IO.Path]::DirectorySeparatorChar
$rutaConfig = Join-Path $Payara "glassfish\domains\$Dominio\config"
if ($PSBoundParameters.ContainsKey('InstanciaNetBeans')) {
    if ($InstanciaNetBeans -notmatch '^\[[^;\r\n]+;(?<dominio>[A-Za-z]:[/\\][^\]\r\n]+)\]deployer:pfv5ee8:(localhost|127\.0\.0\.1):(?<admin>[0-9]{1,5})$' -or
            [int]$Matches.admin -lt 1 -or [int]$Matches.admin -gt 65535) {
        Write-Output 'Calendar: el arranque automatico requiere un dominio local de Payara 5 registrado en NetBeans.'
        return
    }
    $rutaDominio = $Matches.dominio
    $puertoAdmin = [int]$Matches.admin
    # Un Payara ya iniciado en el puerto de NetBeans puede usar otro directorio de dominio.
    $procesos = @(Get-NetTCPConnection -LocalPort $puertoAdmin -State Listen -ErrorAction SilentlyContinue |
        Where-Object { $_.LocalAddress -in @('::', '::1', '0.0.0.0', '127.0.0.1') } |
        Select-Object -ExpandProperty OwningProcess -Unique)
    if ($procesos.Count -gt 0) {
        $proceso = if ($procesos.Count -eq 1) { Get-CimInstance Win32_Process -Filter "ProcessId = $($procesos[0])" }
        if ($proceso.CommandLine -notmatch 'com\.sun\.enterprise\.glassfish\.bootstrap\.ASMain' -or
                $proceso.CommandLine -notmatch '(?:"-Dcom\.sun\.aas\.instanceRoot=(?<ruta>[^"]+)"|-Dcom\.sun\.aas\.instanceRoot=(?:"(?<ruta>[^"]+)"|(?<ruta>[^\s"]+)))') {
            Write-Output 'Calendar: no se pudo identificar el dominio de Payara que atiende a NetBeans.'
            return
        }
        $rutaDominio = $Matches.ruta
    }
    $rutaConfig = Join-Path $rutaDominio 'config'
}
if ($Automatico -and !(Test-Path -LiteralPath (Join-Path $rutaConfig 'domain.xml') -PathType Leaf)) {
    Write-Output 'Calendar: no se encontro la configuracion del dominio local seleccionado.'
    return
}
$config = (Get-Item -LiteralPath $rutaConfig).FullName
if ($config.StartsWith($raizProyecto, [StringComparison]::OrdinalIgnoreCase)) {
    throw 'Guarda el dominio de Payara fuera del repositorio.'
}

$destino = Join-Path $config 'nutrivida-calendar.properties'
if ($Automatico -and [IO.File]::Exists($destino)) {
    if ($PSBoundParameters.ContainsKey('InstanciaNetBeans')) {
        Write-Output 'Calendar: se conserva la configuracion del dominio de Payara.'
    }
    return
}
try {
    [xml]$dominioXml = Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $config 'domain.xml')
} catch {
    throw 'No se pudo leer la configuracion del dominio de Payara.'
}
$servidor = $dominioXml.SelectSingleNode('/domain/servers/server[@name="server"]')
if ($null -eq $servidor) { throw 'No se encontro el servidor del dominio de Payara indicado.' }
$configServidor = $dominioXml.SelectNodes('/domain/configs/config') | Where-Object {
    $_.GetAttribute('name') -eq $servidor.GetAttribute('config-ref')
}
if ($null -eq $configServidor) { throw 'El servidor de Payara no tiene una configuracion asignada.' }
$propiedadesDominio = @($servidor.SelectNodes('system-property')) +
    @($configServidor.SelectNodes('system-property')) + @($dominioXml.SelectNodes('/domain/system-property'))
$jvmGoogle = $configServidor.SelectNodes('java-config/jvm-options') | Where-Object {
    $_.InnerText -match '-Dnutricion\.google\.(clientId|clientSecret|redirectUri|clave)='
}
if ($jvmGoogle -or ($propiedadesDominio | Where-Object { $_.GetAttribute('name') -match '^nutricion\.google\.(clientId|clientSecret|redirectUri|clave)$' })) {
    if ($Automatico) { return }
    throw 'Este dominio ya tiene propiedades JVM de Calendar. Se conserva esa configuracion.'
}

if ($Automatico -and !$PSBoundParameters.ContainsKey('UrlRetorno')) {
    $listener = $configServidor.SelectSingleNode('network-config/network-listeners/network-listener[@name="http-listener-1"]')
    $puerto = if ($listener) { $listener.GetAttribute('port') } else { '' }
    if ($puerto -match '^\$\{(?<nombre>[A-Za-z0-9_.-]+)\}$') {
        $variablePuerto = $Matches.nombre
        $propiedadPuerto = $propiedadesDominio | Where-Object { $_.GetAttribute('name') -ceq $variablePuerto } | Select-Object -First 1
        $puerto = if ($propiedadPuerto) { $propiedadPuerto.GetAttribute('value') } else { '' }
    }
    if ($puerto -notmatch '^[0-9]{1,5}$' -or [int]$puerto -lt 1 -or [int]$puerto -gt 65535) {
        Write-Output 'Calendar: no se pudo determinar el puerto HTTP del dominio para validar el JSON.'
        return
    }
    $UrlRetorno = "http://localhost:${puerto}/sistema_nutricion-war/api/google/callback"
}

$retorno = $null
if (!([Uri]::TryCreate($UrlRetorno, [UriKind]::Absolute, [ref]$retorno)) -or
        $UrlRetorno -notmatch '^[\x21-\x7E]+$' -or $UrlRetorno.Contains('\') -or
        $retorno.UserInfo -or $retorno.Query -or $retorno.Fragment -or
        !$retorno.AbsolutePath.EndsWith('/api/google/callback', [StringComparison]::Ordinal) -or
        !($UrlRetorno.StartsWith('https://') -or ($UrlRetorno.StartsWith('http://') -and
            $retorno.Host -cin @('localhost', '127.0.0.1')))) {
    throw 'La URL de retorno debe usar HTTPS, o HTTP en localhost, y terminar en /api/google/callback.'
}
function Leer-ClienteOAuth([IO.FileInfo]$Archivo) {
    if ($Archivo.FullName.StartsWith($raizProyecto, [StringComparison]::OrdinalIgnoreCase)) {
        throw 'Guarda el JSON fuera del repositorio.'
    }
    try {
        $cliente = (Get-Content -Raw -Encoding UTF8 -LiteralPath $Archivo.FullName | ConvertFrom-Json).web
    } catch {
        throw 'No se pudo leer el JSON de Google.'
    }
    if ($null -eq $cliente -or $cliente.client_id -isnot [string] -or $cliente.client_secret -isnot [string] -or
            $cliente.client_id -cnotmatch '\A[A-Za-z0-9._-]+\.apps\.googleusercontent\.com\z' -or
            $cliente.client_secret -cnotmatch '\A[A-Za-z0-9._~+/=-]+\z') {
        throw 'Descarga el JSON de un cliente OAuth de tipo Aplicacion web con un secreto activo.'
    }
    if ($cliente.redirect_uris -cnotcontains $UrlRetorno) {
        throw 'La URL de retorno no figura en el JSON. Registrala en Google Cloud y descarga el JSON actualizado.'
    }
    return $cliente
}

if ($Automatico) {
    if (!$Descargas) {
        $carpetas = 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Explorer\User Shell Folders'
        $descargasWindows = Get-ItemPropertyValue -LiteralPath $carpetas -Name '{374DE290-123F-4565-9164-39C4925E467B}' -ErrorAction SilentlyContinue
        $Descargas = if ($descargasWindows) { [Environment]::ExpandEnvironmentVariables($descargasWindows) } else { Join-Path $env:USERPROFILE 'Downloads' }
    }
    $oauth = $null
    if (Test-Path -LiteralPath $Descargas -PathType Container) {
        foreach ($archivo in (Get-ChildItem -LiteralPath $Descargas -File -Filter 'client_secret*.json')) {
            if ($archivo.Length -gt 65536 -or ($archivo.Attributes -band [IO.FileAttributes]::ReparsePoint)) { continue }
            try { $candidato = Leer-ClienteOAuth $archivo } catch { continue }
            if ($oauth -and ($oauth.client_id -cne $candidato.client_id -or $oauth.client_secret -cne $candidato.client_secret)) {
                Write-Output 'Calendar: hay mas de un cliente compatible en Descargas. Deja solo el JSON que usaras y vuelve a ejecutar el proyecto.'
                return
            }
            $oauth = $candidato
        }
    }
    if (!$oauth) {
        Write-Output "Calendar: guarda en Descargas un client_secret*.json con el retorno $UrlRetorno y vuelve a ejecutar el proyecto."
        return
    }
} else {
    $oauth = Leer-ClienteOAuth (Get-Item -LiteralPath $ArchivoOAuth)
}

$temporal = Join-Path $config ([guid]::NewGuid().ToString('N') + '.tmp')
try {
    $bloqueo = [IO.File]::Open("$destino.lock", 'OpenOrCreate', 'ReadWrite', 'None')
} catch [IO.IOException] {
    throw 'El archivo de configuracion esta ocupado. Reintenta cuando termine la otra ejecucion.'
}
try {
    $anterior = ''
    if ([IO.File]::Exists($destino)) {
        if ($Automatico) { return }
        $anterior = [IO.File]::ReadAllText($destino)
        $clave = [regex]::Match($anterior, '(?m)^nutricion\.google\.clave=([^\r\n]+)').Groups[1].Value
        $clienteAnterior = [regex]::Match($anterior, '(?m)^nutricion\.google\.clientId=([^\r\n]+)').Groups[1].Value
        if ($clienteAnterior -cne $oauth.client_id) {
            throw 'Ya hay un cliente OAuth distinto en este dominio. Se conserva el cliente y los vinculos existentes.'
        }
        try { $longitudClave = [Convert]::FromBase64String($clave).Length } catch { $longitudClave = 0 }
        if ($longitudClave -ne 32) {
            throw 'La clave existente no es valida. Recupera la clave original antes de volver a ejecutar el script.'
        }
    } else {
        $aleatorio = [Security.Cryptography.RandomNumberGenerator]::Create()
        try {
            $bytes = New-Object byte[] 32
            $aleatorio.GetBytes($bytes)
            $clave = [Convert]::ToBase64String($bytes)
        } finally {
            $aleatorio.Dispose()
        }
    }

    $contenido = @(
        "nutricion.google.clientId=$($oauth.client_id)"
        "nutricion.google.clientSecret=$($oauth.client_secret)"
        "nutricion.google.redirectUri=$UrlRetorno"
        "nutricion.google.clave=$clave"
        ''
    ) -join "`r`n"
    $cuenta = [Security.Principal.WindowsIdentity]::GetCurrent().User
    $sistema = New-Object Security.Principal.SecurityIdentifier('S-1-5-18')
    if ([IO.File]::Exists($destino)) {
        $permisos = Get-Acl -LiteralPath $destino
        $reglas = $permisos.GetAccessRules($true, $true, [Security.Principal.SecurityIdentifier])
        if (!$permisos.AreAccessRulesProtected -or ($reglas | Where-Object { $_.IdentityReference -notin @($cuenta, $sistema) })) {
            throw 'El archivo existente tiene permisos distintos. Revisa sus accesos antes de actualizarlo.'
        }
    }
    if ($anterior -cne $contenido) {
        $seguridad = New-Object Security.AccessControl.FileSecurity
        $seguridad.SetAccessRuleProtection($true, $false)
        foreach ($identidad in @($cuenta, $sistema)) {
            $regla = New-Object Security.AccessControl.FileSystemAccessRule($identidad, 'FullControl', 'Allow')
            $seguridad.AddAccessRule($regla)
        }
        New-Item -ItemType File -Path $temporal | Out-Null
        Set-Acl -LiteralPath $temporal -AclObject $seguridad
        [IO.File]::WriteAllText($temporal, $contenido, [Text.Encoding]::ASCII)
        if ([IO.File]::Exists($destino)) {
            [IO.File]::Replace($temporal, $destino, [NullString]::Value)
        } else {
            [IO.File]::Move($temporal, $destino)
        }
    }
} finally {
    if ([IO.File]::Exists($temporal)) { [IO.File]::Delete($temporal) }
    $bloqueo.Dispose()
}

Write-Output 'Calendar configurado en el dominio. Abre Horarios y pulsa Vincular Google Calendar.'
