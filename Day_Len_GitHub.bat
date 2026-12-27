@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo ============================================================
echo   DAY CODE YT CLEAN PRO LEN GITHUB
echo ============================================================
echo.
echo Buoc 1: Mo https://github.com/new va tao 1 repo trong (VD: yt-clean-pro)
echo Buoc 2: Dan link repo HTTPS vao ben duoi (VD: https://github.com/tenban/yt-clean-pro.git)
echo.
set /p "REPO_URL=Link repo GitHub: "
if "%REPO_URL%"=="" (
  echo [X] Ban chua nhap link repo.
  pause & exit /b 1
)
git remote remove origin 2>nul
git remote add origin "%REPO_URL%"
git push -u origin main
echo.
pause
