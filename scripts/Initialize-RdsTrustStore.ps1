param (
    [ValidatePattern('^[a-z0-9-]+$')]
    [string]$Region = 'ap-northeast-2'
)

$ErrorActionPreference = 'Stop'
$keytool = if ($env:JAVA_HOME) {
    Join-Path $env:JAVA_HOME 'bin/keytool'
} else {
    (Get-Command keytool -ErrorAction Stop).Source
}

$url = "https://truststore.pki.rds.amazonaws.com/$Region/$Region-bundle.pem"
$client = New-Object System.Net.WebClient
try {
    $bundle = $client.DownloadString($url)
} finally {
    $client.Dispose()
}

$certDir = Join-Path (Split-Path $PSScriptRoot) 'certs'
$null = New-Item -ItemType Directory -Path $certDir -Force
$store = Join-Path $certDir 'rds-truststore.p12'
$stagingStore = Join-Path $certDir ("rds-{0}.p12" -f [guid]::NewGuid())
$blocks = [regex]::Matches($bundle, '(?s)-----BEGIN CERTIFICATE-----(.*?)-----END CERTIFICATE-----')
$count = 0
try {
    foreach ($block in $blocks) {
        $der = [Convert]::FromBase64String($block.Groups[1].Value)
        $cert = [System.Security.Cryptography.X509Certificates.X509Certificate2]::new($der)
        try {
            if ($cert.Subject -ne $cert.Issuer) { continue }
            # The store contains public CA roots only. Its password matches .env.example.
            $block.Value | & $keytool -importcert -noprompt -alias $cert.Thumbprint -storetype PKCS12 -keystore $stagingStore -storepass changeit
            if ($LASTEXITCODE -ne 0) { throw "keytool failed for $($cert.Subject)" }
            $count++
        } finally {
            $cert.Dispose()
        }
    }
    if ($count -eq 0) { throw "No root certificates found in $url" }
    Move-Item -LiteralPath $stagingStore -Destination $store -Force
    Write-Output "Imported $count RDS root certificates for $Region into $store"
} finally {
    if (Test-Path -LiteralPath $stagingStore) {
        Remove-Item -LiteralPath $stagingStore
    }
}
