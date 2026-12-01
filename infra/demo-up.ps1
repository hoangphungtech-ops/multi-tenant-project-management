$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$ProjectDir = (Get-Location).Path
$RepoDir = Join-Path $ProjectDir "multi-tenant-project-management"
$InfraDir = Join-Path $RepoDir "infra"
$FrontendDir = Join-Path $RepoDir "frontend"
$BackendJar = Join-Path $RepoDir "backend-core-api\target\backend-core-api-1.0.0.jar"

Write-Host "======================================================================" -ForegroundColor Cyan
Write-Host "  KHOI TAO TRON BO MICROSOFT AZURE DE DEMO / QUAY VIDEO" -ForegroundColor Cyan
Write-Host "  (32 Tai nguyen + Java API Live + HTTPS Static Web App)" -ForegroundColor Cyan
Write-Host "======================================================================" -ForegroundColor Cyan
Write-Host "  - Thoi gian dung: ~10 - 14 phut (nen bam truoc gio bao cao 20 phut)"
Write-Host "  - Chi phi uoc tinh: ~`$0.10 - `$0.25 cho 1 gio chay"
Write-Host "  - NHO CHAY '2_XOA_SACH_AZURE_SAU_DEMO.bat' NGAY SAU KHI XONG!" -ForegroundColor Yellow
Write-Host "======================================================================" -ForegroundColor Cyan
Write-Host ""

try {
    $confirm = Read-Host "Ban co chac chan muon BAT Azure ngay bay gio khong? (Y/N)"
    if ($confirm.Trim().ToUpper() -ne "Y") {
        Write-Host "Da huy. Khong co tai nguyen nao duoc tao." -ForegroundColor Yellow
        return
    }

    Write-Host "`n[1/5] Kiem tra dang nhap Azure CLI..." -ForegroundColor Green
    $ErrorActionPreference = "Continue"
    az account show *> $null
    $azOk = ($LASTEXITCODE -eq 0)
    $ErrorActionPreference = "Stop"

    if (-not $azOk) {
        Write-Host "Phien Azure da het han, vui long dang nhap theo ma ben duoi:" -ForegroundColor Yellow
        az login --use-device-code
        if ($LASTEXITCODE -ne 0) { throw "Dang nhap Azure that bai!" }
    }
    az account show --query "{Subscription:name, Id:id, User:user.name}" -o table

    Write-Host "`n[2/5] Khoi tao 32 tai nguyen Azure bang Terraform..." -ForegroundColor Green
    terraform -chdir="$InfraDir" init -upgrade=false
    if ($LASTEXITCODE -ne 0) { throw "Terraform init that bai!" }

    $ErrorActionPreference = "Continue"
    terraform -chdir="$InfraDir" apply -auto-approve
    $tfCode = $LASTEXITCODE
    $ErrorActionPreference = "Stop"

    if ($tfCode -ne 0) {
        Write-Host "`n[2b/5] Phat hien cap nhat CORS App Service lan dau -> tu dong chay Luot 2..." -ForegroundColor Yellow
        terraform -chdir="$InfraDir" apply -auto-approve
        if ($LASTEXITCODE -ne 0) { throw "Terraform apply luot 2 that bai! Xem log chi tiet o tren." }
    }

    Write-Host "`n[3/5] Lay thong tin Resource Group, cho phep PGCRYPTO & Deploy Java API..." -ForegroundColor Green
    $rgName = (terraform -chdir="$InfraDir" output -raw resource_group_name).Trim()
    $feUrl  = (terraform -chdir="$InfraDir" output -raw frontend_https_url).Trim()
    $apiUrl = (terraform -chdir="$InfraDir" output -raw api_https_url).Trim()
    $subId  = (az account show --query id -o tsv).Trim()

    $pgName  = (az postgres flexible-server list -g $rgName --query "[0].name" -o tsv).Trim()
    $apiName = (az webapp list -g $rgName --query "[?contains(name, '-api-')].name | [0]" -o tsv).Trim()

    if ($pgName) {
        Write-Host "  Bat extension PGCRYPTO tren $pgName..." -ForegroundColor White
        az postgres flexible-server parameter set -g $rgName -s $pgName --name azure.extensions --value PGCRYPTO --output none
    }

    if ($apiName -and (Test-Path -LiteralPath $BackendJar)) {
        Write-Host "  Dang day backend-core-api-1.0.0.jar len $apiName (~2 phut)..." -ForegroundColor White
        $tmpJar = Join-Path $env:TEMP "mtpm-backend-core-api.jar"
        Copy-Item -LiteralPath $BackendJar -Destination $tmpJar -Force
        az webapp deploy -g $rgName -n $apiName --src-path $tmpJar --type jar --clean true --async true --output none
        Write-Host "  Da kich hoat deploy Java API (se san sang sau ~45-60 giay)." -ForegroundColor Green
    } else {
        Write-Host "  [Bo qua] Khong tim thay file JAR tai $BackendJar." -ForegroundColor Yellow
    }

    Write-Host "`n[4/5] Day Frontend len Azure Static Web Apps (ho tro Demo Mock API, giu Git sach)..." -ForegroundColor Green
    $swaName = (az staticwebapp list -g $rgName --query "[0].name" -o tsv).Trim()
    $swaToken = (az staticwebapp secrets list --name $swaName --resource-group $rgName --query "properties.apiKey" -o tsv).Trim()

    $utf8NoBom = New-Object System.Text.UTF8Encoding($false)
    $pubCfg = Join-Path $FrontendDir "public\staticwebapp.config.json"
    $distCfg = Join-Path $FrontendDir "dist\staticwebapp.config.json"
    $origCfg = [System.IO.File]::ReadAllText($pubCfg, $utf8NoBom)

    Push-Location -LiteralPath $FrontendDir
    try {
        if (-not (Test-Path "dist\index.html")) {
            npm run build -- --mode mock
        }
        $demoCfg = $origCfg.Replace("connect-src 'self'", "connect-src 'self' http://127.0.0.1:8080")
        [System.IO.File]::WriteAllText($distCfg, $demoCfg, $utf8NoBom)
        [System.IO.File]::WriteAllText($pubCfg, $demoCfg, $utf8NoBom)

        npx --yes @azure/static-web-apps-cli deploy ./dist --deployment-token $swaToken --env production
    } finally {
        # Luon khoi phuc file bao mat CSP chuan trong Git (khong BOM)
        [System.IO.File]::WriteAllText($pubCfg, $origCfg, $utf8NoBom)
        Pop-Location
    }

    $rgPortalUrl = "https://portal.azure.com/#resource/subscriptions/$subId/resourceGroups/$rgName/overview"
    $eduUrl      = "https://portal.azure.com/#view/Microsoft_Azure_Education/EducationMenuBlade/~/overview"
    $healthUrl   = "$apiUrl/actuator/health"
    $swaggerUrl  = "$apiUrl/swagger-ui/index.html"

    Write-Host "`n[5/5] HOAN TAT! DANG MO SAN TRINH DUYET..." -ForegroundColor Green
    Write-Host "======================================================================" -ForegroundColor Green
    Write-Host "  1. Resource Group : $rgPortalUrl"
    Write-Host "  2. Frontend HTTPS : $feUrl"
    Write-Host "  3. API Health DB  : $healthUrl"
    Write-Host "  4. API Swagger UI : $swaggerUrl"
    Write-Host "  5. Vi Sinh Vien   : $eduUrl"
    Write-Host "----------------------------------------------------------------------" -ForegroundColor Yellow
    Write-Host "  * DE THAO TAC DUOC TASKCLOUD TREN LINK HTTPS (muc 2):" -ForegroundColor Yellow
    Write-Host "    Hay nhay dup them file '3_BAT_MOCK_API_CHO_WEB.bat' roi bam Ctrl+F5!" -ForegroundColor Yellow
    Write-Host "======================================================================" -ForegroundColor Green

    Start-Process $rgPortalUrl
    Start-Process $feUrl
    Start-Process $healthUrl
    Start-Process $swaggerUrl
    Start-Process $eduUrl
} catch {
    Write-Host "`n[LOI]: $($_.Exception.Message)" -ForegroundColor Red
} finally {
    Write-Host ""
    Read-Host "Nhan Enter de dong cua so nay"
}
