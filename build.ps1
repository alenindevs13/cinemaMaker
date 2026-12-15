param(
    [string]$Sdk = $(if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $env:USERPROFILE 'AppData\Local\Android\Sdk' }),
    [string]$ToolsVersion = '34.0.0',
    [string]$Platform = 'android-35'
)
$ErrorActionPreference='Stop'
Set-Location -LiteralPath $PSScriptRoot
$bt=Join-Path $Sdk "build-tools\$ToolsVersion"
$android=Join-Path $Sdk "platforms\$Platform\android.jar"
if (-not (Test-Path -LiteralPath $android)) { throw "Missing $android" }
function Invoke-CinemaTool {
    param([string] $Program, [string[]] $ToolArgs)
    & $Program @ToolArgs
    if ($LASTEXITCODE -ne 0) { throw "$Program exited with $LASTEXITCODE" }
}
$build=Join-Path $PSScriptRoot 'build'
$work=Join-Path $build ([Guid]::NewGuid().ToString('N').Substring(0,10))
$classes=Join-Path $work 'classes'
$generated=Join-Path $work 'gen'
$dex=Join-Path $work 'dex'
New-Item -ItemType Directory -Force -Path $work,$classes,$generated,$dex | Out-Null
Invoke-CinemaTool "$bt\aapt2.exe" @('compile','--dir','res','-o',"$work\res.zip")
Invoke-CinemaTool "$bt\aapt2.exe" @('link','-I',$android,'-o',"$work\base.apk",'--manifest','AndroidManifest.xml','--java',$generated,'--target-sdk-version','35','--min-sdk-version','29','-0','mp4',"$work\res.zip")
$sources=(Get-ChildItem -Path 'src',$generated -File -Filter '*.java' -Recurse).FullName
Invoke-CinemaTool 'javac' (@('-encoding','UTF-8','-source','8','-target','8','-bootclasspath',"$android;$bt\core-lambda-stubs.jar",'-g:source,lines','-d',$classes)+$sources)
Invoke-CinemaTool 'jar' @('cf',"$work\classes.jar",'-C',$classes,'.')
Invoke-CinemaTool 'java' @('-cp',"$bt\lib\d8.jar",'com.android.tools.r8.D8','--release','--lib',$android,'--min-api','29','--output',$dex,"$work\classes.jar")
Invoke-CinemaTool 'jar' @('uf',"$work\base.apk",'-C',$dex,'classes.dex')
Invoke-CinemaTool "$bt\zipalign.exe" @('-p','-f','4',"$work\base.apk","$work\aligned.apk")
$key=Join-Path $build 'cinema-test.p12'
if (-not (Test-Path -LiteralPath $key)){
    Invoke-CinemaTool 'keytool' @('-genkeypair','-keystore',$key,'-storetype','PKCS12','-alias','cinemamaker','-storepass','android','-keypass','android','-keyalg','RSA','-keysize','3072','-validity','7300','-dname','CN=Cinema Maker Test, O=Cinema Maker')
}
$apk=Join-Path $PSScriptRoot 'CinemaMaker-0.1.1.apk'
Invoke-CinemaTool 'java' @('-jar',"$bt\lib\apksigner.jar",'sign','--ks',$key,'--ks-key-alias','cinemamaker','--ks-pass','pass:android','--v4-signing-enabled','false','--out',$apk,"$work\aligned.apk")
Invoke-CinemaTool 'java' @('-jar',"$bt\lib\apksigner.jar",'verify','--verbose','--print-certs',$apk)
Invoke-CinemaTool "$bt\zipalign.exe" @('-c','4',$apk)
Invoke-CinemaTool "$bt\aapt.exe" @('dump','badging',$apk)
Get-FileHash -LiteralPath $apk -Algorithm SHA256