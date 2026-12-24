Created with BatchMenuGenerator!
@echo off
title alarmce build script
:menu
cls
echo ---------------------------------------------------------
echo                 BellTime Build Script
echo ---------------------------------------------------------
echo.
echo  1) Build Release APK
echo  2) Build Play Bundle AAB
echo  3) Build Release APK and AAB
echo  4) Build Debug APK
echo  X) Exit
echo.
echo ---------------------------------------------------------
echo.
set "choice="
set /p choice="Select Option (1-4): "
if /i "%choice%"=="1" goto run_option1
if /i "%choice%"=="2" goto run_option2
if /i "%choice%"=="3" goto run_option3
if /i "%choice%"=="4" goto run_option4
if /i "%choice%"=="X" goto close_menu
if /i "%choice%"=="x" goto close_menu
goto menu

:run_option1
cls
call .\gradlew.bat :app:assembleRelease
echo.
pause
goto menu

:run_option2
cls
call .\gradlew.bat :app:bundleRelease
echo.
pause
goto menu

:run_option3
cls
call .\gradlew.bat :app:assembleRelease :app:bundleRelease
echo.
pause
goto menu

:run_option4
cls
call .\gradlew.bat :app:assembleDebug
echo.
pause
goto menu

:close_menu
cls
title cmd
goto :eof
