@echo off
chcp 65001 >nul
cd /d "%~dp0"

if not exist "%~dp0meteotablo.py" (
    echo ============================================================================
    echo [HATA / OSHIBKA] meteotablo.py ne nayden v papke zapuska!
    echo.
    echo Vi otkrili run_meteotablo.bat PRYAMO IZ ZIP-ARHIVA bez raspakovki!
    echo ZIP fayly ilki bilen papka chykaryn ^(Extract All / Izvlech vse^),
    echo son chykarlan papkadaky python_desktop\run_meteotablo.bat faylyny achyn!
    echo ============================================================================
    echo Tekushaya papka: %~dp0
    pause
    exit /b 1
)

for %%F in (meteo_models.py meteo_domain.py meteo_network.py meteo_glossary.py meteo_dialogs.py meteo_wind_rose.py) do (
    if not exist "%~dp0%%F" (
        echo [ERROR] Missing required file: %%F in %~dp0
        echo Please extract the entire python_desktop folder from the ZIP archive!
        pause
        exit /b 1
    )
)

set "PY_CMD="
where py >nul 2>&1
if %ERRORLEVEL%==0 (
    py -3 -c "import sys" >nul 2>&1
    if %ERRORLEVEL%==0 set "PY_CMD=py -3"
)
if "%PY_CMD%"=="" (
    where python >nul 2>&1
    if %ERRORLEVEL%==0 set "PY_CMD=python"
)
if "%PY_CMD%"=="" (
    echo [ERROR] Python 3.10+ not found! Install Python from python.org with "Add python.exe to PATH".
    pause
    exit /b 1
)

%PY_CMD% "%~dp0meteotablo.py"
if errorlevel 1 (
    echo.
    echo [ERROR] Meteotablo exited with an error.
    pause
)
