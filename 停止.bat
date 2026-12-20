@echo off
chcp 65001 >nul
cd /d "%~dp0"
set "DOCKER_BIN=C:\Users\qq243\AppData\Local\Programs\DockerDesktop\resources\bin"
if exist "%DOCKER_BIN%" set "PATH=%DOCKER_BIN%;%PATH%"

echo 正在停止应用...
for /f "tokens=5" %%a in ('netstat -ano ^| findstr ":8080" ^| findstr "LISTENING"') do taskkill /F /PID %%a >nul 2>&1

echo 正在停止中间件容器...
docker compose stop

echo 已停止。数据保留在 Docker 卷 shop_shop-mysql-data 中，下次启动数据仍在。
pause
