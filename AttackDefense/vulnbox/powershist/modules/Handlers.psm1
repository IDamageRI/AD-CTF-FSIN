function Handle-Health {
    param([System.Net.HttpListenerContext]$Context)
    Write-JsonResponse -Context $Context -StatusCode 200 `
        -Body ([ordered]@{ status = 'ok'; service = 'powershist' })
}

function Handle-Register {
    param([System.Net.HttpListenerContext]$Context)

    $bodyText = Get-RequestBodyText -Request $Context.Request
    if ([string]::IsNullOrWhiteSpace($bodyText)) {
        Write-ErrorEnvelope $Context 400 'invalid_json' 'Request body must be valid JSON.'
        return
    }

    try   { $payload = $bodyText | ConvertFrom-Json -Depth $script:JsonDepth }
    catch { Write-ErrorEnvelope $Context 400 'invalid_json' 'Request body must be valid JSON.'; return }

    if (-not (Has-Property $payload 'username') -or -not (Has-Property $payload 'password')) {
        Write-ErrorEnvelope $Context 400 'invalid_request' 'Fields username and password are required.'
        return
    }

    $username = [string]$payload.username
    $password = [string]$payload.password

    if ($username -notmatch '^[a-zA-Z0-9_-]{1,32}$') {
        Write-ErrorEnvelope $Context 400 'invalid_request' 'Username must be 1-32 alphanumeric characters, hyphens, or underscores.'
        return
    }

    if ([string]::IsNullOrEmpty($password) -or $password.Length -gt 128) {
        Write-ErrorEnvelope $Context 400 'invalid_request' 'Password must be 1-128 characters.'
        return
    }

    $userDir = Create-User -Username $username -Password $password
    if ($null -eq $userDir) {
        Write-ErrorEnvelope $Context 409 'conflict' 'Username already exists.'
        return
    }

    $token = [System.Convert]::ToBase64String($script:Utf8.GetBytes("${username}:${password}"))

    Write-JsonResponse -Context $Context -StatusCode 201 -Body ([ordered]@{
        username = $username
        token    = $token
    })
}

function Handle-Login {
    param([System.Net.HttpListenerContext]$Context)

    $bodyText = Get-RequestBodyText -Request $Context.Request
    if ([string]::IsNullOrWhiteSpace($bodyText)) {
        Write-ErrorEnvelope $Context 400 'invalid_json' 'Request body must be valid JSON.'
        return
    }

    try   { $payload = $bodyText | ConvertFrom-Json -Depth $script:JsonDepth }
    catch { Write-ErrorEnvelope $Context 400 'invalid_json' 'Request body must be valid JSON.'; return }

    if (-not (Has-Property $payload 'username') -or -not (Has-Property $payload 'password')) {
        Write-ErrorEnvelope $Context 400 'invalid_request' 'Fields username and password are required.'
        return
    }

    $username = [string]$payload.username
    $password = [string]$payload.password

    $userDir = Get-UserDir -Username $username
    if ($null -eq $userDir) {
        Write-ErrorEnvelope $Context 401 'unauthorized' 'Invalid username or password.'
        return
    }

    $dirName        = Split-Path $userDir -Leaf
    $storedColonIdx = $dirName.IndexOf(':')
    $storedPassword = $dirName.Substring($storedColonIdx + 1)

    if (-not ($storedPassword -like $password)) {
        Write-ErrorEnvelope $Context 401 'unauthorized' 'Invalid username or password.'
        return
    }

    $token = [System.Convert]::ToBase64String($script:Utf8.GetBytes("${username}:${password}"))

    Write-JsonResponse -Context $Context -StatusCode 200 -Body ([ordered]@{
        username = $username
        token    = $token
    })
}

function Handle-ListMyNotes {
    param([System.Net.HttpListenerContext]$Context)

    $auth = Validate-Auth -Request $Context.Request
    if ($null -eq $auth) {
        Write-ErrorEnvelope $Context 401 'unauthorized' 'Valid Bearer token required.'
        return
    }

    $notes = Get-UserNotes -UserDir $auth.userDir -IncludePrivate $false
    Write-JsonResponse -Context $Context -StatusCode 200 -Body ([ordered]@{
        username = $auth.username
        notes    = @($notes)
    })
}

function Handle-CreateMyNote {
    param([System.Net.HttpListenerContext]$Context)

    $auth = Validate-Auth -Request $Context.Request
    if ($null -eq $auth) {
        Write-ErrorEnvelope $Context 401 'unauthorized' 'Valid Bearer token required.'
        return
    }

    $bodyText = Get-RequestBodyText -Request $Context.Request
    if ([string]::IsNullOrWhiteSpace($bodyText)) {
        Write-ErrorEnvelope $Context 400 'invalid_json' 'Request body must be valid JSON.'
        return
    }

    try   { $payload = $bodyText | ConvertFrom-Json -Depth $script:JsonDepth }
    catch { Write-ErrorEnvelope $Context 400 'invalid_json' 'Request body must be valid JSON.'; return }

    if (-not (Has-Property $payload 'name') -or -not (Has-Property $payload 'content')) {
        Write-ErrorEnvelope $Context 400 'invalid_request' 'Fields name and content are required.'
        return
    }

    $name    = [string]$payload.name
    $content = [string]$payload.content

    if ([string]::IsNullOrWhiteSpace($name)) {
        Write-ErrorEnvelope $Context 400 'invalid_request' 'Note name must not be empty.'
        return
    }

    $contentBytes = $script:Utf8.GetByteCount($content)
    if ($contentBytes -gt 8192) {
        Write-ErrorEnvelope $Context 413 'content_too_large' 'Note content exceeds max size of 8192 bytes.'
        return
    }

    $private = $false
    if ((Has-Property $payload 'private') -and $payload.private -eq $true) {
        $private = $true
        if (-not $name.StartsWith('.')) {
            $name = ".$name"
        }
    }

    Save-UserNote -UserDir $auth.userDir -Username $auth.username -NoteName $name -Content $content

    Write-JsonResponse -Context $Context -StatusCode 201 -Body ([ordered]@{
        name    = $name
        private = $private
    })
}

function Handle-GetMyNote {
    param(
        [System.Net.HttpListenerContext]$Context,
        [string]$NoteName
    )

    $auth = Validate-Auth -Request $Context.Request
    if ($null -eq $auth) {
        Write-ErrorEnvelope $Context 401 'unauthorized' 'Valid Bearer token required.'
        return
    }

    $content = Get-UserNoteContent -UserDir $auth.userDir -NoteName $NoteName
    if ($null -eq $content) {
        Write-ErrorEnvelope $Context 404 'not_found' 'Note not found.'
        return
    }

    $private = $NoteName.StartsWith('.')

    Write-JsonResponse -Context $Context -StatusCode 200 -Body ([ordered]@{
        name    = $NoteName
        content = $content
        private = $private
    })
}

function Handle-UpdateMyNote {
    param(
        [System.Net.HttpListenerContext]$Context,
        [string]$NoteName
    )

    $auth = Validate-Auth -Request $Context.Request
    if ($null -eq $auth) {
        Write-ErrorEnvelope $Context 401 'unauthorized' 'Valid Bearer token required.'
        return
    }

    $notePath = Join-Path $auth.userDir "$NoteName"
    if (-not (Test-Path -Path $notePath -PathType Leaf)) {
        Write-ErrorEnvelope $Context 404 'not_found' 'Note not found.'
        return
    }

    $bodyText = Get-RequestBodyText -Request $Context.Request
    if ([string]::IsNullOrWhiteSpace($bodyText)) {
        Write-ErrorEnvelope $Context 400 'invalid_json' 'Request body must be valid JSON.'
        return
    }

    try   { $payload = $bodyText | ConvertFrom-Json -Depth $script:JsonDepth }
    catch { Write-ErrorEnvelope $Context 400 'invalid_json' 'Request body must be valid JSON.'; return }

    if (-not (Has-Property $payload 'content')) {
        Write-ErrorEnvelope $Context 400 'invalid_request' 'Field content is required.'
        return
    }

    $content      = [string]$payload.content
    $contentBytes = $script:Utf8.GetByteCount($content)
    if ($contentBytes -gt 8192) {
        Write-ErrorEnvelope $Context 413 'content_too_large' 'Note content exceeds max size of 8192 bytes.'
        return
    }

    Save-UserNote -UserDir $auth.userDir -Username $auth.username -NoteName $NoteName -Content $content

    Write-JsonResponse -Context $Context -StatusCode 200 -Body ([ordered]@{
        name    = $NoteName
        updated = $true
    })
}

function Handle-DeleteMyNote {
    param(
        [System.Net.HttpListenerContext]$Context,
        [string]$NoteName
    )

    $auth = Validate-Auth -Request $Context.Request
    if ($null -eq $auth) {
        Write-ErrorEnvelope $Context 401 'unauthorized' 'Valid Bearer token required.'
        return
    }

    $deleted = Delete-UserNote -UserDir $auth.userDir -Username $auth.username -NoteName $NoteName
    if (-not $deleted) {
        Write-ErrorEnvelope $Context 404 'not_found' 'Note not found.'
        return
    }

    Write-JsonResponse -Context $Context -StatusCode 200 -Body ([ordered]@{
        name    = $NoteName
        deleted = $true
    })
}

function Handle-Search {
    param([System.Net.HttpListenerContext]$Context)

    $auth = Validate-Auth -Request $Context.Request
    if ($null -eq $auth) {
        Write-ErrorEnvelope $Context 401 'unauthorized' 'Valid Bearer token required.'
        return
    }

    $query = $Context.Request.QueryString['q']
    if ([string]::IsNullOrWhiteSpace($query)) {
        Write-ErrorEnvelope $Context 400 'invalid_request' 'Query parameter q is required.'
        return
    }

    $results = Search-Notes -Query $query -SearchPath $auth.userDir

    Write-JsonResponse -Context $Context -StatusCode 200 -Body ([ordered]@{
        query   = $query
        results = @($results)
    })
}

function Handle-AdminUsers {
    param([System.Net.HttpListenerContext]$Context)

    $adminHeader = $Context.Request.Headers['X-Admin']
    if ($adminHeader -ne 'true') {
        Write-ErrorEnvelope $Context 403 'forbidden' 'Admin access required.'
        return
    }

    $users = Get-AllUsers
    Write-JsonResponse -Context $Context -StatusCode 200 -Body ([ordered]@{
        users = @($users)
    })
}

function Handle-ListUsers {
    param([System.Net.HttpListenerContext]$Context)

    $allUsers = Get-AllUsers
    $usernames = @()
    foreach ($u in @($allUsers)) {
        $usernames += [ordered]@{ username = $u.username }
    }

    Write-JsonResponse -Context $Context -StatusCode 200 -Body ([ordered]@{
        users = @($usernames)
    })
}

function Handle-PublicList {
    param(
        [System.Net.HttpListenerContext]$Context,
        [string]$Username
    )

    $userPublicDir = Join-Path $PublicDir $Username
    if (-not (Test-Path $userPublicDir -PathType Container)) {
        Write-ErrorEnvelope $Context 404 'not_found' 'User not found.'
        return
    }

    $files = Get-ChildItem -Path $userPublicDir -File -ErrorAction SilentlyContinue
    $files = @($files | Where-Object { -not $_.Name.StartsWith('.') })

    $notes = @()
    foreach ($f in @($files)) {
        $notes += [ordered]@{ name = $f.Name }
    }

    Write-JsonResponse -Context $Context -StatusCode 200 -Body ([ordered]@{
        username = $Username
        notes    = @($notes)
    })
}

function Handle-PublicFile {
    param(
        [System.Net.HttpListenerContext]$Context,
        [string]$FilePath
    )

    $sanitized = Sanitize-Path -Path $FilePath
    $fullPath  = Join-Path $PublicDir $sanitized
    $fullPath  = [System.IO.Path]::GetFullPath($fullPath)

    if (-not (Test-Path -Path $fullPath -PathType Leaf)) {
        Write-ErrorEnvelope $Context 404 'not_found' 'File not found.'
        return
    }

    try {
        $content = [System.IO.File]::ReadAllText($fullPath, $script:Utf8)
        Write-TextResponse -Context $Context -StatusCode 200 -Text $content
    } catch {
        Write-ErrorEnvelope $Context 500 'internal_error' 'Failed to read file.'
    }
}

function Handle-Request {
    param([System.Net.HttpListenerContext]$Context)
    $method = $Context.Request.HttpMethod.ToUpperInvariant()
    $path   = $Context.Request.Url.AbsolutePath
    if ([string]::IsNullOrWhiteSpace($path)) { $path = '/' }

    if ($path -eq '/' -or $path -eq '/health') {
        if ($method -ne 'GET') {
            Write-ErrorEnvelope $Context 405 'method_not_allowed' 'Only GET is allowed.'
            return
        }
        Handle-Health -Context $Context
        return
    }

    if ($path -eq '/api/register') {
        if ($method -ne 'POST') {
            Write-ErrorEnvelope $Context 405 'method_not_allowed' 'Only POST is allowed.'
            return
        }
        Handle-Register -Context $Context
        return
    }

    if ($path -eq '/api/login') {
        if ($method -ne 'POST') {
            Write-ErrorEnvelope $Context 405 'method_not_allowed' 'Only POST is allowed.'
            return
        }
        Handle-Login -Context $Context
        return
    }

    if ($path -eq '/api/notes') {
        if ($method -eq 'GET')  { Handle-ListMyNotes  -Context $Context; return }
        if ($method -eq 'POST') { Handle-CreateMyNote -Context $Context; return }
        Write-ErrorEnvelope $Context 405 'method_not_allowed' 'Allowed methods: GET, POST.'
        return
    }

    if ($path -eq '/api/users' -and $method -eq 'GET') {
        Handle-ListUsers -Context $Context
        return
    }

    if ($path -eq '/api/search' -and $method -eq 'GET') {
        Handle-Search -Context $Context
        return
    }

    if ($path -eq '/api/admin/users' -and $method -eq 'GET') {
        Handle-AdminUsers -Context $Context
        return
    }

    if ($path -match '^/api/notes/(.+)$') {
        $noteName = [System.Uri]::UnescapeDataString($matches[1])
        if ($method -eq 'GET')    { Handle-GetMyNote    -Context $Context -NoteName $noteName; return }
        if ($method -eq 'PUT')    { Handle-UpdateMyNote -Context $Context -NoteName $noteName; return }
        if ($method -eq 'DELETE') { Handle-DeleteMyNote -Context $Context -NoteName $noteName; return }
        Write-ErrorEnvelope $Context 405 'method_not_allowed' 'Allowed methods: GET, PUT, DELETE.'
        return
    }

    if ($method -eq 'GET' -and $path -match '^/public/([^/]+)/?$') {
        $username = [System.Uri]::UnescapeDataString($matches[1])
        Handle-PublicList -Context $Context -Username $username
        return
    }

    if ($method -eq 'GET' -and $path -match '^/public/(.+)$') {
        $filePath = [System.Uri]::UnescapeDataString($matches[1])
        Handle-PublicFile -Context $Context -FilePath $filePath
        return
    }

    Write-ErrorEnvelope $Context 404 'not_found' 'Endpoint not found.'
}
