$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$ProjectDir = (Get-Location).Path
$InfraDir = Join-Path $ProjectDir "multi-tenant-project-management\infra"

Write-Host "======================================================================" -ForegroundColor Yellow
Write-Host "  DON DEP TOAN BO TAI NGUYEN AZURE VE `$0 (TERRAFORM DESTROY)" -ForegroundColor Yellow
Write-Host "======================================================================" -ForegroundColor Yellow
Write-Host ""

try {
    $confirm = Read-Host "Ban co chac chan muon XOA SACH 32 tai nguyen Azure ngay bay gio? (Y/N)"
    if ($confirm.Trim().ToUpper() -ne "Y") {
        Write-Host "Da huy xoa." -ForegroundColor Yellow
        return
    }

    Write-Host "`n[1/2] Dang chay terraform destroy -auto-approve..." -ForegroundColor Green
    terraform -chdir="$InfraDir" destroy -auto-approve
    if ($LASTEXITCODE -ne 0) { throw "Terraform destroy bao loi, hay xem dong do o tren." }

    Write-Host "`n[2/2] Xac minh danh sach Resource Group con lai tren Azure:" -ForegroundColor Green
    az group list -o table

    Write-Host "`n======================================================================" -ForegroundColor Green
    Write-Host "  NEU CHI CON 'NetworkWatcherRG' (HOAC TRONG) LA DA SACH 100% (`$0)!" -ForegroundColor Green
    Write-Host "======================================================================" -ForegroundColor Green
} catch {
    Write-Host "`n[LOI]: $($_.Exception.Message)" -ForegroundColor Red
} finally {
    Write-Host ""
    Read-Host "Nhan Enter de dong cua so nay"
}
