<#
.SYNOPSIS
    Fix the nvm-windows "nodejs" junction after switching Node versions.

.DESCRIPTION
    The nvm root (E:\Development\Tools2\nvm) is NOT writable without admin
    rights, so "nvm use" cannot create a symbolic link. nvm deletes the old
    link first, then fails to recreate it, which leaves the "node" and "pnpm"
    commands missing from PATH.

    This script rebuilds the link as a Directory Junction instead. Junctions
    do NOT require SeCreateSymbolicLinkPrivilege, so they work as a normal
    user.

    It also activates pnpm 11 via corepack. The corepack package cache lives
    in the user profile (C:\Users\<user>\AppData\Local\node\corepack) and
    survives Node version switches.

    NOTE: Comments are intentionally in English. Windows PowerShell 5.1 reads
    .ps1 files as GBK by default; non-ASCII text in a UTF-8 file breaks the
    parser.

.EXAMPLE
    .\fix-nvm-link.ps1 -Version 24.16.0
    .\fix-nvm-link.ps1
#>
[CmdletBinding()]
param(
    # Target Node version. Omit to use the version nvm reports as current.
    [string]$Version
)

$ErrorActionPreference = 'Stop'

# nvm root and the link path (see nvm settings.txt)
$NvmRoot = 'E:\Development\Tools2\nvm'
$NvmLink = 'E:\Development\Tools2\nvm4w\nodejs'

# Fall back to the version nvm reports as current
if (-not $Version) {
    $current = (& "$NvmRoot\nvm.exe" current 2>$null | Select-Object -First 1)
    if (-not $current) {
        Write-Host '[ERROR] Cannot read the current nvm version. Pass -Version explicitly.' -ForegroundColor Red
        exit 1
    }
    $Version = ($current -replace '^v', '')
}

$TargetDir = Join-Path $NvmRoot "v$Version"

if (-not (Test-Path "$TargetDir\node.exe")) {
    Write-Host "[ERROR] Node version directory not found: $TargetDir" -ForegroundColor Red
    Write-Host "Run this first: nvm install $Version" -ForegroundColor Yellow
    exit 1
}

Write-Host "[INFO] Target version : v$Version" -ForegroundColor Cyan
Write-Host "[INFO] Target dir     : $TargetDir" -ForegroundColor Cyan

# Remove the old link. A Junction must be removed with rmdir, not Remove-Item.
if (Test-Path $NvmLink) {
    Write-Host '[INFO] Removing the old link...' -ForegroundColor Cyan
    cmd /c "rmdir `"$NvmLink`"" 2>$null | Out-Null
    if (Test-Path $NvmLink) {
        Remove-Item -LiteralPath $NvmLink -Force -Recurse -ErrorAction SilentlyContinue
    }
}

# Rebuild as a Junction (no admin rights required)
Write-Host '[INFO] Creating the Junction...' -ForegroundColor Cyan
New-Item -ItemType Junction -Path $NvmLink -Target $TargetDir | Out-Null

if (-not (Test-Path "$NvmLink\node.exe")) {
    Write-Host '[ERROR] Failed to create the junction.' -ForegroundColor Red
    exit 1
}

Write-Host "[OK] Link created : $NvmLink -> $TargetDir" -ForegroundColor Green

$nodeVersion = & "$NvmLink\node.exe" -v
Write-Host "[OK] Node version : $nodeVersion" -ForegroundColor Green

# Activate pnpm 11 through corepack
Write-Host '[INFO] Activating pnpm 11...' -ForegroundColor Cyan
$env:COREPACK_ENABLE_STRICT = '0'
try {
    & "$NvmLink\corepack.cmd" prepare pnpm@11.29.1 --activate 2>&1 | Out-Null
    Write-Host '[OK] pnpm 11 activated.' -ForegroundColor Green
} catch {
    Write-Host '[WARN] corepack activation failed. Run: corepack prepare pnpm@11.29.1 --activate' -ForegroundColor Yellow
}

Write-Host ''
Write-Host "Now you can run: nvm use $Version" -ForegroundColor Green
