@chcp 936 >nul
@echo off
setlocal enableextensions enabledelayedexpansion
title Industrial Agent 一键启动/停止/打包+启动

rem ============================================================
rem  Industrial Agent 启动脚本（前台运行，可看实时日志）
rem  模式：
rem    1 = 直接启动 target/ 下现有 jar（不重新打包，最快）
rem    2 = 先 mvn package 重新打包（含前端构建），再启动
rem    3 = 停止本项目后端（按进程命令行匹配，只杀本项目的 java 进程）
rem  特性：
rem    · 自动探测 JDK 17（环境变量 → 常见安装目录 → 本地固定路径）
rem    · 自动探测 Maven（PATH → mvnw.cmd）
rem    · 启动前自动清理 8080 端口占用进程
rem    · 一键停止本项目后端（按命令行匹配 industrial-agent，不误杀其他 Java）
rem    · API Key 走环境变量，不硬编码泄露
rem ============================================================

set "PORT=8080"
set "JAR_REL=target\industrial-agent-1.0.0-SNAPSHOT.jar"

cd /d "%~dp0"
set "PROJECT_ROOT=%cd%"
set "JAR_FILE=%PROJECT_ROOT%\%JAR_REL%"

rem PowerShell 完整路径（避免某些 cmd 会话 PATH 里找不到 powershell）
set "POWERSHELL=%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe"
if not exist "%POWERSHELL%" set "POWERSHELL=powershell.exe"

echo.
echo ============================================
echo   Industrial Agent  ·  前台启动脚本
echo   项目根目录: %PROJECT_ROOT%
echo ============================================
echo.

rem ============================================================
rem  模式选择
rem ============================================================
:MENU
echo   请选择操作：
echo.
echo     [1]  快速启动 —— 直接用已有 %JAR_REL% 启动（推荐日常使用）
echo     [2]  重新打包并启动 —— mvn package -DskipTests 后再启动
echo          （代码/前端改动后请选这个，耗时约 3~10 分钟）
echo     [3]  停止后端 —— 停止本项目正在运行的 Java 后端进程
echo     [0]  退出
echo.
set "OPT="
set /p "OPT=请输入选项 (1/2/3/0，默认 1)： "
if "%OPT%"=="" set "OPT=1"
if "%OPT%"=="0" goto :EOF
if "%OPT%"=="3" goto :STOP_SERVICE
if not "%OPT%"=="1" if not "%OPT%"=="2" (
    echo.
    echo [ERROR] 无效选项，只能输入 1 / 2 / 3 / 0
    echo.
    goto MENU
)

rem ============================================================
rem  API Key 环境变量（防泄露，不在 yml 硬编码）
rem  系统环境变量已设置的不会被覆盖（if not defined 保护）
rem ============================================================
if not defined DEEPSEEK_API_KEY (
    echo       [提示] 未检测到 DEEPSEEK_API_KEY，Agent 将无法调用 DeepSeek 模型（界面仍可用）
    set "DEEPSEEK_API_KEY="
)
if not defined DASHSCOPE_API_KEY set "DASHSCOPE_API_KEY="
if not defined TAVILY_API_KEY    set "TAVILY_API_KEY="
if not defined MYSQL_PASSWORD    set "MYSQL_PASSWORD=root"
if not defined AGENT_PUBLIC_MODE set "AGENT_PUBLIC_MODE=true"
if not defined API_KEY           set "API_KEY=sk-industrial-agent-2026"

rem ============================================================
rem  JDK 17 自动探测（顺序 if exist，不用子函数避免 delayedexpansion 陷阱）
rem ============================================================
echo.
echo [1/4] 检查 JDK 17 ...

set "JAVA_HOME="

rem 第一优先级：系统 JAVA_HOME 环境变量
if defined JAVA_HOME (
    if exist "%JAVA_HOME%\bin\java.exe" (
        echo       · 从系统 JAVA_HOME 找到: %JAVA_HOME%
        goto :JDK_FOUND
    )
)

rem 第二优先级：PATH 里的 java.exe
for /f "delims=" %%i in ('where java 2^>nul') do (
    set "JAVA_BIN=%%i"
    set "JAVA_HOME="
    rem 从 java.exe 路径反推 JAVA_HOME（去掉 \bin\java.exe）
    for %%j in ("!JAVA_BIN!") do (
        set "JAVA_DIR=%%~dpj"
        rem JAVA_DIR 形如 C:\Program Files\Java\jdk-17\bin\
        rem 去掉末尾的 bin\
        set "JAVA_DIR=!JAVA_DIR:~0,-4!"
        set "JAVA_HOME=!JAVA_DIR!"
    )
    if exist "!JAVA_HOME!\bin\java.exe" (
        echo       · 从 PATH 找到: !JAVA_HOME!
        goto :JDK_FOUND
    )
)

rem 第三优先级：常见 Windows 安装目录
for %%p in (
    "C:\Program Files\Java\JDK17.0.19"
    "C:\Program Files\Java\jdk-17"
    "C:\Program Files\Java\jdk17"
    "C:\Program Files\Eclipse Adoptium\jdk-17"
    "C:\Program Files\Eclipse Adoptium\jdk-17.0.19+x10"
    "C:\Program Files\Microsoft\jdk-17"
    "C:\Program Files\Zulu\zulu-17"
) do (
    if exist "%%~p\bin\java.exe" (
        set "JAVA_HOME=%%~p"
        echo       · 从常见目录找到: %%~p
        goto :JDK_FOUND
    )
)

rem 第四兜底：扫描 Program Files\Java 下所有 jdk-17* 目录
if exist "C:\Program Files\Java" (
    for /d %%d in ("C:\Program Files\Java\jdk-17*") do (
        if exist "%%d\bin\java.exe" (
            set "JAVA_HOME=%%d"
            echo       · 从 Program Files\Java 扫描找到: %%d
            goto :JDK_FOUND
        )
    )
)

echo [ERROR] 未找到 JDK 17，请：
echo   [1] 安装 JDK 17
echo   [2] 设置系统环境变量 JAVA_HOME 指向 JDK 根目录
echo.
pause & exit /b 1

:JDK_FOUND
set "PATH=%JAVA_HOME%\bin;%PATH%"
"%JAVA_HOME%\bin\java.exe" -version 2>&1 | findstr /i "version"

rem ============================================================
rem  模式 2：先重新打包
rem ============================================================
if "%OPT%"=="2" (
    echo.
    echo [2/4] 重新打包：mvn package -DskipTests（这步会跑前端 npm build，需要联网）
    echo       第一次会下 Node 和 npm 依赖，慢是正常的，请耐心等 ...
    echo.

    rem ============================================================
    rem  打包前先释放 jar 文件锁（关键修复）：
    rem  旧服务 Java 进程会锁住 target 下的 jar，导致 mvn clean
    rem  删除失败而中断（报错：另一个程序正在使用此文件）。
    rem  所以必须先杀掉项目自己的 Java 进程，再执行打包。
    rem ============================================================
    echo       [2/4-a] 清理项目旧 Java 进程（释放 jar 锁）...
    "%POWERSHELL%" -NoProfile -Command "Get-CimInstance Win32_Process | Where-Object { $_.Name -eq 'java.exe' -and $_.CommandLine -like '*industrial-agent*' } | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }"
    echo       [2/4-b] 清理 8080 端口占用 ...
    for /f "tokens=5" %%a in ('netstat -ano 2^>nul ^| findstr /r /c:":8080.*LISTENING"') do (
        tasklist /fi "pid eq %%a" 2>nul | find /i "java.exe" >nul
        if !errorlevel!==0 (
            echo       ! 发现占用 PID %%a，已杀旧进程
            taskkill /f /pid %%a >nul 2>&1
        ) else (
            echo       ! 端口 8080 被非 Java 进程（PID=%%a）占用，没有杀，可能导致启动失败，请手动处理
        )
    )
    timeout /t 1 /nobreak >nul
    echo.

    rem 探测 Maven：优先 PATH 里的 mvn，其次项目 mvnw.cmd
    set "MAVEN_CMD="
    where mvn >nul 2>&1
    if !errorlevel!==0 (
        set "MAVEN_CMD=mvn"
    ) else if exist "%PROJECT_ROOT%\mvnw.cmd" (
        set "MAVEN_CMD=%PROJECT_ROOT%\mvnw.cmd"
    ) else (
        echo [ERROR] 未找到 Maven：系统 PATH 里没有 mvn，项目里也没 mvnw.cmd
        echo.
        pause & exit /b 1
    )
    echo       · 使用 Maven: !MAVEN_CMD!
    call !MAVEN_CMD! clean package -DskipTests -q
    if !errorlevel! neq 0 (
        echo.
        echo [ERROR] mvn package 打包失败。看上面的报错，常见原因：
        echo   [1] JDK 不是 17 （高版本 Lombok 注解处理器可能报错）
        echo   [2] 前端 npm install 失败（换 npm 镜像：npm config set registry https://registry.npmmirror.com）
        echo   [3] 网络问题导致 Maven 中央仓库下载依赖失败
        echo   [4] target 下 jar 被其他 Java 进程占用（脚本已尝试自动清理，若仍失败请手动 taskkill 后重试）
        echo.
        pause & exit /b 1
    )
    echo       · 打包成功
) else (
    echo       · 跳过打包（快速模式）
)

rem ============================================================
rem  检查 jar 是否存在
rem ============================================================
echo.
echo [3/4] 检查 jar 文件 ...
if not exist "%JAR_FILE%" (
    echo [ERROR] jar 文件不存在: %JAR_FILE%
    echo   如果是第一次启动，请重新运行本脚本并选 2（重新打包）
    echo   或者手动执行：mvn package -DskipTests
    echo.
    pause & exit /b 1
)
echo       · 已找到: %JAR_REL%

rem ============================================================
rem  清理端口 8080 占用（旧进程先 kill 掉，避免端口冲突）
rem ============================================================
echo.
echo [4/4] 清理端口 %PORT% 占用 ...
set "KILLED=0"
for /f "tokens=5" %%a in ('netstat -ano 2^>nul ^| findstr /r /c:":%PORT%.*LISTENING"') do (
    rem 确认是 Java 进程才杀，防止误杀别的程序
    tasklist /fi "pid eq %%a" 2>nul | find /i "java.exe" >nul
    if !errorlevel!==0 (
        echo       ! 发现占用 PID %%a，已杀旧进程
        taskkill /f /pid %%a >nul 2>&1
        set "KILLED=1"
    ) else (
        echo       ! 端口 %PORT% 被非 Java 进程（PID=%%a）占用，没有杀，可能导致启动失败，请手动处理
    )
)
if "%KILLED%"=="0" echo       · 无占用
rem kill 完等 1 秒让系统释放端口
timeout /t 1 /nobreak >nul

rem ============================================================
rem  启动！
rem ============================================================
echo.
echo ============================================
echo   启动中 ...
echo ============================================
echo.
echo   访问地址:  http://localhost:%PORT%
echo   停止服务:  Ctrl+C （然后按 Y）
echo.
echo   注：首次启动会连 MySQL/MongoDB/Redis，确保这 3 个服务已启动
echo.

"%JAVA_HOME%\bin\java.exe" -jar "%JAR_FILE%"

echo.
echo ============================================
echo   服务已停止
echo ============================================
pause
endlocal
exit /b 0

rem ============================================================
rem  模式 3：停止本项目后端
rem  按进程命令行匹配 industrial-agent，只杀本项目 Java 进程，
rem  不误杀其他 java.exe（如 IDE、其他 Spring Boot 项目）
rem ============================================================
:STOP_SERVICE
echo.
echo ============================================
echo   停止后端服务（industrial-agent）
echo ============================================
echo.

rem 检查 PowerShell 是否可用
if not exist "%POWERSHELL%" (
    echo   [ERROR] 找不到 PowerShell：%POWERSHELL%
    echo   无法自动停止后端，请手动执行 taskkill 或到服务窗口按 Ctrl+C。
    pause
    endlocal
    exit /b 1
)

rem 1. 按项目名匹配 Java 进程并停止
"%POWERSHELL%" -NoProfile -Command "Get-CimInstance Win32_Process | Where-Object { $_.Name -eq 'java.exe' -and $_.CommandLine -like '*industrial-agent*' } | ForEach-Object { Write-Host ('  - 已停止 PID ' + $_.ProcessId); Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }"

rem 2. 统计是否还有残留进程
set "REMAIN=0"
for /f %%p in ('%POWERSHELL% -NoProfile -Command "@(Get-CimInstance Win32_Process | Where-Object { $_.Name -eq 'java.exe' -and $_.CommandLine -like '*industrial-agent*' }).Count"') do set "REMAIN=%%p"

if "%REMAIN%"=="0" (
    echo.
    echo   完成：本项目后端已停止（或本来就没在运行）
) else (
    echo.
    echo   [警告] 仍有 %REMAIN% 个匹配进程未能停止，请手动处理
)

rem 3. 顺带提示 8080 端口占用情况（只提示，不操作；只显示第一个 PID，避免 IPv4/IPv6 重复）
set "PORT_PID="
for /f "tokens=5" %%a in ('netstat -ano 2^>nul ^| findstr /r /c:":8080.*LISTENING"') do (
    if not defined PORT_PID (
        set "PORT_PID=%%a"
        echo   [提示] 端口 8080 仍被 PID %%a 占用（若为其他程序请忽略，勿随意 taskkill）
    )
)
echo.
pause
endlocal
exit /b 0
