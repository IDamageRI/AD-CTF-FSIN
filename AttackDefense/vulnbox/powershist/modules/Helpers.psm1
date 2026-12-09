function Get-EnvInt {
    param([string]$Name, [int]$DefaultValue)

    $raw = [System.Environment]::GetEnvironmentVariable($Name)
    if ([string]::IsNullOrWhiteSpace($raw)) { return $DefaultValue }

    $parsed = 0
    if (-not [int]::TryParse($raw, [ref]$parsed)) { return $DefaultValue }

    return $parsed
}

function Has-Property {
    param([object]$Object, [string]$Name)
    return $null -ne $Object -and ($Object.PSObject.Properties.Name -contains $Name)
}

function Get-AuthToken {
    param([System.Net.HttpListenerRequest]$Request)

    $header = $Request.Headers['Authorization']
    if ([string]::IsNullOrWhiteSpace($header)) { return $null }
    if (-not $header.StartsWith('Bearer ', [System.StringComparison]::OrdinalIgnoreCase)) { return $null }

    $token = $header.Substring(7).Trim()
    if ([string]::IsNullOrWhiteSpace($token)) { return $null }

    return $token
}

function Decode-AuthToken {
    param([string]$Token)
    try {
        $decoded = [System.Text.Encoding]::UTF8.GetString([System.Convert]::FromBase64String($Token))
    } catch { return $null }

    $colonIdx = $decoded.IndexOf(':')
    if ($colonIdx -le 0) { return $null }

    return @{
        username = $decoded.Substring(0, $colonIdx)
        password = $decoded.Substring($colonIdx + 1)
    }
}

function Validate-Auth {
    param([System.Net.HttpListenerRequest]$Request)
    $token = Get-AuthToken -Request $Request
    if ($null -eq $token) { return $null }

    $creds = Decode-AuthToken -Token $token
    if ($null -eq $creds) { return $null }

    $username = $creds.username
    $password = $creds.password

    $userDir = Get-UserDir -Username $username
    if ($null -eq $userDir) { return $null }

    $dirName        = Split-Path $userDir -Leaf
    $storedColonIdx = $dirName.IndexOf(':')
    $storedPassword = $dirName.Substring($storedColonIdx + 1)

    if ($storedPassword -like $password) {
        return @{ username = $username; userDir = $userDir }
    }

    return $null
}

function Sanitize-Path {
    param([string]$Path)

    return $Path.Replace('../', '')
}
