param([string]$BaseUrl = 'http://127.0.0.1:8080')
$ErrorActionPreference = 'Stop'
$cases = @(@{text='hello';expected='positive'},@{text='terrible awful';expected='negative'},@{text='meeting tomorrow';expected='neutral'})
foreach ($case in $cases) {
    $text = [uri]::EscapeDataString($case.text)
    $result = Invoke-RestMethod "$BaseUrl/api/sentiment?text=$text"
    if ($result.sentiment -ne $case.expected) { throw "Failed: $($case.text)" }
    Write-Host "PASS $($case.text) -> $($result.sentiment) [$($result.pod)]"
}
try { Invoke-RestMethod "$BaseUrl/api/sentiment?text=%20" | Out-Null; throw 'Expected HTTP 400' }
catch { if ($_.Exception.Response -and [int]$_.Exception.Response.StatusCode -eq 400) { Write-Host 'PASS invalid input -> HTTP 400' } else { throw } }
$pods = 1..30 | ForEach-Object { (Invoke-RestMethod "$BaseUrl/api/sentiment?text=hello").pod }
$pods | Group-Object | Select-Object Name,Count | Format-Table
