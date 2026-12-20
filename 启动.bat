@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo ==========================================
echo  电商秒杀系统 一键启动（原生版，无需 Docker）
echo ==========================================

echo [1/3] 检查 MySQL 服务（MySQL80）...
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

echo [2/3] 检查 Redis (127.0.0.1:6379)...
"D:\dev\redis\redis-cli.exe" -h 127.0.0.1 -p 6379 ping 2>nul | findstr /i "PONG" >nul
if errorlevel 1 (
    echo      Redis 未运行，正在启动...
    start "" /b /d "D:\dev\redis" "D:\dev\redis\redis-server.exe" "D:\dev\redis\redis.windows.conf"
    timeout /t 3 >nul
    "D:\dev\redis\redis-cli.exe" -h 127.0.0.1 -p 6379 ping 2>nul | findstr /i "PONG" >nul
    if errorlevel 1 (
        echo      Redis 启动失败
        pause
        exit /b 1
    )
)
echo      Redis 已就绪

echo [3/3] 启动应用（关闭本窗口即停止服务）...
echo.
echo      访问地址: http://localhost:8080
echo      演示账号: admin / admin123
echo      说明: 秒杀队列使用 Redis Stream，无需额外消息中间件
echo.
if exist "D:\Java\bin\java.exe" (
    "D:\Java\bin\java.exe" -jar target\shop-0.0.1-SNAPSHOT.jar
) else (
    java -jar target\shop-0.0.1-SNAPSHOT.jar
)
pause
