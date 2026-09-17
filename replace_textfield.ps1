$files = @(
    "app\src\main\java\com\nova\iptv\ui\guide\GuideScreen.kt",
    "app\src\main\java\com\nova\iptv\ui\home\ChannelVirtualGroupsDialog.kt",
    "app\src\main\java\com\nova\iptv\ui\home\HomeScreen.kt",
    "app\src\main\java\com\nova\iptv\ui\home\HomeVodToolbar.kt",
    "app\src\main\java\com\nova\iptv\ui\multiview\MultiViewScreen.kt",
    "app\src\main\java\com\nova\iptv\ui\multiview\MultiViewViewModel.kt",
    "app\src\main\java\com\nova\iptv\ui\playlist\AddPlaylistScreen.kt",
    "app\src\main\java\com\nova\iptv\ui\playlist\LocalMediaBrowser.kt",
    "app\src\main\java\com\nova\iptv\ui\recordings\ManualRecordingDialog.kt",
    "app\src\main\java\com\nova\iptv\ui\search\SearchScreen.kt",
    "app\src\main\java\com\nova\iptv\ui\settings\SettingsComponents.kt"
)

foreach ($file in $files) {
    if (Test-Path $file) {
        $content = Get-Content $file -Raw
        $content = $content -replace 'import androidx\.compose\.foundation\.text\.BasicTextField', 'import com.nova.iptv.ui.components.TvTextField'
        $content = $content -replace 'androidx\.compose\.foundation\.text\.BasicTextField\(', 'TvTextField('
        $content = $content -replace 'BasicTextField\(', 'TvTextField('
        Set-Content -Path $file -Value $content -Encoding UTF8
    }
}
