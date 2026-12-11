@echo off
chcp 65001 >nul
cd /d "%~dp0"

if not exist "%~dp0meteotablo.py" (
    echo ============================================================================
    echo [HATA / OSHIBKA] meteotablo.py ne nayden v papke zapuska!
    echo.
    echo ZIP arhivi ilki bilen papka chykaryn ^(Extract All / Izvlech vse^),
    echo son chykarlan papkadaky python_desktop\build_exe.bat faylyny achyn!
    echo ============================================================================
    pause
    exit /b 1
)

for %%F in (meteo_models.py meteo_domain.py meteo_network.py meteo_glossary.py meteo_dialogs.py meteo_wind_rose.py) do (
    if not exist "%~dp0%%F" (
        echo [ERROR] Missing required file: %%F in %~dp0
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

echo Using: %PY_CMD%
%PY_CMD% -c "import tkinter" >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Python tkinter (tcl/tk) module is missing. Reinstall Python and enable tcl/tk.
    pause
    exit /b 1
)

%PY_CMD% -m PyInstaller --version >nul 2>&1
if errorlevel 1 (
    echo Installing PyInstaller...
    %PY_CMD% -m pip install --upgrade pyinstaller
    if errorlevel 1 (
        echo [ERROR] Failed to install PyInstaller. Check internet/proxy or run: %PY_CMD% -m pip install pyinstaller
        pause
        exit /b 1
    )
)

echo Building dist\Meteotablo.exe ...
%PY_CMD% -m PyInstaller ^
    --noconfirm ^
    --clean ^
    --onefile ^
    --windowed ^
    --paths "." ^
    --icon=meteotablo_icon.ico ^
    --add-data "meteotablo_icon.png;." ^
    --add-data "meteotablo_badge.png;." ^
    --add-data "meteotablo_icon.ico;." ^
    --hidden-import=meteo_models ^
    --hidden-import=meteo_domain ^
    --hidden-import=meteo_network ^
    --hidden-import=meteo_glossary ^
    --hidden-import=meteo_dialogs ^
    --hidden-import=meteo_wind_rose ^
    --hidden-import=tkinter ^
    --hidden-import=tkinter.ttk ^
    --hidden-import=tkinter.scrolledtext ^
    --hidden-import=tkinter.messagebox ^
    --hidden-import=tkinter.filedialog ^
    --hidden-import=winreg ^
    --hidden-import=http.cookiejar ^
    --hidden-import=urllib.request ^
    --hidden-import=html.parser ^
    --hidden-import=ssl ^
    --name Meteotablo ^
    meteotablo.py

if errorlevel 1 (
    echo.
    echo [ERROR] PyInstaller build failed!
    pause
    exit /b 1
)

if exist "dist\Meteotablo.exe" (
    echo.
    echo [OK] Build complete: %~dp0dist\Meteotablo.exe
) else (
    echo [ERROR] dist\Meteotablo.exe was not created.
)
pause
