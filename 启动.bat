@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo ==========================================
echo  电商秒杀系统 一键启动（原生版，无需 Docker）
echo ==========================================

echo [1/4] 检查 MySQL 服务（MySQL80）...
sc query MySQL80 | findstr /i "RUNNING" >nul
if errorlevel 1 (
    echo      MySQL 未运行，正在启动...
    net start MySQL80 >nul 2>&1
    if errorlevel 1 (
        echo      MySQL 启动失败，请以管理员身份运行本脚本
        pause
        exit /b 1
    )
)
echo      MySQL 已就绪 (127.0.0.1:3306)

echo [2/4] 检查 Redis (127.0.0.1:6379)...
"D:\dev\redis\redis-cli.exe" -h 127.0.0.1 -p 6379 ping 2>nul | findstr /i "PONG" >nul
if errorlevel 1 (
    echo      Redis 未运行，正在启动...
    start "" /b "D:\dev\redis\redis-server.exe" "D:\dev\redis\redis.windows.conf"
    timeout /t 3 >nul
    "D:\dev\redis\redis-cli.exe" -h 127.0.0.1 -p 6379 ping 2>nul | findstr /i "PONG" >nul
    if errorlevel 1 (
        echo      Redis 启动失败
        pause
        exit /b 1
    )
)
echo      Redis 已就绪

echo [3/4] 检查 RabbitMQ (127.0.0.1:5672)...
powershell -NoProfile -Command "$c=Get-NetTCPConnection -LocalPort 5672 -State Listen -ErrorAction SilentlyContinue; if($c){exit 0}else{exit 1}" >nul 2>&1
if errorlevel 1 (
    echo      警告: RabbitMQ 未运行，秒杀下单功能将不可用
    echo      如需启用，请运行 D:\dev\rabbitmq\sbin\rabbitmq-server.bat
) else (
    echo      RabbitMQ 已就绪
)

echo [4/4] 启动应用（关闭本窗口即停止服务）...
echo.
echo      访问地址: http://localhost:8080
echo      演示账号: admin / admin123
echo.
if exist "D:\Java\bin\java.exe" (
    "D:\Java\bin\java.exe" -jar target\shop-0.0.1-SNAPSHOT.jar
) else (
    java -jar target\shop-0.0.1-SNAPSHOT.jar
)
pause
