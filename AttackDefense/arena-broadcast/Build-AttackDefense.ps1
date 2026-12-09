[CmdletBinding()]
param([string] $Destination = 'G:\Opus\AD\AttackDefense')
$ErrorActionPreference = 'Stop'
$viewer = Join-Path ([IO.Path]::GetFullPath($Destination)) 'arena-broadcast'
$files = 'broadcast.html','broadcast_server.py','scoreboard_source.py','README.md','AGENTS.md','Build-AttackDefense.ps1'
foreach ($file in $files) {
    $src = Join-Path $PSScriptRoot $file
    $dst = Join-Path $viewer $file
    if (-not (Test-Path -LiteralPath $src -PathType Leaf)) { throw "Missing source: $src" }
    if ((Test-Path -LiteralPath $dst) -and (Get-FileHash -LiteralPath $src).Hash -ne (Get-FileHash -LiteralPath $dst).Hash) {
        throw "Different file already exists: $dst"
    }
}
[void][IO.Directory]::CreateDirectory($viewer)
foreach ($file in $files) {
    $dst = Join-Path $viewer $file
    if (-not (Test-Path -LiteralPath $dst)) { Copy-Item -LiteralPath (Join-Path $PSScriptRoot $file) -Destination $dst }
}
Write-Output (Join-Path $viewer 'broadcast.html')
