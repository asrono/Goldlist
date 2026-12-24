@echo off
setlocal

set "ROOT=%~dp0"
set "STAGED=%ROOT%desktop\build\staged"

if not exist "%STAGED%\desktop.jar" (
    echo Goldlist Windows app is not built yet. Building now...
    powershell -ExecutionPolicy Bypass -File "%ROOT%build_all.ps1"
    if errorlevel 1 (
        pause
        exit /b 1
    )
)

set "JAVAW="
for /d %%D in ("%ROOT%.toolchain\jdk\*") do (
    if exist "%%D\bin\javaw.exe" set "JAVAW=%%D\bin\javaw.exe"
)

if "%JAVAW%"=="" (
    where javaw >nul 2>nul
    if %errorlevel%==0 (
        set "JAVAW=javaw"
    ) else (
        echo Could not find Java 17 runtime. Run download_toolchain.ps1 first.
        pause
        exit /b 1
    )
)

start "" "%JAVAW%" -cp "%STAGED%\*" com.goldlist.eink.desktop.MainKt
endlocal
