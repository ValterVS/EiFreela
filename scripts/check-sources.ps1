# PowerShell 5.1+ no Windows ou PowerShell 7 no Linux.
[CmdletBinding()]
param([string]$OutputPath)
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false
$curl = if (Get-Command curl.exe -ErrorAction SilentlyContinue) { 'curl.exe' } else { 'curl' }
if (-not (Get-Command $curl -ErrorAction SilentlyContinue)) {
    throw 'Instale curl ou use o curl.exe incluído no Windows.'
}
$targets = @(
    @{ platform = '99Freelas'; url = 'https://www.99freelas.com.br/termos-de-uso' },
    @{ platform = '99Freelas'; url = 'https://www.99freelas.com.br/robots.txt' },
    @{ platform = 'Workana'; url = 'https://help.workana.com/hc/pt' },
    @{ platform = 'Workana'; url = 'https://www.workana.com/robots.txt' },
    @{ platform = 'Brave Search API'; url = 'https://api-dashboard.search.brave.com/app/documentation/web-search/get-started' },
    @{ platform = 'Google Programmable Search'; url = 'https://developers.google.com/custom-search/v1/overview' }
)
$discard = if ($env:OS -eq 'Windows_NT') { 'NUL' } else { '/dev/null' }
$rows = foreach ($target in $targets) {
    # HEAD sem credenciais, uma vez por URL. -q ignora configurações pessoais do curl.
    $stats = & $curl -q -s --head --connect-timeout 5 --max-time 10 --proto '=https' --output $discard --write-out '%{http_code} %{http_connect}' $target.url
    $exitCode = $LASTEXITCODE
    $codes = ([string]$stats).Trim() -split '\s+'
    $httpStatus = if ($codes.Count -ge 1 -and $codes[0] -match '^\d{3}$') { [int]$codes[0] } else { 0 }
    $connect = if ($codes.Count -eq 2 -and $codes[1] -match '^\d{3}$') { [int]$codes[1] } else { 0 }
    $outcome = if ($connect -ge 400) { 'PROXY_REJECTED' } elseif ($httpStatus -gt 0) { 'HTTP' } else {
        switch ($exitCode) {
            5 { 'PROXY_DNS' }
            6 { 'DNS' }
            7 { 'CONNECTIVITY' }
            28 { 'TIMEOUT' }
            35 { 'TLS' }
            60 { 'TLS_VERIFICATION' }
            56 { 'TRANSFER' }
            default { 'CURL_ERROR' }
        }
    }
    [pscustomobject]@{ dateUtc = [DateTime]::UtcNow.ToString('o'); platform = $target.platform;
        url = $target.url; result = $outcome; httpStatus = $httpStatus; proxyConnectStatus = $connect; curlExit = $exitCode;
        limitation = 'HEAD sem redirecionamento. A resposta não comprova API, feed, licença ou autorização de coleta.' }
}
$report = ConvertTo-Json -InputObject @($rows) -Depth 3
if ($OutputPath) { $report | Set-Content -LiteralPath $OutputPath -Encoding UTF8 }
$report
