$content = Get-Content "app\src\main\java\com\nova\iptv\ui\multiview\MultiViewScreen.kt" -Raw
$lines = $content -split "`r`n"
if ($lines.Length -eq 1) { $lines = $content -split "`n" }

$imports = @()
$vmLines = @()
$screenLines = @()

$inVm = $false

foreach ($line in $lines) {
    if ($line.StartsWith("package") -or $line.StartsWith("import ")) {
        $imports += $line
    }
    
    if ($line -match "^@HiltViewModel") {
        $inVm = $true
    }
    
    if ($inVm) {
        $vmLines += $line
        if ($line -match "^}") {
            $inVm = $false
        }
    } else {
        $screenLines += $line
    }
}

$vmContent = $imports -join "`r`n"
$vmContent += "`r`n`r`n"
$vmContent += $vmLines -join "`r`n"

$screenContent = $screenLines -join "`r`n"

Set-Content -Path "app\src\main\java\com\nova\iptv\ui\multiview\MultiViewViewModel.kt" -Value $vmContent -Encoding UTF8
Set-Content -Path "app\src\main\java\com\nova\iptv\ui\multiview\MultiViewScreen.kt" -Value $screenContent -Encoding UTF8
