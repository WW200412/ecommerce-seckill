@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo ==========================================
echo  电商秒杀系统 一键启动
echo ==========================================

set "DOCKER_BIN=C:\Users\qq243\AppData\Local\Programs\DockerDesktop\resources\bin"
if exist "%DOCKER_BIN%" set "PATH=%DOCKER_BIN%;%PATH%"

echo [1/3] 检查 Docker 引擎...
docker info >nul 2>&1
if errorlevel 1 (
    echo      Docker 未运行，正在启动 Docker Desktop...
    start "" "C:\Users\qq243\AppData\Local\Programs\DockerDesktop\Docker Desktop.exe"
    :waitdocker
    timeout /t 5 >nul
    docker info >nul 2>&1
    if errorlevel 1 goto waitdocker
)
echo      Docker 就绪

echo [2/3] 启动 MySQL / Redis / RabbitMQ...
docker compose up -d
if errorlevel 1 (
    echo      中间件启动失败，请检查 Docker Desktop
    pause
    exit /b 1
)

echo      等待中间件健康检查（约 30 秒）...
:waitdb
timeout /t 5 >nul
docker ps --format "{{.Names}} {{.Status}}" | findstr /i "health: starting" >nul
if not errorlevel 1 goto waitdb
echo      中间件已就绪

echo [3/3] 启动应用（窗口保持打开，关闭即停止服务）...
echo.
echo      访问地址: http://localhost:8080
echo      演示账号: admin / admin123
echo      RabbitMQ 管理台: http://localhost:15672 (guest/guest)
echo.

set "JAVA_EXE=java"
if exist "D:\Java\bin\java.exe" set "JAVA_EXE=D:\Java\bin\java.exe"
"%JAVA_EXE%" -jar target\shop-0.0.1-SNAPSHOT.jar
pause
