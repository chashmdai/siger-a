[CmdletBinding()]
param([string]$Root='D:\SIGER-A',[switch]$Initial,[string]$BackupDirectory,[string]$CandidateJar,[string]$CandidateSha256,[ValidateRange(1,168)][int]$MaxBackupAgeHours=24)
. (Join-Path $PSScriptRoot 'Environment.ps1')
$s=Read-Settings $Root
if(App-Running $s){throw 'Deten solo SIGER antes de migrar.'}
if(-not $Initial){
    if(-not $BackupDirectory){throw 'Se requiere BackupDirectory antes de migrar.'}
    try{Assert-SigerBackupReady $s $BackupDirectory $MaxBackupAgeHours}catch{
        $journal=Join-Path $Root 'config\update-state.json'
        if($CandidateJar -and (Test-Path -LiteralPath $journal -PathType Leaf)){
            $attempt=Get-Content -LiteralPath $journal -Raw | ConvertFrom-Json
            if($attempt.phase -ceq 'MIGRATING' -and $attempt.candidateJar -ieq $CandidateJar -and $attempt.candidateSha256 -ieq $CandidateSha256 -and $attempt.backup -ieq $BackupDirectory){
                Save-InstanceJson $attempt (Join-Path $Root 'run\update-backup-rejected.json')
            }
        }
        throw
    }
}
if($Initial -and ($CandidateJar -or $CandidateSha256 -or $BackupDirectory -or (Test-Path (Join-Path $Root 'config\initialized.marker')))){throw 'Initial se reserva a una instancia nueva sin candidata ni respaldo.'}
Require-Java25 $s.javaHome
$jar=$s.activeJar;$hash=$s.jarSha256
if($CandidateJar){$jar=(Resolve-Path -LiteralPath $CandidateJar).Path;$hash=$CandidateSha256}
if(-not $hash -or (Get-SigerFileHash $jar -Algorithm SHA256).Hash -ine $hash){throw 'JAR no coincide con manifiesto.'}
$secret=Import-Clixml (Join-Path $Root 'config\secrets.clixml');$client=MySql-ClientFile $s $secret 'owner'
try{Require-OwnMySql $s $client}finally{Remove-SecretFile $client}
try {
    # Primera migracion: datos sinteticos solo en instancias de pruebas; la institucional aplica su estructura inicial.
    $mode=Get-InstanceMode $s
    Set-SigerEnvironment $s $secret -Migration -Seed:($Initial -and $mode -eq 'PRUEBAS')
    if($Initial -and $mode -eq 'INSTITUCIONAL'){$env:SIGER_BOOTSTRAP_FILE=Join-Path $Root 'config\estructura-inicial.json'}
    $env:SIGER_SCHEDULING='false'
    & (Join-Path $s.javaHome 'bin\java.exe') '-Xms128m' '-Xmx768m' "-Djava.io.tmpdir=$(Join-Path $Root 'tmp')" '-jar' $jar '--spring.main.web-application-type=none' '--siger.migrate-only=true'
    if($LASTEXITCODE -ne 0){throw 'Fallo la migracion. No inicies una version anterior sobre un esquema incompatible.'}
    if($Initial){Set-Content -Encoding ASCII (Join-Path $Root 'config\initialized.marker') (Get-Date).ToUniversalTime().ToString('o')}
} finally {Clear-SigerEnvironment}
