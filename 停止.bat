@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo ==========================================
echo  电商秒杀系统 一键停止（原生版）
echo ==========================================

echo [1/3] 停止应用（java 进程）...
powershell -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | Where-Object { $_.CommandLine -like '*shop-0.0.1-SNAPSHOT*' } | ForEach-Object { Stop-Process -Id $_.ProcessId -Force; Write-Host ('     已停止 java PID=' + $_.ProcessId) }" 2>nul
echo      应用已停止

echo [2/3] Redis 保持运行（如需停止请执行下方命令）
echo      "D:\dev\redis\redis-cli.exe" shutdown

echo [3/3] MySQL 保持运行（如需停止请执行: net stop MySQL80）
echo.
echo 说明: 中间件默认不随脚本停止，避免下次启动等待。
echo       如需彻底关闭请手动执行上面的命令。
echo.
pause
