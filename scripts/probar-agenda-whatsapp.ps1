param(
    [string]$Jdk = "$env:LOCALAPPDATA\Programs\EclipseAdoptium\jdk-17.0.21+9",
    [string]$Payara = "$env:USERPROFILE\payara5-nutricion",
    [string]$JavaEeApi = 'C:\Program Files\NetBeans-25\netbeans\enterprise\modules\ext\javaee-api-8.0.jar'
)

$ErrorActionPreference = 'Stop'
$raiz = Split-Path -Parent $PSScriptRoot
$salida = Join-Path $raiz '.cache\pruebas-agenda-whatsapp'
New-Item -ItemType Directory -Force -Path $salida | Out-Null
$fuentes = @(Get-ChildItem -LiteralPath (Join-Path $raiz 'sistema_nutricion-ejb\src\java') -Recurse -Filter '*.java' | ForEach-Object FullName)
$fuentes += Join-Path $raiz 'tests\java\com\nutricion\asistente\FlujoCitasWaTest.java'
$fuentes += Join-Path $raiz 'tests\java\com\nutricion\asistente\AsistenteWhatsappTest.java'
& "$Jdk\bin\javac.exe" -encoding UTF-8 -cp "$JavaEeApi;$Payara\glassfish\modules\*" -d $salida @fuentes
if ($LASTEXITCODE -ne 0) { throw 'Falló la compilación del flujo de citas por WhatsApp.' }
& "$Jdk\bin\java.exe" -cp "$salida;$Payara\glassfish\modules\*;$JavaEeApi" com.nutricion.asistente.FlujoCitasWaTest
if ($LASTEXITCODE -ne 0) { throw 'Fallaron las pruebas del flujo de citas por WhatsApp.' }
& "$Jdk\bin\java.exe" -cp "$salida;$Payara\glassfish\modules\*;$JavaEeApi" com.nutricion.asistente.AsistenteWhatsappTest
if ($LASTEXITCODE -ne 0) { throw 'Fallaron las pruebas del asistente de WhatsApp.' }
