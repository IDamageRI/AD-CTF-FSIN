$script:Utf8      = [System.Text.UTF8Encoding]::new($false)
$script:JsonDepth = 16

function Write-JsonResponse {
    param(
        [Parameter(Mandatory)][System.Net.HttpListenerContext]$Context,
        [int]$StatusCode,
        [object]$Body
    )
    $json  = $Body | ConvertTo-Json -Depth $script:JsonDepth -Compress
    $bytes = $script:Utf8.GetBytes($json)
    $r = $Context.Response
    $r.StatusCode        = $StatusCode
    $r.ContentType       = 'application/json; charset=utf-8'
    $r.ContentEncoding   = $script:Utf8
    $r.ContentLength64   = $bytes.Length
    $r.OutputStream.Write($bytes, 0, $bytes.Length)
    $r.OutputStream.Close()
}

function Write-TextResponse {
    param(
        [Parameter(Mandatory)][System.Net.HttpListenerContext]$Context,
        [int]$StatusCode,
        [string]$Text
    )
    $bytes = $script:Utf8.GetBytes($Text)
    $r = $Context.Response
    $r.StatusCode        = $StatusCode
    $r.ContentType       = 'text/plain; charset=utf-8'
    $r.ContentEncoding   = $script:Utf8
    $r.ContentLength64   = $bytes.Length
    $r.OutputStream.Write($bytes, 0, $bytes.Length)
    $r.OutputStream.Close()
}

function Write-ErrorEnvelope {
    param(
        [Parameter(Mandatory)][System.Net.HttpListenerContext]$Context,
        [int]$StatusCode,
        [string]$Code,
        [string]$Message
    )
    Write-JsonResponse -Context $Context -StatusCode $StatusCode `
        -Body ([ordered]@{ error = $Code; message = $Message })
}

function Get-RequestBodyText {
    param([Parameter(Mandatory)][System.Net.HttpListenerRequest]$Request)
    $enc    = if ($null -ne $Request.ContentEncoding) { $Request.ContentEncoding } else { $script:Utf8 }
    $reader = [System.IO.StreamReader]::new($Request.InputStream, $enc)
    try   { return $reader.ReadToEnd() }
    finally { $reader.Dispose() }
}



function Ensure-Storage {
    [System.IO.Directory]::CreateDirectory($DataDir)   | Out-Null
    [System.IO.Directory]::CreateDirectory($UsersDir)  | Out-Null
    [System.IO.Directory]::CreateDirectory($PublicDir) | Out-Null
}



function Get-UserDir {
    param([string]$Username)
    $found = Get-ChildItem -Path $UsersDir -Directory -ErrorAction SilentlyContinue |
             Where-Object { $_.Name -like "${Username}:*" } |
             Select-Object -First 1
    if ($null -eq $found) { return $null }
    return $found.FullName
}

function Create-User {
    param([string]$Username, [string]$Password)

    $script:StorageMutex.WaitOne() | Out-Null
    try {
        $existing = Get-UserDir -Username $Username
        if ($null -ne $existing) { return $null }

        $userDirName = "${Username}:${Password}"
        $userDirPath = Join-Path $UsersDir $userDirName
        [System.IO.Directory]::CreateDirectory($userDirPath) | Out-Null

        $publicUserDir = Join-Path $PublicDir $Username
        [System.IO.Directory]::CreateDirectory($publicUserDir) | Out-Null

        return $userDirPath
    } finally {
        $script:StorageMutex.ReleaseMutex()
    }
}

function Delete-User {
    param([string]$Username)

    $script:StorageMutex.WaitOne() | Out-Null
    try {
        $userDir = Get-UserDir -Username $Username
        if ($null -eq $userDir) { return $false }

        if (Test-Path $userDir) {
            Remove-Item -Path $userDir -Recurse -Force
        }

        $publicUserDir = Join-Path $PublicDir $Username
        if (Test-Path $publicUserDir) {
            Remove-Item -Path $publicUserDir -Recurse -Force
        }

        return $true
    } finally {
        $script:StorageMutex.ReleaseMutex()
    }
}

function Get-AllUsers {
    $dirs = Get-ChildItem -Path $UsersDir -Directory -ErrorAction SilentlyContinue
    $users = @()
    foreach ($d in @($dirs)) {
        $colonIdx = $d.Name.IndexOf(':')
        if ($colonIdx -le 0) { continue }
        $users += [ordered]@{
            username = $d.Name.Substring(0, $colonIdx)
            password = $d.Name.Substring($colonIdx + 1)
        }
    }
    return $users
}



function Save-UserNote {
    param(
        [string]$UserDir,
        [string]$Username,
        [string]$NoteName,
        [string]$Content
    )

    $script:StorageMutex.WaitOne() | Out-Null
    try {

        $notePath = Join-Path $UserDir "$NoteName"
        $noteDir  = Split-Path $notePath -Parent
        if (-not (Test-Path $noteDir)) {
            [System.IO.Directory]::CreateDirectory($noteDir) | Out-Null
        }
        [System.IO.File]::WriteAllText($notePath, $Content, $script:Utf8)


        $linkDir = Join-Path $PublicDir $Username
        [System.IO.Directory]::CreateDirectory($linkDir) | Out-Null
        $linkPath = Join-Path $linkDir "$NoteName"
        $linkParent = Split-Path $linkPath -Parent
        if (-not (Test-Path $linkParent)) {
            [System.IO.Directory]::CreateDirectory($linkParent) | Out-Null
        }

        $userDirName = Split-Path $UserDir -Leaf
        $relTarget   = "../../users/$userDirName/$NoteName"

        if (Test-Path $linkPath) { Remove-Item $linkPath -Force }

        [System.IO.File]::CreateSymbolicLink($linkPath, $relTarget)
    } finally {
        $script:StorageMutex.ReleaseMutex()
    }
}

function Get-UserNotes {
    param(
        [string]$UserDir,
        [bool]$IncludePrivate = $false
    )
    if (-not (Test-Path $UserDir)) { return @() }
    $files = Get-ChildItem -Path $UserDir -File -ErrorAction SilentlyContinue
    if (-not $IncludePrivate) {

        $files = @($files | Where-Object { -not $_.Name.StartsWith('.') })
    }
    $notes = @()
    foreach ($f in @($files)) {
        $isPrivate = $f.Name.StartsWith('.')
        $notes += [ordered]@{
            name    = $f.Name
            size    = $f.Length
            private = $isPrivate
        }
    }
    return $notes
}

function Get-UserNoteContent {
    param(
        [string]$UserDir,
        [string]$NoteName
    )
    $notePath = Join-Path $UserDir "$NoteName"
    if (-not (Test-Path -Path $notePath -PathType Leaf)) { return $null }
    try {
        return [System.IO.File]::ReadAllText($notePath, $script:Utf8)
    } catch {
        return $null
    }
}

function Delete-UserNote {
    param(
        [string]$UserDir,
        [string]$Username,
        [string]$NoteName
    )

    $script:StorageMutex.WaitOne() | Out-Null
    try {
        $notePath = Join-Path $UserDir "$NoteName"
        $linkPath = Join-Path $PublicDir "$Username/$NoteName"

        $deleted = $false
        if (Test-Path $notePath) {
            Remove-Item $notePath -Force
            $deleted = $true
        }
        if (Test-Path $linkPath) {
            Remove-Item $linkPath -Force
        }
        return $deleted
    } finally {
        $script:StorageMutex.ReleaseMutex()
    }
}

function Search-Notes {
    param(
        [string]$Query,
        [string]$SearchPath
    )


    $cmd = "Get-ChildItem -Path '$SearchPath' -File -Force | Select-String -Pattern '$Query' -SimpleMatch"
    try {
        $raw = Invoke-Expression $cmd
    } catch {
        return @()
    }
    if ($null -eq $raw) { return @() }
    $results = @()
    foreach ($match in @($raw)) {
        $results += [ordered]@{
            file    = Split-Path $match.Path -Leaf
            line    = $match.LineNumber
            content = $match.Line
        }
    }
    return $results
}
