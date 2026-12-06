@echo off
chcp 65001 >nul
set "DIR=%~dp0"
if "%DIR:~-1%"=="\" set "DIR=%DIR:~0,-1%"

powershell -NoProfile -ExecutionPolicy Bypass -Command ^
  "$desk = [Environment]::GetFolderPath('Desktop');" ^
  "$ws = New-Object -ComObject WScript.Shell;" ^
  "$s1 = $ws.CreateShortcut($desk + '\YT Clean Pro.lnk');" ^
  "$s1.TargetPath = '%DIR%\yt-clean-pro.exe';" ^
  "$s1.WorkingDirectory = '%DIR%';" ^
  "$s1.IconLocation = '%DIR%\yt-clean.ico,0';" ^
  "$s1.Description = 'YouTube Desktop khong quang cao';" ^
  "$s1.Save();" ^
  "$s2 = $ws.CreateShortcut($desk + '\YT Music Clean.lnk');" ^
  "$s2.TargetPath = '%DIR%\yt-clean-pro.exe';" ^
  "$s2.Arguments = '--url https://music.youtube.com/';" ^
  "$s2.WorkingDirectory = '%DIR%';" ^
  "$s2.IconLocation = '%DIR%\yt-clean.ico,0';" ^
  "$s2.Description = 'YouTube Music khong quang cao';" ^
  "$s2.Save();"

echo.
echo [OK] Da tao xong 2 bieu tuong ngoai man hinh Desktop:
echo   - YT Clean Pro
echo   - YT Music Clean
echo.
pause
