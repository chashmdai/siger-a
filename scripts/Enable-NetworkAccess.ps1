[CmdletBinding(SupportsShouldProcess=$true)]
param([string]$Root='D:\SIGER-A')
. (Join-Path $PSScriptRoot 'Common.ps1')

function Read-StoppedInstance {
    $settings=Read-Settings $Root
    Assert-InstanceOwner $settings 'Enable-NetworkAccess.ps1'
    $services=Get-SigerServices $settings
    if(($services -and $services.App.Status -ne 'Stopped') -or (App-Running $settings)){throw 'Deten SIGER antes de cambiar el acceso por red.'}
    return $settings
}

$s=Read-StoppedInstance
$bind=$s.PSObject.Properties['bindAddress']
if($bind -and $bind.Value -ceq '0.0.0.0'){Write-Host 'SIGER ya tiene configurado el acceso por red.';return}
if($bind -and $bind.Value -cne '127.0.0.1'){throw 'bindAddress no corresponde a una configuracion de acceso solo local.'}
if(-not $PSCmdlet.ShouldProcess($s.root,'Habilitar escucha HTTPS en todas las interfaces al proximo arranque')){return}
if((Read-Host 'Para confirmar el acceso por red, escribe 0.0.0.0') -cne '0.0.0.0'){return}

$s=Read-StoppedInstance
$bind=$s.PSObject.Properties['bindAddress']
if($bind -and $bind.Value -cne '127.0.0.1'){throw 'bindAddress cambio durante la confirmacion. Revisa la instancia.'}
if($bind){$s.bindAddress='0.0.0.0'}else{$s | Add-Member -NotePropertyName bindAddress -NotePropertyValue '0.0.0.0'}
Save-InstanceJson $s (Join-Path $s.root 'config\instance.json')
Write-Host 'Acceso por red configurado para el proximo arranque de SIGER.'
