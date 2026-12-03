[CmdletBinding(SupportsShouldProcess=$true)]
param([string]$Root='D:\SIGER-A',[string]$Esquema)
. (Join-Path $PSScriptRoot 'Common.ps1')

$pattern='\Asiger_a_restore_([0-9]{14})_[0-9a-f]{6}\z'
if($PSBoundParameters.ContainsKey('Esquema') -and $Esquema -cnotmatch $pattern){throw 'Indica el nombre exacto de un esquema de Restore-Check.ps1.'}

function Get-RetentionInventory($Settings,[string]$Client){
    Require-OwnMySql $Settings $Client
    $names=@(Invoke-SigerSql $Settings $Client 'SELECT SCHEMA_NAME FROM information_schema.SCHEMATA' | Where-Object {$_ -cmatch $pattern} | Sort-Object -Descending)
    if($names.Count -eq 0){return}
    $latest=$names[0].Substring(16,14)
    foreach($name in $names){
        $protection=if($name -ieq $Settings.database){'vigente'}elseif($name.Substring(16,14) -ceq $latest){'reciente'}else{''}
        [PSCustomObject]@{Esquema=$name;Proteccion=$protection}
    }
}
function Assert-CanRemoveRestore($Inventory){
    $selected=@($Inventory | Where-Object {$_.Esquema -ceq $Esquema})
    if($selected.Count -ne 1){throw 'El esquema indicado no figura en el inventario del MySQL propio.'}
    if($selected[0].Proteccion){throw "Se protege el esquema $($selected[0].Proteccion) de la instancia."}
}

$s=Read-Settings $Root
Assert-InstanceOwner $s 'Remove-OldRestoreSchemas.ps1'
$secret=Import-Clixml (Join-Path $s.root 'config\secrets.clixml')
$client=MySql-ClientFile $s $secret 'owner'
try{
    $inventory=@(Get-RetentionInventory $s $client)
    if(-not $Esquema){return $inventory}
    Assert-CanRemoveRestore $inventory
    if(-not $PSCmdlet.ShouldProcess($Esquema,'Eliminar definitivamente el esquema de ensayo')){return}
    if((Read-Host "Para borrar, escribe el nombre exacto $Esquema") -cne $Esquema){return}

    $s=Read-Settings $Root
    Assert-InstanceOwner $s 'Remove-OldRestoreSchemas.ps1'
    Assert-CanRemoveRestore @(Get-RetentionInventory $s $client)
    Invoke-SigerSql $s $client "DROP DATABASE ``$Esquema``" | Out-Null
    Write-Host "Esquema eliminado: $Esquema"
} finally {Remove-SecretFile $client}
