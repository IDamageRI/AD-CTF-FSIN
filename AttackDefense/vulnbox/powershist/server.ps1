Import-Module -DisableNameChecking "$PSScriptRoot/modules/Helpers.psm1"
Import-Module -DisableNameChecking "$PSScriptRoot/modules/Handlers.psm1"
Import-Module -DisableNameChecking "$PSScriptRoot/modules/Storage.psm1"

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$script:Utf8      = [System.Text.UTF8Encoding]::new($false)
$script:JsonDepth = 16

$Port    = 31338
$DataDir = [System.IO.Path]::GetFullPath('./data')

$UsersDir  = Join-Path $DataDir 'users'
$PublicDir = Join-Path $DataDir 'public'

$script:StorageMutex = [System.Threading.Mutex]::new($false, 'powershist_storage')

$iss = [System.Management.Automation.Runspaces.InitialSessionState]::CreateDefault()

foreach ($fn in Get-ChildItem Function:) {
    $def = [System.Management.Automation.Runspaces.SessionStateFunctionEntry]::new(
        $fn.Name, $fn.ScriptBlock.ToString()
    )
    $iss.Commands.Add($def)
}

foreach ($pair in @(
    @('Utf8',         $script:Utf8),
    @('JsonDepth',    $script:JsonDepth),
    @('UsersDir',     $UsersDir),
    @('PublicDir',    $PublicDir),
    @('DataDir',      $DataDir),
    @('StorageMutex', $script:StorageMutex)
)) {
    $entry = [System.Management.Automation.Runspaces.SessionStateVariableEntry]::new(
        $pair[0], $pair[1], ''
    )
    $iss.Variables.Add($entry)
}

$workerScript = {
    param([System.Net.HttpListenerContext]$Context)
    $ErrorActionPreference = 'Stop'
    $script:Utf8         = $Utf8
    $script:JsonDepth    = $JsonDepth
    $script:StorageMutex = $StorageMutex
    $script:UsersDir     = $UsersDir
    $script:PublicDir    = $PublicDir
    try {
        Handle-Request -Context $Context
    } catch {
        Write-Error "request handling failed: $_"
        try {
            if ($Context.Response.OutputStream.CanWrite) {
                Write-ErrorEnvelope -Context $Context -StatusCode 500 `
                    -Code 'internal_error' -Message 'Internal server error.'
            }
        } catch {}
    }
}

Ensure-Storage

$pool = [System.Management.Automation.Runspaces.RunspaceFactory]::CreateRunspacePool(1, 20, $iss, $Host)
$pool.Open()

$listener = [System.Net.HttpListener]::new()
$prefix   = "http://*:{0}/" -f $Port
$listener.Prefixes.Add($prefix)
$listener.Start()

Write-Host "powershist listening on $prefix data_dir=$DataDir"

$pending = [System.Collections.Generic.List[hashtable]]::new()

try {
    while ($listener.IsListening) {
        $async = $listener.BeginGetContext($null, $null)

        while (-not $async.IsCompleted) {
            $async.AsyncWaitHandle.WaitOne(200) | Out-Null
            $done = @($pending | Where-Object { $_.Job.IsCompleted })
            foreach ($item in $done) {
                $item.Cts.Cancel()
                $item.Cts.Dispose()
                try   { $item.PS.EndInvoke($item.Job) } catch {}
                $item.PS.Dispose()
                $pending.Remove($item) | Out-Null
            }
        }

        $context = $listener.EndGetContext($async)

        $ps = [System.Management.Automation.PowerShell]::Create()
        $ps.RunspacePool = $pool
        $ps.AddScript($workerScript).AddParameter('Context', $context) | Out-Null

        $job = $ps.BeginInvoke()

        $capturedPs  = $ps
        $capturedCtx = $context
        $cts = [System.Threading.CancellationTokenSource]::new()

        $watchdog = [System.Threading.Tasks.Task]::Run(
            [System.Action]{
                $token = $cts.Token
                while (-not $token.IsCancellationRequested) {
                    $state = $capturedPs.InvocationStateInfo.State
                    if ($state -in 'Completed','Stopped','Failed') { return }
                    try {
                        $capturedCtx.Response.OutputStream.Write([byte[]]::new(0), 0, 0)
                    } catch {
                        try { $capturedPs.Stop() } catch {}
                        return
                    }
                    [System.Threading.Thread]::Sleep(500)
                }
            },
            $cts.Token
        )

        $pending.Add(@{ PS = $ps; Job = $job; Cts = $cts; Watchdog = $watchdog })
    }
} finally {
    $listener.Stop()
    $listener.Close()
    foreach ($item in $pending) {
        $item.Cts.Cancel()
        try { $item.PS.Stop() }           catch {}
        try { $item.PS.EndInvoke($item.Job) } catch {}
        $item.PS.Dispose()
        $item.Cts.Dispose()
    }
    $pool.Close()
    $pool.Dispose()
    $script:StorageMutex.Dispose()
}
